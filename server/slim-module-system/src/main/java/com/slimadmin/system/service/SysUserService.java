package com.slimadmin.system.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.framework.crypto.PasswordUtil;
import com.slimadmin.framework.datascope.DataScope;
import com.slimadmin.framework.datascope.DataScopePolicy;
import com.slimadmin.framework.datascope.DataScopeResolver;
import com.slimadmin.framework.excel.ExcelImportResult;
import com.slimadmin.framework.excel.SlimExcelUtil;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.system.domain.SysOrgEntity;
import com.slimadmin.system.domain.SysPostEntity;
import com.slimadmin.system.domain.SysRoleEntity;
import com.slimadmin.system.domain.SysUserPostEntity;
import com.slimadmin.system.domain.SysUserRoleEntity;
import com.slimadmin.system.mapper.SysOrgMapper;
import com.slimadmin.system.mapper.SysPostMapper;
import com.slimadmin.system.mapper.SysRoleMapper;
import com.slimadmin.system.mapper.SysUserPostMapper;
import com.slimadmin.system.mapper.SysUserRoleMapper;
import com.slimadmin.system.security.StpInterfaceImpl;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 用户管理核心业务服务（CRUD、角色批量授权、数据权限校验、Excel 导入导出）
 */
@Service
@RequiredArgsConstructor
public class SysUserService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter FILE_TS_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final int MAX_EXPORT_ROWS = 10000;

    private final SysUserMapper sysUserMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserPostMapper userPostMapper;
    private final SysPostMapper postMapper;
    private final SysOrgMapper orgMapper;
    private final SystemCacheService cacheService;
    private final DataScopeResolver dataScopeResolver;
    private final TransactionTemplate transactionTemplate;

    public record UserRecord(
            String id,
            String username,
            String realName,
            String employeeNo,
            String avatar,
            String phone,
            String email,
            String orgId,
            String orgCode,
            String orgName,
            String gender,
            boolean disabled,
            String remark,
            List<String> roleIds,
            List<String> roleNames,
            List<String> postIds,
            List<String> postNames,
            String createTime
    ) {}

    public record UserSaveRequest(
            String id,
            @NotBlank(message = "登录账号不能为空") String username,
            @NotBlank(message = "姓名不能为空") String realName,
            String password,
            String employeeNo,
            String phone,
            String email,
            String orgId,
            String gender,
            Boolean disabled,
            String remark,
            List<String> roleIds,
            List<String> postIds
    ) {}

    public record AssignRolesRequest(List<String> roleIds) {}

    public record BatchAssignRolesRequest(
            List<String> userIds,
            List<String> roleIds,
            String mode
    ) {}

    public record BatchAssignResult(String message, int count) {}

    public record ExportFile(String filename, byte[] bytes) {}

    @DataScope(table = "sys_user", orgColumn = "org_id", userColumn = "id")
    public PageResult<UserRecord> pageUsers(
            String username,
            String realName,
            String orgId,
            Boolean disabled,
            long pageNum,
            long pageSize
    ) {
        LambdaQueryWrapper<SysUserEntity> qw = buildUserQuery(username, realName, orgId, disabled);
        Page<SysUserEntity> page = sysUserMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        List<SysUserEntity> users = page.getRecords();
        if (users.isEmpty()) {
            return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), List.of());
        }

        List<String> userIds = users.stream().map(SysUserEntity::getId).toList();
        List<SysUserRoleEntity> roleLinks = userRoleMapper.selectList(
                new LambdaQueryWrapper<SysUserRoleEntity>().in(SysUserRoleEntity::getUserId, userIds)
        );
        Map<String, SysRoleEntity> roleById = new HashMap<>();
        roleMapper.selectList(null).forEach(r -> roleById.put(r.getId(), r));
        Map<String, List<String>> roleIdsMap = new HashMap<>();
        Map<String, List<String>> roleNamesMap = new HashMap<>();
        for (SysUserRoleEntity link : roleLinks) {
            SysRoleEntity role = roleById.get(link.getRoleId());
            if (role != null) {
                roleIdsMap.computeIfAbsent(link.getUserId(), k -> new ArrayList<>()).add(role.getId());
                roleNamesMap.computeIfAbsent(link.getUserId(), k -> new ArrayList<>()).add(role.getRoleName());
            }
        }

        List<SysUserPostEntity> postLinks = userPostMapper.selectList(
                new LambdaQueryWrapper<SysUserPostEntity>().in(SysUserPostEntity::getUserId, userIds)
        );
        Map<String, SysPostEntity> postById = new HashMap<>();
        postMapper.selectList(null).forEach(p -> postById.put(p.getId(), p));
        Map<String, List<String>> postIdsMap = new HashMap<>();
        Map<String, List<String>> postNamesMap = new HashMap<>();
        for (SysUserPostEntity link : postLinks) {
            SysPostEntity post = postById.get(link.getPostId());
            if (post != null) {
                postIdsMap.computeIfAbsent(link.getUserId(), k -> new ArrayList<>()).add(post.getId());
                postNamesMap.computeIfAbsent(link.getUserId(), k -> new ArrayList<>()).add(post.getPostName());
            }
        }

        List<UserRecord> records = users.stream().map(u -> new UserRecord(
                u.getId(),
                u.getUsername(),
                u.getRealName(),
                u.getEmployeeNo() == null ? "" : u.getEmployeeNo(),
                u.getAvatar() == null ? "" : u.getAvatar(),
                u.getPhone() == null ? "" : u.getPhone(),
                u.getEmail() == null ? "" : u.getEmail(),
                u.getOrgId() == null ? "" : u.getOrgId(),
                u.getOrgCode() == null ? "" : u.getOrgCode(),
                u.getOrgName() == null ? "" : u.getOrgName(),
                u.getGender() == null ? "1" : u.getGender(),
                Boolean.TRUE.equals(u.getDisabled()),
                u.getRemark() == null ? "" : u.getRemark(),
                roleIdsMap.getOrDefault(u.getId(), List.of()),
                roleNamesMap.getOrDefault(u.getId(), List.of()),
                postIdsMap.getOrDefault(u.getId(), List.of()),
                postNamesMap.getOrDefault(u.getId(), List.of()),
                u.getCreateTime() == null ? "" : u.getCreateTime().format(DT_FMT)
        )).toList();

        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), records);
    }

    @Transactional(rollbackFor = Exception.class)
    public String saveUser(UserSaveRequest req) {
        Long exists = sysUserMapper.selectCount(
                new LambdaQueryWrapper<SysUserEntity>().eq(SysUserEntity::getUsername, req.username().trim())
        );
        if (exists != null && exists > 0) {
            throw new BusinessException(400, "登录账号已存在：" + req.username());
        }
        SysUserEntity entity = new SysUserEntity();
        entity.setUsername(req.username().trim());
        entity.setRealName(req.realName().trim());
        String defaultPwd = cacheService.getConfigValue("sys.user.initPassword", "1");
        String rawPwd = (req.password() == null || req.password().isBlank()) ? defaultPwd : req.password();
        entity.setPasswordHash(PasswordUtil.encode(rawPwd));
        entity.setEmployeeNo(req.employeeNo());
        entity.setPhone(req.phone());
        entity.setEmail(req.email());
        entity.setGender(req.gender() == null || req.gender().isBlank() ? "1" : req.gender());
        entity.setDisabled(Boolean.TRUE.equals(req.disabled()));
        entity.setRemark(req.remark());
        fillOrg(entity, req.orgId());
        sysUserMapper.insert(entity);

        replaceUserRoles(entity.getId(), req.roleIds());
        replaceUserPosts(entity.getId(), req.postIds());
        return entity.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateUser(UserSaveRequest req) {
        if (req.id() == null || req.id().isBlank()) {
            throw new BusinessException(400, "用户 ID 不能为空");
        }
        SysUserEntity existing = sysUserMapper.selectById(req.id());
        if (existing == null) {
            throw new BusinessException(404, "用户不存在");
        }
        assertTargetUserInScope(existing);
        if ("admin".equals(existing.getUsername()) && Boolean.TRUE.equals(req.disabled())) {
            throw new BusinessException(400, "内置超级管理员账号不可禁用");
        }
        String currentUserId = StpUtil.getLoginIdAsString();
        if (currentUserId.equals(existing.getId()) && Boolean.TRUE.equals(req.disabled())) {
            throw new BusinessException(400, "不可禁用当前登录账号");
        }
        boolean wasDisabled = Boolean.TRUE.equals(existing.getDisabled());
        existing.setRealName(req.realName().trim());
        if (req.employeeNo() != null) existing.setEmployeeNo(req.employeeNo().trim());
        if (req.phone() != null) existing.setPhone(req.phone().trim());
        if (req.email() != null) existing.setEmail(req.email().trim());
        if (req.gender() != null) existing.setGender(req.gender());
        if (req.disabled() != null) existing.setDisabled(req.disabled());
        if (req.remark() != null) existing.setRemark(req.remark());
        boolean clearOrg = false;
        if (req.orgId() != null) {
            if (req.orgId().isBlank()) {
                clearOrg = true;
                existing.setOrgId(null);
                existing.setOrgCode(null);
                existing.setOrgName(null);
            } else {
                fillOrg(existing, req.orgId().trim());
            }
        }
        sysUserMapper.updateById(existing);
        if (clearOrg) {
            sysUserMapper.update(null, new LambdaUpdateWrapper<SysUserEntity>()
                    .eq(SysUserEntity::getId, existing.getId())
                    .set(SysUserEntity::getOrgId, null)
                    .set(SysUserEntity::getOrgCode, null)
                    .set(SysUserEntity::getOrgName, null));
        }

        if (req.roleIds() != null) {
            replaceUserRoles(existing, req.roleIds());
        }
        if (req.postIds() != null) {
            replaceUserPosts(existing.getId(), req.postIds());
        }
        if (!wasDisabled && Boolean.TRUE.equals(existing.getDisabled())) {
            StpUtil.kickout(existing.getId());
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void resetPassword(String id, String password) {
        SysUserEntity existing = sysUserMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "用户不存在");
        }
        assertTargetUserInScope(existing);
        String defaultPwd = cacheService.getConfigValue("sys.user.initPassword", "1");
        String raw = (password == null || password.isBlank()) ? defaultPwd : password;
        existing.setPasswordHash(PasswordUtil.encode(raw));
        sysUserMapper.updateById(existing);
        StpUtil.kickout(existing.getId());
    }

    @Transactional(rollbackFor = Exception.class)
    public void assignRoles(String id, List<String> roleIds) {
        SysUserEntity existing = sysUserMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "用户不存在");
        }
        assertTargetUserInScope(existing);
        replaceUserRoles(existing, roleIds == null ? List.of() : roleIds);
    }

    @Transactional(rollbackFor = Exception.class)
    public BatchAssignResult batchAssignRoles(BatchAssignRolesRequest req) {
        if (req == null || req.userIds() == null || req.userIds().isEmpty()) {
            throw new BusinessException(400, "请至少选择一名用户");
        }
        String mode = (req.mode() == null || req.mode().isBlank()) ? "APPEND" : req.mode().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("APPEND", "REPLACE", "REMOVE").contains(mode)) {
            throw new BusinessException(400, "不支持的批量授权模式：" + mode);
        }
        List<String> roleIds = req.roleIds() == null ? List.of()
                : req.roleIds().stream().filter(r -> r != null && !r.isBlank()).distinct().toList();
        if (!"REPLACE".equals(mode) && roleIds.isEmpty()) {
            throw new BusinessException(400, "请至少选择一个角色");
        }

        List<String> userIds = req.userIds().stream().filter(u -> u != null && !u.isBlank()).distinct().toList();
        List<SysUserEntity> users = sysUserMapper.selectBatchIds(userIds);
        if (users.isEmpty()) {
            throw new BusinessException(404, "未找到有效的目标用户");
        }

        SysRoleEntity adminRole = roleMapper.selectOne(
                new LambdaQueryWrapper<SysRoleEntity>()
                        .eq(SysRoleEntity::getRoleCode, StpInterfaceImpl.SUPER_ADMIN_ROLE)
                        .last("LIMIT 1")
        );
        String adminRoleId = adminRole == null ? null : adminRole.getId();

        for (SysUserEntity user : users) {
            assertTargetUserInScope(user);
            String uid = user.getId();
            boolean isBuiltInAdmin = "admin".equals(user.getUsername());
            switch (mode) {
                case "APPEND" -> {
                    Set<String> current = userRoleMapper.selectList(
                            new LambdaQueryWrapper<SysUserRoleEntity>().eq(SysUserRoleEntity::getUserId, uid)
                    ).stream().map(SysUserRoleEntity::getRoleId).collect(Collectors.toSet());
                    for (String rid : roleIds) {
                        if (!current.contains(rid)) {
                            userRoleMapper.insert(new SysUserRoleEntity(uid, rid));
                        }
                    }
                }
                case "REPLACE" -> {
                    List<String> targetRoles = new ArrayList<>(roleIds);
                    if (isBuiltInAdmin && adminRoleId != null && !targetRoles.contains(adminRoleId)) {
                        targetRoles.add(adminRoleId);
                    }
                    replaceUserRoles(uid, targetRoles);
                }
                case "REMOVE" -> {
                    List<String> toRemove = roleIds.stream()
                            .filter(rid -> !(isBuiltInAdmin && rid.equals(adminRoleId)))
                            .toList();
                    if (!toRemove.isEmpty()) {
                        userRoleMapper.delete(
                                new LambdaQueryWrapper<SysUserRoleEntity>()
                                        .eq(SysUserRoleEntity::getUserId, uid)
                                        .in(SysUserRoleEntity::getRoleId, toRemove)
                        );
                    }
                }
            }
        }
        String label = switch (mode) {
            case "APPEND" -> "追加角色";
            case "REPLACE" -> "覆盖角色";
            default -> "移除角色";
        };
        return new BatchAssignResult("已为 " + users.size() + " 名用户完成" + label, users.size());
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteUser(String id) {
        SysUserEntity existing = sysUserMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "用户不存在或已删除");
        }
        assertTargetUserInScope(existing);
        if ("admin".equals(existing.getUsername())) {
            throw new BusinessException(400, "内置超级管理员账号不可删除");
        }
        if (StpUtil.getLoginIdAsString().equals(existing.getId())) {
            throw new BusinessException(400, "不可删除当前登录账号");
        }
        sysUserMapper.deleteById(id);
        userRoleMapper.delete(new LambdaQueryWrapper<SysUserRoleEntity>().eq(SysUserRoleEntity::getUserId, id));
        userPostMapper.delete(new LambdaQueryWrapper<SysUserPostEntity>().eq(SysUserPostEntity::getUserId, id));
        StpUtil.kickout(id);
    }

    @DataScope(table = "sys_user", orgColumn = "org_id", userColumn = "id")
    public ExportFile exportUsers(String username, String realName, String orgId, Boolean disabled) throws IOException {
        LambdaQueryWrapper<SysUserEntity> qw = buildUserQuery(username, realName, orgId, disabled);
        List<SysUserEntity> users = SlimExcelUtil.fetchExportRows(sysUserMapper, qw, MAX_EXPORT_ROWS);

        Map<String, List<String>> roleNamesMap = new HashMap<>();
        if (!users.isEmpty()) {
            List<String> userIds = users.stream().map(SysUserEntity::getId).toList();
            List<SysUserRoleEntity> links = userRoleMapper.selectList(
                    new LambdaQueryWrapper<SysUserRoleEntity>().in(SysUserRoleEntity::getUserId, userIds)
            );
            Map<String, String> roleNameById = new HashMap<>();
            roleMapper.selectList(null).forEach(r -> roleNameById.put(r.getId(), r.getRoleName()));
            for (SysUserRoleEntity link : links) {
                String rName = roleNameById.get(link.getRoleId());
                if (rName != null) {
                    roleNamesMap.computeIfAbsent(link.getUserId(), k -> new ArrayList<>()).add(rName);
                }
            }
        }

        List<String> headers = List.of(
                "登录账号", "姓名", "工号", "所属机构编号", "所属机构名称",
                "已分配角色", "手机号", "邮箱", "性别", "状态", "备注", "创建时间"
        );
        List<List<Object>> rows = new ArrayList<>(users.size());
        for (SysUserEntity u : users) {
            rows.add(Arrays.asList(
                    u.getUsername(),
                    u.getRealName(),
                    u.getEmployeeNo() == null ? "" : u.getEmployeeNo(),
                    u.getOrgCode() == null ? "" : u.getOrgCode(),
                    u.getOrgName() == null ? "" : u.getOrgName(),
                    String.join("、", roleNamesMap.getOrDefault(u.getId(), List.of())),
                    u.getPhone() == null ? "" : u.getPhone(),
                    u.getEmail() == null ? "" : u.getEmail(),
                    formatGender(u.getGender()),
                    Boolean.TRUE.equals(u.getDisabled()) ? "禁用" : "正常",
                    u.getRemark() == null ? "" : u.getRemark(),
                    u.getCreateTime() == null ? "" : u.getCreateTime().format(DT_FMT)
            ));
        }

        byte[] bytes = SlimExcelUtil.writeXlsx("用户列表", headers, rows);
        return new ExportFile("用户列表_" + LocalDateTime.now().format(FILE_TS_FMT) + ".xlsx", bytes);
    }

    public ExportFile buildImportTemplate() throws IOException {
        SysOrgEntity sampleOrg = orgMapper.selectOne(
                new LambdaQueryWrapper<SysOrgEntity>().orderByAsc(SysOrgEntity::getSortNo).last("LIMIT 1")
        );
        String sampleOrgCode = sampleOrg != null ? sampleOrg.getOrgCode() : "HQ001";
        String defaultPwd = cacheService.getConfigValue("sys.user.initPassword", "1");

        List<String> headers = List.of(
                "*登录账号", "*姓名", "工号", "所属机构编号", "角色编码(逗号分隔)",
                "手机号", "邮箱", "性别(男/女)", "状态(正常/禁用)", "备注"
        );
        List<List<Object>> samples = List.of(
                Arrays.asList("zhangsan", "张三", "E1001", sampleOrgCode, "", "13800138000", "zhangsan@company.com", "男", "正常", "示例数据，导入前可修改或删除")
        );
        List<String> guides = List.of(
                "带 * 号的「登录账号」「姓名」为必填项，登录账号需全局唯一。",
                "新增用户的初始登录密码由系统默认密码参数决定（当前为：" + defaultPwd + "）。",
                "「所属机构编号」可填写系统内已存在的机构编号或机构名称，留空则不绑定机构。",
                "「角色编码」支持填多个，使用英文或中文逗号分隔（也兼容填写角色名称），留空表示暂不分配角色。",
                "「性别」可填写：男 / 女；「状态」可填写：正常 / 禁用（默认正常）。",
                "导入时如勾选「已存在数据时覆盖更新」，将同步更新已有账号资料（不覆盖密码，内置 admin 账号受保护不可导入修改）。"
        );
        byte[] bytes = SlimExcelUtil.writeTemplateXlsx("用户导入模板", headers, samples, guides);
        return new ExportFile("用户导入模板.xlsx", bytes);
    }

    public ExcelImportResult importUsers(MultipartFile file, boolean updateExisting) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(400, "请选择需要导入的 Excel 文件");
        }
        if (updateExisting) {
            StpUtil.checkPermission("sys:user:edit");
        }

        SlimExcelUtil.ExcelReadData readData = SlimExcelUtil.readXlsx(file.getInputStream());
        List<SlimExcelUtil.ExcelRow> rows = readData.rows();
        if (rows.isEmpty()) {
            return new ExcelImportResult(0, 0, 0, 0, 0, List.of());
        }

        Map<String, SysOrgEntity> orgByCode = new HashMap<>();
        Map<String, SysOrgEntity> orgByName = new HashMap<>();
        for (SysOrgEntity org : orgMapper.selectList(null)) {
            if (org.getOrgCode() != null) orgByCode.put(org.getOrgCode().trim(), org);
            if (org.getOrgName() != null) orgByName.putIfAbsent(org.getOrgName().trim(), org);
        }

        Map<String, SysRoleEntity> roleByCode = new HashMap<>();
        Map<String, SysRoleEntity> roleByName = new HashMap<>();
        for (SysRoleEntity role : roleMapper.selectList(null)) {
            if (role.getRoleCode() != null) roleByCode.put(role.getRoleCode().trim(), role);
            if (role.getRoleName() != null) roleByName.putIfAbsent(role.getRoleName().trim(), role);
        }

        Map<String, SysUserEntity> userByUsername = new HashMap<>();
        for (SysUserEntity u : sysUserMapper.selectList(null)) {
            if (u.getUsername() != null) userByUsername.put(u.getUsername().trim(), u);
        }

        DataScopePolicy policy = dataScopeResolver.resolveCurrentUserPolicy();
        boolean isSuperAdmin = StpUtil.hasRole(StpInterfaceImpl.SUPER_ADMIN_ROLE);
        String defaultPwd = cacheService.getConfigValue("sys.user.initPassword", "1");
        String defaultEncodedPwd = PasswordUtil.encode(defaultPwd);

        int created = 0;
        int updated = 0;
        int skipped = 0;
        int failed = 0;
        List<ExcelImportResult.RowError> errors = new ArrayList<>();

        for (SlimExcelUtil.ExcelRow row : rows) {
            int rowNum = row.rowNum();
            String username = row.get("登录账号", "账号", "username");
            String realName = row.get("姓名", "用户姓名", "realName");
            if (username.isEmpty() || realName.isEmpty()) {
                failed++;
                errors.add(new ExcelImportResult.RowError(rowNum, username.isEmpty() ? "-" : username, "FAILED", "登录账号和姓名均不能为空"));
                continue;
            }
            if ("admin".equalsIgnoreCase(username)) {
                failed++;
                errors.add(new ExcelImportResult.RowError(rowNum, username, "FAILED", "内置超级管理员账号受保护，不允许导入修改"));
                continue;
            }

            try {
                String orgKey = row.get("所属机构编号", "机构编号", "所属机构", "所属机构名称");
                SysOrgEntity resolvedOrg = null;
                if (!orgKey.isEmpty()) {
                    resolvedOrg = orgByCode.getOrDefault(orgKey, orgByName.get(orgKey));
                    if (resolvedOrg == null) {
                        failed++;
                        errors.add(new ExcelImportResult.RowError(rowNum, username, "FAILED", "未找到对应机构：" + orgKey));
                        continue;
                    }
                    if (!policy.allAccess() && (policy.allowedOrgIds() == null || !policy.allowedOrgIds().contains(resolvedOrg.getId()))) {
                        failed++;
                        errors.add(new ExcelImportResult.RowError(rowNum, username, "FAILED", "无权向数据权限范围之外的机构导入用户：" + orgKey));
                        continue;
                    }
                } else if (!policy.allAccess()) {
                    failed++;
                    errors.add(new ExcelImportResult.RowError(rowNum, username, "FAILED", "当前账号受机构数据权限约束，请填写所属机构编号"));
                    continue;
                }

                String roleStr = row.get("角色编码", "已分配角色", "角色", "角色名称");
                List<String> resolvedRoleIds = null;
                if (!roleStr.isEmpty()) {
                    resolvedRoleIds = new ArrayList<>();
                    String unknownRole = null;
                    boolean forbiddenSuperAdmin = false;
                    for (String token : roleStr.split("[,，;；、]")) {
                        String tk = token.trim();
                        if (tk.isEmpty()) continue;
                        SysRoleEntity r = roleByCode.getOrDefault(tk, roleByName.get(tk));
                        if (r == null) {
                            unknownRole = tk;
                            break;
                        }
                        if (!isSuperAdmin && StpInterfaceImpl.SUPER_ADMIN_ROLE.equals(r.getRoleCode())) {
                            forbiddenSuperAdmin = true;
                            break;
                        }
                        resolvedRoleIds.add(r.getId());
                    }
                    if (unknownRole != null) {
                        failed++;
                        errors.add(new ExcelImportResult.RowError(rowNum, username, "FAILED", "未找到对应角色：" + unknownRole));
                        continue;
                    }
                    if (forbiddenSuperAdmin) {
                        failed++;
                        errors.add(new ExcelImportResult.RowError(rowNum, username, "FAILED", "非超级管理员无权分配超级管理员角色"));
                        continue;
                    }
                }

                String employeeNo = row.get("工号", "员工编号");
                String phone = row.get("手机号", "联系电话", "电话");
                String email = row.get("邮箱", "电子邮箱");
                String genderText = row.get("性别");
                String statusText = row.get("状态", "账号状态");
                String remark = row.get("备注");

                SysUserEntity existing = userByUsername.get(username);
                if (existing != null) {
                    if (!updateExisting) {
                        skipped++;
                        errors.add(new ExcelImportResult.RowError(rowNum, username, "SKIPPED", "账号已存在，已跳过（如需覆盖请勾选覆盖更新）"));
                        continue;
                    }
                    if (!policy.canAccessUser(existing.getId(), existing.getOrgId())) {
                        failed++;
                        errors.add(new ExcelImportResult.RowError(rowNum, username, "FAILED", "无权修改数据权限范围之外的已有用户"));
                        continue;
                    }
                    Boolean nextDisabled = statusText.isEmpty() ? null : parseDisabled(statusText);
                    if (StpUtil.getLoginIdAsString().equals(existing.getId()) && Boolean.TRUE.equals(nextDisabled)) {
                        failed++;
                        errors.add(new ExcelImportResult.RowError(rowNum, username, "FAILED", "不可通过导入禁用当前登录账号"));
                        continue;
                    }
                    final SysOrgEntity targetOrg = resolvedOrg;
                    final List<String> targetRoleIds = resolvedRoleIds;
                    final String existingId = existing.getId();
                    SysUserEntity saved = transactionTemplate.execute(status -> {
                        SysUserEntity toUpdate = sysUserMapper.selectById(existingId);
                        if (toUpdate == null) {
                            throw new BusinessException(404, "用户不存在或已删除：" + username);
                        }
                        toUpdate.setRealName(realName);
                        if (!employeeNo.isEmpty()) toUpdate.setEmployeeNo(employeeNo);
                        if (!phone.isEmpty()) toUpdate.setPhone(phone);
                        if (!email.isEmpty()) toUpdate.setEmail(email);
                        if (!genderText.isEmpty()) toUpdate.setGender(parseGender(genderText));
                        if (nextDisabled != null) toUpdate.setDisabled(nextDisabled);
                        if (!remark.isEmpty()) toUpdate.setRemark(remark);
                        if (targetOrg != null) {
                            toUpdate.setOrgId(targetOrg.getId());
                            toUpdate.setOrgCode(targetOrg.getOrgCode());
                            toUpdate.setOrgName(targetOrg.getOrgName());
                        }
                        sysUserMapper.updateById(toUpdate);
                        if (targetRoleIds != null) {
                            replaceUserRoles(toUpdate, targetRoleIds);
                        }
                        return toUpdate;
                    });
                    if (saved != null) {
                        userByUsername.put(username, saved);
                        if (Boolean.TRUE.equals(saved.getDisabled())) {
                            StpUtil.kickout(saved.getId());
                        }
                    }
                    updated++;
                } else {
                    final SysOrgEntity targetOrg = resolvedOrg;
                    final List<String> targetRoleIds = resolvedRoleIds;
                    SysUserEntity createdEntity = transactionTemplate.execute(status -> {
                        SysUserEntity entity = new SysUserEntity();
                        entity.setUsername(username);
                        entity.setRealName(realName);
                        entity.setPasswordHash(defaultEncodedPwd);
                        entity.setEmployeeNo(employeeNo);
                        entity.setPhone(phone);
                        entity.setEmail(email);
                        entity.setGender(parseGender(genderText));
                        entity.setDisabled(parseDisabled(statusText));
                        entity.setRemark(remark);
                        if (targetOrg != null) {
                            entity.setOrgId(targetOrg.getId());
                            entity.setOrgCode(targetOrg.getOrgCode());
                            entity.setOrgName(targetOrg.getOrgName());
                        }
                        sysUserMapper.insert(entity);
                        if (targetRoleIds != null && !targetRoleIds.isEmpty()) {
                            replaceUserRoles(entity.getId(), targetRoleIds);
                        }
                        return entity;
                    });
                    if (createdEntity != null) {
                        userByUsername.put(username, createdEntity);
                    }
                    created++;
                }
            } catch (Exception ex) {
                failed++;
                errors.add(new ExcelImportResult.RowError(rowNum, username, "FAILED",
                        ex.getMessage() == null ? "写入失败" : ex.getMessage()));
            }
        }

        return new ExcelImportResult(rows.size(), created, updated, skipped, failed, errors);
    }

    private LambdaQueryWrapper<SysUserEntity> buildUserQuery(String username, String realName, String orgId, Boolean disabled) {
        return new LambdaQueryWrapper<SysUserEntity>()
                .like(username != null && !username.isBlank(), SysUserEntity::getUsername, username == null ? null : username.trim())
                .like(realName != null && !realName.isBlank(), SysUserEntity::getRealName, realName == null ? null : realName.trim())
                .eq(orgId != null && !orgId.isBlank(), SysUserEntity::getOrgId, orgId)
                .eq(disabled != null, SysUserEntity::getDisabled, disabled)
                .orderByAsc(SysUserEntity::getId);
    }

    private static String formatGender(String gender) {
        if ("2".equals(gender)) return "女";
        if ("1".equals(gender)) return "男";
        return "未知";
    }

    private static String parseGender(String text) {
        if (text == null || text.isBlank()) return "1";
        String t = text.trim();
        if ("女".equals(t) || "2".equals(t) || "F".equalsIgnoreCase(t)) return "2";
        return "1";
    }

    private static boolean parseDisabled(String text) {
        if (text == null || text.isBlank()) return false;
        String t = text.trim();
        return "禁用".equals(t) || "停用".equals(t) || "已禁用".equals(t) || "true".equalsIgnoreCase(t) || "1".equals(t);
    }

    private void assertTargetUserInScope(SysUserEntity target) {
        DataScopePolicy policy = dataScopeResolver.resolveCurrentUserPolicy();
        if (!policy.canAccessUser(target.getId(), target.getOrgId())) {
            throw new BusinessException(403, "无权操作当前数据权限范围之外的用户");
        }
        if ("admin".equals(target.getUsername()) && !StpUtil.hasRole(StpInterfaceImpl.SUPER_ADMIN_ROLE)) {
            throw new BusinessException(403, "非超级管理员不可修改内置超级管理员账号");
        }
    }

    private void fillOrg(SysUserEntity entity, String orgId) {
        if (orgId == null || orgId.isBlank()) {
            entity.setOrgId(null);
            entity.setOrgCode(null);
            entity.setOrgName(null);
            return;
        }
        SysOrgEntity org = orgMapper.selectById(orgId);
        if (org == null) {
            throw new BusinessException(400, "所属机构不存在：" + orgId);
        }
        entity.setOrgId(org.getId());
        entity.setOrgCode(org.getOrgCode());
        entity.setOrgName(org.getOrgName());
    }

    private void replaceUserRoles(SysUserEntity user, List<String> roleIds) {
        List<String> targetRoles = roleIds == null ? new ArrayList<>() : new ArrayList<>(roleIds);
        if ("admin".equals(user.getUsername())) {
            SysRoleEntity adminRole = roleMapper.selectOne(
                    new LambdaQueryWrapper<SysRoleEntity>()
                            .eq(SysRoleEntity::getRoleCode, StpInterfaceImpl.SUPER_ADMIN_ROLE)
                            .last("LIMIT 1")
            );
            if (adminRole != null && !targetRoles.contains(adminRole.getId())) {
                targetRoles.add(adminRole.getId());
            }
        }
        replaceUserRoles(user.getId(), targetRoles);
    }

    private void replaceUserRoles(String userId, List<String> roleIds) {
        userRoleMapper.delete(new LambdaQueryWrapper<SysUserRoleEntity>().eq(SysUserRoleEntity::getUserId, userId));
        if (roleIds == null) return;
        for (String roleId : new LinkedHashSet<>(roleIds)) {
            if (roleId != null && !roleId.isBlank()) {
                userRoleMapper.insert(new SysUserRoleEntity(userId, roleId));
            }
        }
    }

    private void replaceUserPosts(String userId, List<String> postIds) {
        userPostMapper.delete(new LambdaQueryWrapper<SysUserPostEntity>().eq(SysUserPostEntity::getUserId, userId));
        if (postIds == null) return;
        for (String postId : new LinkedHashSet<>(postIds)) {
            if (postId != null && !postId.isBlank()) {
                userPostMapper.insert(new SysUserPostEntity(userId, postId));
            }
        }
    }
}
