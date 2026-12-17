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
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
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
    private static final String ALL_AREA_NODE_ID = "ALL";

    private final SysAreaMapper sysAreaMapper;
    private final SysOrgMapper sysOrgMapper;
    private final SysUserMapper sysUserMapper;
    private final SysRoleOrgMapper sysRoleOrgMapper;
    private final TransactionTemplate transactionTemplate;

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
        Set<String> visited = new HashSet<>();
        List<OrgTreeNode> roots = buildOrgTree("0", byParent, visited);
        for (SysOrgEntity org : all) {
            if (visited.add(org.getId())) {
                roots.add(new OrgTreeNode(org.getId(), "0", org.getOrgCode(), org.getOrgName(),
                        buildOrgTree(org.getId(), byParent, visited)));
            }
        }
        return roots;
    }

    public List<OrgUserStat> queryOrgUserStats(int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 30));
        return sysOrgMapper.selectOrgUserStats(safeLimit).stream()
                .map(row -> new OrgUserStat(
                        row.orgId(),
                        row.orgName() == null || row.orgName().isBlank() ? "未分配机构" : row.orgName(),
                        row.userCount(),
                        row.activeCount()
                ))
                .toList();
    }

    public List<AreaNode> queryAreaTree() {
        List<SysAreaEntity> areas = sysAreaMapper.selectList(
                new LambdaQueryWrapper<SysAreaEntity>().orderByAsc(SysAreaEntity::getSortNo)
        );
        List<SysOrgEntity> orgs = sysOrgMapper.selectList(
                new LambdaQueryWrapper<SysOrgEntity>().select(SysOrgEntity::getAreaCode)
        );

        Map<String, Long> countByArea = new HashMap<>();
        for (SysOrgEntity org : orgs) {
            if (org.getAreaCode() != null && !org.getAreaCode().isBlank()) {
                countByArea.merge(org.getAreaCode().trim(), 1L, Long::sum);
            }
        }
        long totalOrgs = orgs.size();

        Map<String, List<SysAreaEntity>> byParent = new LinkedHashMap<>();
        for (SysAreaEntity a : areas) {
            String pid = a.getParentId() == null ? "0" : a.getParentId();
            byParent.computeIfAbsent(pid, k -> new ArrayList<>()).add(a);
        }
        List<AreaNode> children = buildAreaTree("0", byParent, countByArea, new HashSet<>());
        return List.of(new AreaNode(ALL_AREA_NODE_ID, "", "全部区域", totalOrgs, children));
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
        entity.setAncestors(resolveAncestors(pid, null));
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
        SysOrgEntity saved = applyOrgUpdate(existing, new OrgUpdatePayload(
                newCode,
                req.orgName().trim(),
                req.parentId(),
                req.areaCode() == null ? null : req.areaCode().trim(),
                req.areaName() == null ? null : req.areaName().trim(),
                req.orgType() == null ? null : req.orgType().trim(),
                req.shortName() == null ? null : req.shortName().trim(),
                req.independent(),
                req.formal(),
                req.disabled(),
                req.address()
        ));
        return OrgRecord.from(sysOrgMapper.selectById(saved.getId()));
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
        List<SysOrgEntity> list = SlimExcelUtil.fetchExportRows(sysOrgMapper, qw.orderByAsc(SysOrgEntity::getId), MAX_EXPORT_ROWS);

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

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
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

        Map<String, String> orgByCode = new HashMap<>();
        for (SysOrgEntity o : sysOrgMapper.selectList(null)) {
            if (o.getOrgCode() != null) orgByCode.put(o.getOrgCode().trim(), o.getId());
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
                    targetParentId = orgByCode.get(parentCode);
                    if (targetParentId == null) {
                        failed++;
                        errors.add(new ExcelImportResult.RowError(rowNum, orgCode, "FAILED", "未找到上级机构编号：" + parentCode + "（请确保上级机构已存在或排在更前面行）"));
                        continue;
                    }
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

                String existingId = orgByCode.get(orgCode);
                if (existingId != null) {
                    if (!updateExisting) {
                        skipped++;
                        errors.add(new ExcelImportResult.RowError(rowNum, orgCode, "SKIPPED", "机构编号已存在，已跳过（如需覆盖请勾选覆盖更新）"));
                        continue;
                    }
                    final String parentIdForUpdate = parentCode.isEmpty() ? null : targetParentId;
                    final String resolvedAreaName = areaName;
                    transactionTemplate.executeWithoutResult(status -> {
                        SysOrgEntity fresh = sysOrgMapper.selectById(existingId);
                        if (fresh == null) {
                            throw new BusinessException(404, "机构不存在或已删除：" + orgCode);
                        }
                        applyOrgUpdate(fresh, new OrgUpdatePayload(
                                fresh.getOrgCode(),
                                orgName,
                                parentIdForUpdate,
                                areaCode.isEmpty() ? null : areaCode,
                                resolvedAreaName.isEmpty() ? null : resolvedAreaName,
                                orgType.isEmpty() ? null : orgType,
                                shortName.isEmpty() ? null : shortName,
                                independentText.isEmpty() ? null : parseYesNo(independentText, false),
                                formalText.isEmpty() ? null : parseYesNo(formalText, true),
                                statusText.isEmpty() ? null : parseOrgDisabled(statusText),
                                address.isEmpty() ? null : address
                        ));
                    });
                    updated++;
                } else {
                    final String finalParentId = targetParentId;
                    final String resolvedAreaName = areaName;
                    SysOrgEntity createdEntity = transactionTemplate.execute(status -> {
                        SysOrgEntity entity = new SysOrgEntity();
                        entity.setOrgCode(orgCode);
                        entity.setOrgName(orgName);
                        entity.setParentId(finalParentId);
                        entity.setAncestors(resolveAncestors(finalParentId, null));
                        entity.setShortName(shortName);
                        entity.setOrgType(orgType.isEmpty() ? "部门" : orgType);
                        entity.setAreaCode(areaCode);
                        entity.setAreaName(resolvedAreaName);
                        entity.setIndependent(parseYesNo(independentText, false));
                        entity.setFormal(parseYesNo(formalText, true));
                        entity.setDisabled(parseOrgDisabled(statusText));
                        entity.setAddress(address);
                        entity.setSortNo(50);
                        if (sysOrgMapper.insert(entity) != 1) throw new BusinessException(409, "机构新增失败");
                        return entity;
                    });
                    if (createdEntity != null) {
                        orgByCode.put(orgCode, createdEntity.getId());
                    }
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

    private record OrgUpdatePayload(
            String orgCode,
            String orgName,
            String parentId,
            String areaCode,
            String areaName,
            String orgType,
            String shortName,
            Boolean independent,
            Boolean formal,
            Boolean disabled,
            String address
    ) {}

    /**
     * 统一的机构更新核心逻辑（供页面编辑与 Excel 覆盖导入复用）：
     * 校验上级环路、更新基础字段、级联维护下级祖级路径并同步归属用户机构冗余字段
     */
    private SysOrgEntity applyOrgUpdate(SysOrgEntity existing, OrgUpdatePayload payload) {
        String oldCode = existing.getOrgCode();
        String oldName = existing.getOrgName();
        String parentId = payload.parentId() == null ? existing.getParentId() : payload.parentId();
        String targetPid = parentId == null || parentId.isBlank() ? "0" : parentId.trim();
        String newAncestors = resolveAncestors(targetPid, existing.getId());
        boolean pathChanged = !targetPid.equals(existing.getParentId()) || !newAncestors.equals(existing.getAncestors());

        existing.setOrgCode(payload.orgCode());
        existing.setOrgName(payload.orgName());

        existing.setParentId(targetPid);
        existing.setAncestors(newAncestors);
        if (payload.areaCode() != null) existing.setAreaCode(payload.areaCode());
        if (payload.areaName() != null) existing.setAreaName(payload.areaName());
        if (payload.orgType() != null) existing.setOrgType(payload.orgType());
        if (payload.shortName() != null) existing.setShortName(payload.shortName());
        if (payload.independent() != null) existing.setIndependent(payload.independent());
        if (payload.formal() != null) existing.setFormal(payload.formal());
        if (payload.disabled() != null) existing.setDisabled(payload.disabled());
        if (payload.address() != null) existing.setAddress(payload.address());
        updateChecked(existing);

        if (pathChanged) cascadeUpdateDescendantsAncestors(existing);
        if (!Objects.equals(oldCode, payload.orgCode()) || !Objects.equals(oldName, payload.orgName())) {
            sysUserMapper.update(null, new LambdaUpdateWrapper<SysUserEntity>()
                    .eq(SysUserEntity::getOrgId, existing.getId())
                    .set(SysUserEntity::getOrgCode, payload.orgCode())
                    .set(SysUserEntity::getOrgName, payload.orgName()));
        }
        return existing;
    }

    private LambdaQueryWrapper<SysOrgEntity> buildOrgQuery(String areaCode, String orgCode, String orgName) {
        LambdaQueryWrapper<SysOrgEntity> qw = new LambdaQueryWrapper<>();
        if (areaCode != null && !areaCode.isBlank()) {
            Set<String> areaCodes = collectAreaCodesWithDescendants(areaCode.trim());
            if (areaCodes.size() == 1) {
                qw.eq(SysOrgEntity::getAreaCode, areaCodes.iterator().next());
            } else {
                qw.in(SysOrgEntity::getAreaCode, areaCodes);
            }
        }
        return qw.like(orgCode != null && !orgCode.isBlank(), SysOrgEntity::getOrgCode, orgCode == null ? null : orgCode.trim())
                .like(orgName != null && !orgName.isBlank(), SysOrgEntity::getOrgName, orgName == null ? null : orgName.trim())
                .orderByAsc(SysOrgEntity::getSortNo)
                .orderByDesc(SysOrgEntity::getCreateTime);
    }

    /**
     * 按实际行政区划树收集指定区划及其全部下级区划编码，避免对特定城市编码硬编码
     */
    private Set<String> collectAreaCodesWithDescendants(String targetAreaCode) {
        Set<String> codes = new LinkedHashSet<>();
        codes.add(targetAreaCode);
        List<SysAreaEntity> areas = sysAreaMapper.selectList(
                new LambdaQueryWrapper<SysAreaEntity>()
                        .select(SysAreaEntity::getId, SysAreaEntity::getAreaCode, SysAreaEntity::getParentId)
        );
        Map<String, List<SysAreaEntity>> byParent = new HashMap<>();
        List<SysAreaEntity> matchedRoots = new ArrayList<>();
        for (SysAreaEntity a : areas) {
            String pid = a.getParentId() == null ? "0" : a.getParentId();
            byParent.computeIfAbsent(pid, k -> new ArrayList<>()).add(a);
            if (targetAreaCode.equals(a.getAreaCode())) {
                matchedRoots.add(a);
            }
        }
        Deque<SysAreaEntity> queue = new ArrayDeque<>(matchedRoots);
        Set<String> visitedIds = new HashSet<>();
        while (!queue.isEmpty()) {
            SysAreaEntity cur = queue.poll();
            if (!visitedIds.add(cur.getId())) continue;
            if (cur.getAreaCode() != null && !cur.getAreaCode().isBlank()) {
                codes.add(cur.getAreaCode().trim());
            }
            for (SysAreaEntity child : byParent.getOrDefault(cur.getId(), List.of())) {
                queue.offer(child);
            }
        }
        return codes;
    }

    private List<OrgTreeNode> buildOrgTree(String parentId, Map<String, List<SysOrgEntity>> byParent, Set<String> visited) {
        List<OrgTreeNode> nodes = new ArrayList<>();
        for (SysOrgEntity o : byParent.getOrDefault(parentId, List.of())) {
            if (!visited.add(o.getId())) continue;
            nodes.add(new OrgTreeNode(o.getId(), parentId, o.getOrgCode(), o.getOrgName(), buildOrgTree(o.getId(), byParent, visited)));
        }
        return nodes;
    }

    private List<AreaNode> buildAreaTree(
            String parentId,
            Map<String, List<SysAreaEntity>> byParent,
            Map<String, Long> countByArea,
            Set<String> visited
    ) {
        List<SysAreaEntity> childrenEntities = byParent.getOrDefault(parentId, List.of());
        List<AreaNode> nodes = new ArrayList<>();
        for (SysAreaEntity a : childrenEntities) {
            if (!visited.add(a.getId())) continue;
            List<AreaNode> children = buildAreaTree(a.getId(), byParent, countByArea, visited);
            long selfCount = a.getAreaCode() == null ? 0L : countByArea.getOrDefault(a.getAreaCode().trim(), 0L);
            long descendantCount = children.stream().mapToLong(AreaNode::orgCount).sum();
            nodes.add(new AreaNode(a.getId(), a.getAreaCode(), a.getAreaName(), selfCount + descendantCount, children));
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

    private void updateChecked(SysOrgEntity org) {
        if (sysOrgMapper.updateById(org) != 1) throw new BusinessException(409, "机构已失效，请刷新后重试");
    }

    private void cascadeUpdateDescendantsAncestors(SysOrgEntity root) {
        Map<String, String> paths = Map.of(root.getId(), root.getAncestors() + "," + root.getId());
        Set<String> seen = new HashSet<>(paths.keySet());
        while (!paths.isEmpty()) {
            List<SysOrgEntity> children = sysOrgMapper.selectList(new LambdaQueryWrapper<SysOrgEntity>()
                    .in(SysOrgEntity::getParentId, paths.keySet()));
            Map<String, String> next = new HashMap<>();
            for (SysOrgEntity child : children) {
                if (!seen.add(child.getId())) throw new BusinessException(400, "机构层级存在循环");
                String path = paths.get(child.getParentId());
                child.setAncestors(path);
                updateChecked(child);
                next.put(child.getId(), path + "," + child.getId());
            }
            paths = next;
        }
    }

    private String resolveAncestors(String parentId, String orgId) {
        Deque<String> path = new ArrayDeque<>();
        Set<String> seen = new HashSet<>();
        if (orgId != null) seen.add(orgId);
        String current = parentId;
        while (current != null && !current.isBlank() && !"0".equals(current)) {
            if (!seen.add(current)) throw new BusinessException(400, "上级机构不能指向自身、下级或循环层级");
            SysOrgEntity parent = sysOrgMapper.selectById(current);
            if (parent == null || Boolean.TRUE.equals(parent.getDisabled())) {
                throw new BusinessException(400, "上级机构不存在或已停用");
            }
            path.addFirst(current);
            current = parent.getParentId();
        }
        path.addFirst("0");
        return String.join(",", path);
    }
}
