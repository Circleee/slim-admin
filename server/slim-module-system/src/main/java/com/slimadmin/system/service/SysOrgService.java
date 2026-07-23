package com.slimadmin.system.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.framework.datascope.DataScope;
import com.slimadmin.framework.excel.ExcelImportResult;
import com.slimadmin.framework.excel.SlimExcelUtil;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.system.domain.SysAreaEntity;
import com.slimadmin.system.domain.SysOrgEntity;
import com.slimadmin.system.domain.SysRoleOrgEntity;
import com.slimadmin.system.mapper.SysAreaMapper;
import com.slimadmin.system.mapper.SysOrgMapper;
import com.slimadmin.system.mapper.SysRoleOrgMapper;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 行政区划与组织机构核心业务服务（机构树、祖级路径级联维护、数据权限过滤、Excel 导入导出）
 */
@Service
@RequiredArgsConstructor
public class SysOrgService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter FILE_TS_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final int MAX_EXPORT_ROWS = 10000;

    private final SysAreaMapper sysAreaMapper;
    private final SysOrgMapper sysOrgMapper;
    private final SysUserMapper sysUserMapper;
    private final SysRoleOrgMapper sysRoleOrgMapper;

    public record AreaNode(String id, String code, String name, long orgCount, List<AreaNode> children) {}

    public record OrgTreeNode(String id, String parentId, String orgCode, String orgName, List<OrgTreeNode> children) {}

    public record OrgUserStat(String orgId, String orgName, long userCount, long activeCount) {}

    public record ExportFile(String filename, byte[] bytes) {}

    public record OrgRecord(
            String id,
            String parentId,
            String orgCode,
            String orgName,
            String areaCode,
            String areaName,
            String orgType,
            String shortName,
            boolean independent,
            boolean formal,
            boolean disabled,
            String createTime
    ) {
        public static OrgRecord from(SysOrgEntity e) {
            return new OrgRecord(
                    e.getId(),
                    e.getParentId() == null ? "0" : e.getParentId(),
                    e.getOrgCode(),
                    e.getOrgName(),
                    e.getAreaCode(),
                    e.getAreaName(),
                    e.getOrgType(),
                    e.getShortName(),
                    Boolean.TRUE.equals(e.getIndependent()),
                    Boolean.TRUE.equals(e.getFormal()),
                    Boolean.TRUE.equals(e.getDisabled()),
                    e.getCreateTime() == null ? "" : e.getCreateTime().format(DT_FMT)
            );
        }
    }

    public record OrgSaveRequest(
            String id,
            String parentId,
            @NotBlank(message = "机构编号不能为空") String orgCode,
            @NotBlank(message = "机构名称不能为空") String orgName,
            String areaCode,
            String areaName,
            String orgType,
            String shortName,
            Boolean independent,
            Boolean formal,
            Boolean disabled,
            String address
    ) {}

    public List<OrgTreeNode> queryOrgTree() {
        List<SysOrgEntity> all = sysOrgMapper.selectList(
                new LambdaQueryWrapper<SysOrgEntity>().orderByAsc(SysOrgEntity::getSortNo)
        );
        Map<String, List<SysOrgEntity>> byParent = new LinkedHashMap<>();
        Set<String> allIds = new HashSet<>();
        all.forEach(o -> allIds.add(o.getId()));
        for (SysOrgEntity o : all) {
            String pid = (o.getParentId() == null || !allIds.contains(o.getParentId())) ? "0" : o.getParentId();
            byParent.computeIfAbsent(pid, k -> new ArrayList<>()).add(o);
        }
        return buildOrgTree("0", byParent, new HashSet<>());
    }

    public List<OrgUserStat> queryOrgUserStats(int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 30));
        List<SysOrgEntity> orgs = sysOrgMapper.selectList(
                new LambdaQueryWrapper<SysOrgEntity>().orderByAsc(SysOrgEntity::getSortNo)
        );
        Map<String, String> orgNameById = new HashMap<>();
        for (SysOrgEntity o : orgs) {
            orgNameById.put(o.getId(), o.getOrgName());
        }

        List<SysUserEntity> users = sysUserMapper.selectList(
                new LambdaQueryWrapper<SysUserEntity>()
                        .select(SysUserEntity::getOrgId, SysUserEntity::getOrgName, SysUserEntity::getDisabled)
        );

        Map<String, long[]> counts = new LinkedHashMap<>();
        Map<String, String> names = new LinkedHashMap<>();
        for (SysUserEntity u : users) {
            String oid = (u.getOrgId() == null || u.getOrgId().isBlank()) ? "unassigned" : u.getOrgId();
            String oname = orgNameById.getOrDefault(oid,
                    (u.getOrgName() != null && !u.getOrgName().isBlank()) ? u.getOrgName() : "未分配机构");
            names.putIfAbsent(oid, oname);
            long[] arr = counts.computeIfAbsent(oid, k -> new long[2]);
            arr[0] += 1;
            if (!Boolean.TRUE.equals(u.getDisabled())) {
                arr[1] += 1;
            }
        }

        return counts.entrySet().stream()
                .map(e -> new OrgUserStat(e.getKey(), names.getOrDefault(e.getKey(), "未分配机构"), e.getValue()[0], e.getValue()[1]))
                .sorted(Comparator.comparingLong(OrgUserStat::userCount).reversed().thenComparing(OrgUserStat::orgName))
                .limit(safeLimit)
                .toList();
    }

    public List<AreaNode> queryAreaTree() {
        List<SysAreaEntity> areas = sysAreaMapper.selectList(
                new LambdaQueryWrapper<SysAreaEntity>().orderByAsc(SysAreaEntity::getSortNo)
        );
        List<SysOrgEntity> orgs = sysOrgMapper.selectList(null);

        Map<String, Long> countByArea = new HashMap<>();
        for (SysOrgEntity org : orgs) {
            if (org.getAreaCode() != null) {
                countByArea.merge(org.getAreaCode(), 1L, Long::sum);
            }
        }
        long totalOrgs = orgs.size();

        Map<String, List<SysAreaEntity>> byParent = new LinkedHashMap<>();
        for (SysAreaEntity a : areas) {
            String pid = a.getParentId() == null ? "0" : a.getParentId();
            byParent.computeIfAbsent(pid, k -> new ArrayList<>()).add(a);
        }
        return buildAreaTree("0", byParent, countByArea, totalOrgs);
    }

    @DataScope(table = "sys_org", orgColumn = "id", userColumn = "create_by")
    public PageResult<OrgRecord> pageOrgs(String areaCode, String orgCode, String orgName, long pageNum, long pageSize) {
        LambdaQueryWrapper<SysOrgEntity> qw = buildOrgQuery(areaCode, orgCode, orgName);
        Page<SysOrgEntity> page = sysOrgMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        List<OrgRecord> records = page.getRecords().stream().map(OrgRecord::from).toList();
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), records);
    }

    @Transactional(rollbackFor = Exception.class)
    public OrgRecord saveOrg(OrgSaveRequest req) {
        String code = req.orgCode().trim();
        Long dup = sysOrgMapper.selectCount(new LambdaQueryWrapper<SysOrgEntity>().eq(SysOrgEntity::getOrgCode, code));
        if (dup != null && dup > 0) {
            throw new BusinessException(400, "机构编号已存在：" + code);
        }
        SysOrgEntity entity = new SysOrgEntity();
        entity.setOrgCode(code);
        entity.setOrgName(req.orgName().trim());
        String pid = (req.parentId() == null || req.parentId().isBlank()) ? "0" : req.parentId().trim();
        entity.setParentId(pid);
        entity.setAncestors(resolveAncestors(pid));
        entity.setAreaCode(req.areaCode() == null || req.areaCode().isBlank() ? "" : req.areaCode().trim());
        entity.setAreaName(req.areaName() == null || req.areaName().isBlank() ? "" : req.areaName().trim());
        entity.setOrgType(req.orgType() == null || req.orgType().isBlank() ? "部门" : req.orgType().trim());
        entity.setShortName(req.shortName() == null ? "" : req.shortName().trim());
        entity.setIndependent(Boolean.TRUE.equals(req.independent()));
        entity.setFormal(req.formal() == null || req.formal());
        entity.setDisabled(Boolean.TRUE.equals(req.disabled()));
        entity.setAddress(req.address());
        entity.setSortNo(50);
        sysOrgMapper.insert(entity);
        return OrgRecord.from(sysOrgMapper.selectById(entity.getId()));
    }

    @Transactional(rollbackFor = Exception.class)
    public OrgRecord updateOrg(OrgSaveRequest req) {
        if (req.id() == null || req.id().isBlank()) {
            throw new BusinessException(400, "机构 ID 不能为空");
        }
        SysOrgEntity existing = sysOrgMapper.selectById(req.id());
        if (existing == null) {
            throw new BusinessException(404, "机构不存在");
        }
        String newCode = req.orgCode().trim();
        Long dup = sysOrgMapper.selectCount(new LambdaQueryWrapper<SysOrgEntity>()
                .eq(SysOrgEntity::getOrgCode, newCode)
                .ne(SysOrgEntity::getId, existing.getId()));
        if (dup != null && dup > 0) {
            throw new BusinessException(400, "机构编号已存在：" + newCode);
        }
        String oldCode = existing.getOrgCode();
        String oldName = existing.getOrgName();
        String oldAncestors = existing.getAncestors() == null || existing.getAncestors().isBlank() ? "0" : existing.getAncestors();
        String newName = req.orgName().trim();

        existing.setOrgCode(newCode);
        existing.setOrgName(newName);

        boolean parentChanged = false;
        String newAncestors = oldAncestors;
        if (req.parentId() != null) {
            String targetPid = req.parentId().isBlank() ? "0" : req.parentId().trim();
            if (targetPid.equals(existing.getId())) {
                throw new BusinessException(400, "上级机构不能选择自身");
            }
            if (!"0".equals(targetPid) && isDescendantOrg(existing.getId(), targetPid)) {
                throw new BusinessException(400, "上级机构不能选择当前机构的下级节点");
            }
            if (!targetPid.equals(existing.getParentId())) {
                existing.setParentId(targetPid);
                newAncestors = resolveAncestors(targetPid);
                existing.setAncestors(newAncestors);
                parentChanged = true;
            }
        }
        if (req.areaCode() != null) existing.setAreaCode(req.areaCode().trim());
        if (req.areaName() != null) existing.setAreaName(req.areaName().trim());
        if (req.orgType() != null) existing.setOrgType(req.orgType().trim());
        if (req.shortName() != null) existing.setShortName(req.shortName().trim());
        if (req.independent() != null) existing.setIndependent(req.independent());
        if (req.formal() != null) existing.setFormal(req.formal());
        if (req.disabled() != null) existing.setDisabled(req.disabled());
        if (req.address() != null) existing.setAddress(req.address());
        sysOrgMapper.updateById(existing);

        if (parentChanged) {
            cascadeUpdateDescendantsAncestors(existing.getId(), oldAncestors + "," + existing.getId(), newAncestors + "," + existing.getId());
        }
        if (!Objects.equals(oldCode, newCode) || !Objects.equals(oldName, newName)) {
            sysUserMapper.update(null, new LambdaUpdateWrapper<SysUserEntity>()
                    .eq(SysUserEntity::getOrgId, existing.getId())
                    .set(SysUserEntity::getOrgCode, newCode)
                    .set(SysUserEntity::getOrgName, newName));
        }
        return OrgRecord.from(sysOrgMapper.selectById(existing.getId()));
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteOrg(String id) {
        SysOrgEntity existing = sysOrgMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "机构不存在或已删除");
        }
        Long childCount = sysOrgMapper.selectCount(new LambdaQueryWrapper<SysOrgEntity>().eq(SysOrgEntity::getParentId, id));
        if (childCount != null && childCount > 0) {
            throw new BusinessException(400, "该机构下存在 " + childCount + " 个子机构，请先移除下级机构");
        }
        Long userCount = sysUserMapper.selectCount(new LambdaQueryWrapper<SysUserEntity>().eq(SysUserEntity::getOrgId, id));
        if (userCount != null && userCount > 0) {
            throw new BusinessException(400, "该机构下存在 " + userCount + " 名归属用户，请先调整用户所属机构");
        }
        sysOrgMapper.deleteById(id);
        sysRoleOrgMapper.delete(new LambdaQueryWrapper<SysRoleOrgEntity>().eq(SysRoleOrgEntity::getOrgId, id));
    }

    @DataScope(table = "sys_org", orgColumn = "id", userColumn = "create_by")
    public ExportFile exportOrgs(String areaCode, String orgCode, String orgName) throws IOException {
        LambdaQueryWrapper<SysOrgEntity> qw = buildOrgQuery(areaCode, orgCode, orgName);
        Page<SysOrgEntity> page = sysOrgMapper.selectPage(new Page<>(1, MAX_EXPORT_ROWS, false), qw);
        List<SysOrgEntity> list = page.getRecords();

        Map<String, String> codeById = new HashMap<>();
        sysOrgMapper.selectList(null).forEach(o -> codeById.put(o.getId(), o.getOrgCode()));

        List<String> headers = List.of(
                "机构编号", "机构名称", "上级机构编号", "机构简称", "机构类型",
                "行政区划编码", "行政区划名称", "独立核算", "正式机构", "状态", "地址", "创建时间"
        );
        List<List<Object>> rows = new ArrayList<>(list.size());
        for (SysOrgEntity o : list) {
            String parentCode = (o.getParentId() == null || "0".equals(o.getParentId()))
                    ? ""
                    : codeById.getOrDefault(o.getParentId(), "");
            rows.add(Arrays.asList(
                    o.getOrgCode(),
                    o.getOrgName(),
                    parentCode,
                    o.getShortName() == null ? "" : o.getShortName(),
                    o.getOrgType() == null ? "" : o.getOrgType(),
                    o.getAreaCode() == null ? "" : o.getAreaCode(),
                    o.getAreaName() == null ? "" : o.getAreaName(),
                    Boolean.TRUE.equals(o.getIndependent()) ? "是" : "否",
                    Boolean.FALSE.equals(o.getFormal()) ? "否" : "是",
                    Boolean.TRUE.equals(o.getDisabled()) ? "禁用" : "正常",
                    o.getAddress() == null ? "" : o.getAddress(),
                    o.getCreateTime() == null ? "" : o.getCreateTime().format(DT_FMT)
            ));
        }

        byte[] bytes = SlimExcelUtil.writeXlsx("组织机构列表", headers, rows);
        return new ExportFile("组织机构列表_" + LocalDateTime.now().format(FILE_TS_FMT) + ".xlsx", bytes);
    }

    public ExportFile buildImportTemplate() throws IOException {
        SysOrgEntity rootOrg = sysOrgMapper.selectOne(
                new LambdaQueryWrapper<SysOrgEntity>().orderByAsc(SysOrgEntity::getSortNo).last("LIMIT 1")
        );
        String rootCode = rootOrg != null ? rootOrg.getOrgCode() : "";
        String rootAreaCode = rootOrg != null && rootOrg.getAreaCode() != null ? rootOrg.getAreaCode() : "";
        String rootAreaName = rootOrg != null && rootOrg.getAreaName() != null ? rootOrg.getAreaName() : "";

        List<String> headers = List.of(
                "*机构编号", "*机构名称", "上级机构编号", "机构简称", "机构类型",
                "行政区划编码", "行政区划名称", "独立核算(是/否)", "正式机构(是/否)", "状态(正常/禁用)", "地址"
        );
        List<List<Object>> samples = List.of(
                Arrays.asList("DEPT_RD", "研发中心", rootCode, "研发", "部门", rootAreaCode, rootAreaName, "否", "是", "正常", "科技园 A 座"),
                Arrays.asList("DEPT_FE", "前端研发组", "DEPT_RD", "前端", "科室", rootAreaCode, rootAreaName, "否", "是", "正常", "科技园 A 座 5F")
        );
        List<String> guides = List.of(
                "带 * 号的「机构编号」「机构名称」为必填项，机构编号需全局唯一。",
                "「上级机构编号」留空表示顶级机构；支持在同一个表格中先写上级机构、后写下级机构，系统会按顺序自动建立树形层级。",
                "「行政区划编码」填写系统内已有区划编码时，若区划名称留空会自动补全。",
                "「独立核算」「正式机构」可填写：是 / 否；「状态」可填写：正常 / 禁用（默认正常）。",
                "勾选「已存在数据时覆盖更新」时，如机构编号已存在将同步更新机构信息并维护上下级路径。"
        );
        byte[] bytes = SlimExcelUtil.writeTemplateXlsx("机构导入模板", headers, samples, guides);
        return new ExportFile("机构导入模板.xlsx", bytes);
    }

    public ExcelImportResult importOrgs(MultipartFile file, boolean updateExisting) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(400, "请选择需要导入的 Excel 文件");
        }
        if (updateExisting) {
            StpUtil.checkPermission("sys:org:edit");
        }

        SlimExcelUtil.ExcelReadData readData = SlimExcelUtil.readXlsx(file.getInputStream());
        List<SlimExcelUtil.ExcelRow> rows = readData.rows();
        if (rows.isEmpty()) {
            return new ExcelImportResult(0, 0, 0, 0, 0, List.of());
        }

        Map<String, SysOrgEntity> orgByCode = new HashMap<>();
        for (SysOrgEntity o : sysOrgMapper.selectList(null)) {
            if (o.getOrgCode() != null) orgByCode.put(o.getOrgCode().trim(), o);
        }

        Map<String, String> areaNameByCode = new HashMap<>();
        for (SysAreaEntity a : sysAreaMapper.selectList(null)) {
            if (a.getAreaCode() != null) areaNameByCode.put(a.getAreaCode().trim(), a.getAreaName());
        }

        int created = 0;
        int updated = 0;
        int skipped = 0;
        int failed = 0;
        List<ExcelImportResult.RowError> errors = new ArrayList<>();

        for (SlimExcelUtil.ExcelRow row : rows) {
            int rowNum = row.rowNum();
            String orgCode = row.get("机构编号", "编码", "orgCode");
            String orgName = row.get("机构名称", "名称", "orgName");
            if (orgCode.isEmpty() || orgName.isEmpty()) {
                failed++;
                errors.add(new ExcelImportResult.RowError(rowNum, orgCode.isEmpty() ? "-" : orgCode, "FAILED", "机构编号和机构名称均不能为空"));
                continue;
            }

            try {
                String parentCode = row.get("上级机构编号", "父级机构编号");
                String targetParentId = "0";
                if (!parentCode.isEmpty()) {
                    if (parentCode.equals(orgCode)) {
                        failed++;
                        errors.add(new ExcelImportResult.RowError(rowNum, orgCode, "FAILED", "上级机构编号不能指向自身"));
                        continue;
                    }
                    SysOrgEntity parent = orgByCode.get(parentCode);
                    if (parent == null) {
                        failed++;
                        errors.add(new ExcelImportResult.RowError(rowNum, orgCode, "FAILED", "未找到上级机构编号：" + parentCode + "（请确保上级机构已存在或排在更前面行）"));
                        continue;
                    }
                    targetParentId = parent.getId();
                }

                String shortName = row.get("机构简称", "简称");
                String orgType = row.get("机构类型", "类型");
                String areaCode = row.get("行政区划编码", "区划编码");
                String areaName = row.get("行政区划名称", "区划名称");
                if (areaName.isEmpty() && !areaCode.isEmpty()) {
                    areaName = areaNameByCode.getOrDefault(areaCode, "");
                }
                String independentText = row.get("独立核算");
                String formalText = row.get("正式机构");
                String statusText = row.get("状态");
                String address = row.get("地址", "机构地址");

                SysOrgEntity existing = orgByCode.get(orgCode);
                if (existing != null) {
                    if (!updateExisting) {
                        skipped++;
                        errors.add(new ExcelImportResult.RowError(rowNum, orgCode, "SKIPPED", "机构编号已存在，已跳过（如需覆盖请勾选覆盖更新）"));
                        continue;
                    }
                    if (!"0".equals(targetParentId) && isDescendantOrg(existing.getId(), targetParentId)) {
                        failed++;
                        errors.add(new ExcelImportResult.RowError(rowNum, orgCode, "FAILED", "上级机构不能选择当前机构的下级节点"));
                        continue;
                    }
                    String oldName = existing.getOrgName();
                    String oldAncestors = existing.getAncestors() == null || existing.getAncestors().isBlank() ? "0" : existing.getAncestors();
                    boolean parentChanged = !parentCode.isEmpty() && !Objects.equals(targetParentId, existing.getParentId());
                    String newAncestors = oldAncestors;

                    existing.setOrgName(orgName);
                    if (parentChanged) {
                        existing.setParentId(targetParentId);
                        newAncestors = resolveAncestors(targetParentId);
                        existing.setAncestors(newAncestors);
                    }
                    if (!shortName.isEmpty()) existing.setShortName(shortName);
                    if (!orgType.isEmpty()) existing.setOrgType(orgType);
                    if (!areaCode.isEmpty()) existing.setAreaCode(areaCode);
                    if (!areaName.isEmpty()) existing.setAreaName(areaName);
                    if (!independentText.isEmpty()) existing.setIndependent(parseYesNo(independentText, false));
                    if (!formalText.isEmpty()) existing.setFormal(parseYesNo(formalText, true));
                    if (!statusText.isEmpty()) existing.setDisabled(parseOrgDisabled(statusText));
                    if (!address.isEmpty()) existing.setAddress(address);
                    sysOrgMapper.updateById(existing);

                    if (parentChanged) {
                        cascadeUpdateDescendantsAncestors(existing.getId(), oldAncestors + "," + existing.getId(), newAncestors + "," + existing.getId());
                    }
                    if (!Objects.equals(oldName, orgName)) {
                        sysUserMapper.update(null, new LambdaUpdateWrapper<SysUserEntity>()
                                .eq(SysUserEntity::getOrgId, existing.getId())
                                .set(SysUserEntity::getOrgName, orgName));
                    }
                    updated++;
                } else {
                    SysOrgEntity entity = new SysOrgEntity();
                    entity.setOrgCode(orgCode);
                    entity.setOrgName(orgName);
                    entity.setParentId(targetParentId);
                    entity.setAncestors(resolveAncestors(targetParentId));
                    entity.setShortName(shortName);
                    entity.setOrgType(orgType.isEmpty() ? "部门" : orgType);
                    entity.setAreaCode(areaCode);
                    entity.setAreaName(areaName);
                    entity.setIndependent(parseYesNo(independentText, false));
                    entity.setFormal(parseYesNo(formalText, true));
                    entity.setDisabled(parseOrgDisabled(statusText));
                    entity.setAddress(address);
                    entity.setSortNo(50);
                    sysOrgMapper.insert(entity);
                    orgByCode.put(orgCode, entity);
                    created++;
                }
            } catch (Exception ex) {
                failed++;
                errors.add(new ExcelImportResult.RowError(rowNum, orgCode, "FAILED",
                        ex.getMessage() == null ? "写入失败" : ex.getMessage()));
            }
        }

        return new ExcelImportResult(rows.size(), created, updated, skipped, failed, errors);
    }

    private LambdaQueryWrapper<SysOrgEntity> buildOrgQuery(String areaCode, String orgCode, String orgName) {
        return new LambdaQueryWrapper<SysOrgEntity>()
                .eq(areaCode != null && !areaCode.isBlank() && !"440300".equals(areaCode),
                        SysOrgEntity::getAreaCode, areaCode)
                .like(orgCode != null && !orgCode.isBlank(), SysOrgEntity::getOrgCode, orgCode == null ? null : orgCode.trim())
                .like(orgName != null && !orgName.isBlank(), SysOrgEntity::getOrgName, orgName == null ? null : orgName.trim())
                .orderByAsc(SysOrgEntity::getSortNo)
                .orderByDesc(SysOrgEntity::getCreateTime);
    }

    private List<OrgTreeNode> buildOrgTree(String parentId, Map<String, List<SysOrgEntity>> byParent, Set<String> visited) {
        List<OrgTreeNode> nodes = new ArrayList<>();
        for (SysOrgEntity o : byParent.getOrDefault(parentId, List.of())) {
            if (!visited.add(o.getId())) continue;
            nodes.add(new OrgTreeNode(o.getId(), o.getParentId(), o.getOrgCode(), o.getOrgName(), buildOrgTree(o.getId(), byParent, visited)));
        }
        return nodes;
    }

    private List<AreaNode> buildAreaTree(
            String parentId,
            Map<String, List<SysAreaEntity>> byParent,
            Map<String, Long> countByArea,
            long totalOrgs
    ) {
        List<SysAreaEntity> childrenEntities = byParent.getOrDefault(parentId, List.of());
        List<AreaNode> nodes = new ArrayList<>();
        for (SysAreaEntity a : childrenEntities) {
            List<AreaNode> children = buildAreaTree(a.getId(), byParent, countByArea, totalOrgs);
            long cnt = "0".equals(parentId)
                    ? totalOrgs
                    : countByArea.getOrDefault(a.getAreaCode(), 0L);
            nodes.add(new AreaNode(a.getId(), a.getAreaCode(), a.getAreaName(), cnt, children));
        }
        return nodes;
    }

    private static boolean parseYesNo(String text, boolean defaultVal) {
        if (text == null || text.isBlank()) return defaultVal;
        String t = text.trim();
        if ("是".equals(t) || "true".equalsIgnoreCase(t) || "1".equals(t) || "Y".equalsIgnoreCase(t)) return true;
        if ("否".equals(t) || "false".equalsIgnoreCase(t) || "0".equals(t) || "N".equalsIgnoreCase(t)) return false;
        return defaultVal;
    }

    private static boolean parseOrgDisabled(String text) {
        if (text == null || text.isBlank()) return false;
        String t = text.trim();
        return "禁用".equals(t) || "停用".equals(t) || "已禁用".equals(t) || "true".equalsIgnoreCase(t) || "1".equals(t);
    }

    private boolean isDescendantOrg(String orgId, String candidateParentId) {
        List<SysOrgEntity> all = sysOrgMapper.selectList(null);
        Map<String, String> parentMap = new HashMap<>();
        for (SysOrgEntity o : all) {
            parentMap.put(o.getId(), o.getParentId());
        }
        Set<String> seen = new HashSet<>();
        String cur = candidateParentId;
        while (cur != null && !cur.isBlank() && !"0".equals(cur) && seen.add(cur)) {
            if (orgId.equals(cur)) {
                return true;
            }
            cur = parentMap.get(cur);
        }
        return false;
    }

    private void cascadeUpdateDescendantsAncestors(String orgId, String oldPrefix, String newPrefix) {
        List<SysOrgEntity> all = sysOrgMapper.selectList(null);
        for (SysOrgEntity o : all) {
            String anc = o.getAncestors();
            if (anc == null || anc.isBlank()) continue;
            if (anc.equals(oldPrefix) || anc.startsWith(oldPrefix + ",")) {
                o.setAncestors(newPrefix + anc.substring(oldPrefix.length()));
                sysOrgMapper.updateById(o);
            } else if (orgId.equals(o.getParentId())) {
                o.setAncestors(newPrefix);
                sysOrgMapper.updateById(o);
            }
        }
    }

    private String resolveAncestors(String parentId) {
        if (parentId == null || parentId.isBlank() || "0".equals(parentId)) {
            return "0";
        }
        SysOrgEntity parent = sysOrgMapper.selectById(parentId);
        if (parent == null) {
            return "0";
        }
        String parentAnc = (parent.getAncestors() == null || parent.getAncestors().isBlank()) ? "0" : parent.getAncestors();
        return parentAnc + "," + parent.getId();
    }
}
