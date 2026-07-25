package com.slimadmin.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.system.domain.CmptLstabRuleEntity;
import com.slimadmin.system.domain.SysOrgEntity;
import com.slimadmin.system.domain.SysRoleEntity;
import com.slimadmin.system.domain.SysRoleMenuEntity;
import com.slimadmin.system.domain.SysRoleOrgEntity;
import com.slimadmin.system.domain.SysUserRoleEntity;
import com.slimadmin.system.mapper.CmptLstabRuleMapper;
import com.slimadmin.system.mapper.SysOrgMapper;
import com.slimadmin.system.mapper.SysRoleMapper;
import com.slimadmin.system.mapper.SysRoleMenuMapper;
import com.slimadmin.system.mapper.SysRoleOrgMapper;
import com.slimadmin.system.mapper.SysUserRoleMapper;
import com.slimadmin.system.security.StpInterfaceImpl;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 角色管理、菜单授权、数据权限与成员批量授权业务服务
 */
@Service
@RequiredArgsConstructor
public class SysRoleService {

    private static final Set<String> VALID_DATA_SCOPES = Set.of("1", "2", "3", "4", "5");
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final SysRoleMapper roleMapper;
    private final SysRoleMenuMapper roleMenuMapper;
    private final SysRoleOrgMapper roleOrgMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final CmptLstabRuleMapper lstabRuleMapper;
    private final SysUserMapper userMapper;
    private final SysOrgMapper orgMapper;

    public record RoleRecord(
            String id,
            String roleCode,
            String roleName,
            String dataScope,
            int sortNo,
            boolean disabled,
            String remark,
            long userCount,
            String createTime
    ) {
        public static RoleRecord from(SysRoleEntity e, long userCount) {
            return new RoleRecord(
                    e.getId(),
                    e.getRoleCode(),
                    e.getRoleName(),
                    e.getDataScope() == null || e.getDataScope().isBlank() ? "1" : e.getDataScope(),
                    e.getSortNo() == null ? 0 : e.getSortNo(),
                    Boolean.TRUE.equals(e.getDisabled()),
                    e.getRemark() == null ? "" : e.getRemark(),
                    userCount,
                    e.getCreateTime() == null ? "" : e.getCreateTime().format(DT_FMT)
            );
        }

        public static RoleRecord from(SysRoleEntity e) {
            return from(e, 0L);
        }
    }

    public record RoleMemberRecord(
            String id,
            String username,
            String realName,
            String orgId,
            String orgName,
            String phone,
            boolean disabled,
            String createTime
    ) {
        public static RoleMemberRecord from(SysUserEntity u) {
            return new RoleMemberRecord(
                    u.getId(),
                    u.getUsername(),
                    u.getRealName(),
                    u.getOrgId() == null ? "" : u.getOrgId(),
                    u.getOrgName() == null ? "" : u.getOrgName(),
                    u.getPhone() == null ? "" : u.getPhone(),
                    Boolean.TRUE.equals(u.getDisabled()),
                    u.getCreateTime() == null ? "" : u.getCreateTime().format(DT_FMT)
            );
        }
    }

    public record RoleSaveRequest(
            String id,
            @NotBlank(message = "角色编码不能为空") String roleCode,
            @NotBlank(message = "角色名称不能为空") String roleName,
            String dataScope,
            Integer sortNo,
            Boolean disabled,
            String remark
    ) {}

    public record AssignMenusRequest(List<String> menuIds) {}

    public record DataScopeConfig(String dataScope, List<String> orgIds) {}

    public record RoleUserIdsRequest(List<String> userIds) {}

    public record GrantByOrgRequest(
            @NotBlank(message = "请选择机构") String orgId,
            Boolean includeChildren
    ) {}

    public record GrantByOrgResult(String orgName, int added) {}

    public List<RoleRecord> listAllRoles() {
        List<SysRoleEntity> list = roleMapper.selectList(
                new LambdaQueryWrapper<SysRoleEntity>()
                        .eq(SysRoleEntity::getDisabled, false)
                        .orderByAsc(SysRoleEntity::getSortNo)
        );
        Map<String, Long> countMap = buildRoleUserCountMap(list);
        return list.stream().map(r -> RoleRecord.from(r, countMap.getOrDefault(r.getId(), 0L))).toList();
    }

    public PageResult<RoleRecord> pageRoles(String roleCode, String roleName, long pageNum, long pageSize) {
        LambdaQueryWrapper<SysRoleEntity> qw = new LambdaQueryWrapper<SysRoleEntity>()
                .like(roleCode != null && !roleCode.isBlank(), SysRoleEntity::getRoleCode, roleCode == null ? null : roleCode.trim())
                .like(roleName != null && !roleName.isBlank(), SysRoleEntity::getRoleName, roleName == null ? null : roleName.trim())
                .orderByAsc(SysRoleEntity::getSortNo);
        Page<SysRoleEntity> page = roleMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        Map<String, Long> countMap = buildRoleUserCountMap(page.getRecords());
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(),
                page.getRecords().stream().map(r -> RoleRecord.from(r, countMap.getOrDefault(r.getId(), 0L))).toList());
    }

    @Transactional(rollbackFor = Exception.class)
    public RoleRecord saveRole(RoleSaveRequest req) {
        Long exists = roleMapper.selectCount(
                new LambdaQueryWrapper<SysRoleEntity>().eq(SysRoleEntity::getRoleCode, req.roleCode().trim())
        );
        if (exists != null && exists > 0) {
            throw new BusinessException(400, "角色编码已存在：" + req.roleCode());
        }
        SysRoleEntity entity = new SysRoleEntity();
        entity.setRoleCode(req.roleCode().trim());
        entity.setRoleName(req.roleName().trim());
        entity.setDataScope(normalizeDataScope(req.dataScope()));
        entity.setSortNo(req.sortNo() == null ? 10 : req.sortNo());
        entity.setDisabled(Boolean.TRUE.equals(req.disabled()));
        entity.setRemark(req.remark());
        roleMapper.insert(entity);
        return RoleRecord.from(roleMapper.selectById(entity.getId()));
    }

    @Transactional(rollbackFor = Exception.class)
    public RoleRecord updateRole(RoleSaveRequest req) {
        if (req.id() == null || req.id().isBlank()) {
            throw new BusinessException(400, "角色 ID 不能为空");
        }
        SysRoleEntity existing = requireRole(req.id());
        if (StpInterfaceImpl.SUPER_ADMIN_ROLE.equals(existing.getRoleCode()) && Boolean.TRUE.equals(req.disabled())) {
            throw new BusinessException(400, "内置超级管理员角色不可禁用");
        }
        existing.setRoleName(req.roleName().trim());
        if (req.dataScope() != null && !req.dataScope().isBlank()) existing.setDataScope(normalizeDataScope(req.dataScope()));
        if (req.sortNo() != null) existing.setSortNo(req.sortNo());
        if (req.disabled() != null) existing.setDisabled(req.disabled());
        if (req.remark() != null) existing.setRemark(req.remark());
        roleMapper.updateById(existing);
        return RoleRecord.from(roleMapper.selectById(existing.getId()));
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteRole(String id) {
        SysRoleEntity existing = roleMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "角色不存在或已删除");
        }
        if (StpInterfaceImpl.SUPER_ADMIN_ROLE.equals(existing.getRoleCode())) {
            throw new BusinessException(400, "内置超级管理员角色不可删除");
        }
        roleMapper.deleteById(id);
        roleMenuMapper.delete(new LambdaQueryWrapper<SysRoleMenuEntity>().eq(SysRoleMenuEntity::getRoleId, id));
        roleOrgMapper.delete(new LambdaQueryWrapper<SysRoleOrgEntity>().eq(SysRoleOrgEntity::getRoleId, id));
        userRoleMapper.delete(new LambdaQueryWrapper<SysUserRoleEntity>().eq(SysUserRoleEntity::getRoleId, id));
        lstabRuleMapper.delete(new LambdaQueryWrapper<CmptLstabRuleEntity>().eq(CmptLstabRuleEntity::getRoleId, id));
    }

    public List<String> getRoleMenus(String id) {
        List<SysRoleMenuEntity> list = roleMenuMapper.selectList(
                new LambdaQueryWrapper<SysRoleMenuEntity>().eq(SysRoleMenuEntity::getRoleId, id)
        );
        return list.stream().map(SysRoleMenuEntity::getMenuId).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public void assignRoleMenus(String id, AssignMenusRequest req) {
        requireRole(id);
        roleMenuMapper.delete(new LambdaQueryWrapper<SysRoleMenuEntity>().eq(SysRoleMenuEntity::getRoleId, id));
        if (req != null && req.menuIds() != null) {
            for (String menuId : new LinkedHashSet<>(req.menuIds())) {
                if (menuId != null && !menuId.isBlank()) {
                    roleMenuMapper.insert(new SysRoleMenuEntity(id, menuId));
                }
            }
        }
    }

    public DataScopeConfig getRoleDataScope(String id) {
        SysRoleEntity existing = requireRole(id);
        List<String> orgIds = roleOrgMapper.selectList(
                new LambdaQueryWrapper<SysRoleOrgEntity>().eq(SysRoleOrgEntity::getRoleId, id)
        ).stream().map(SysRoleOrgEntity::getOrgId).toList();
        String scope = existing.getDataScope() == null || existing.getDataScope().isBlank() ? "1" : existing.getDataScope();
        return new DataScopeConfig(scope, orgIds);
    }

    @Transactional(rollbackFor = Exception.class)
    public void assignRoleDataScope(String id, DataScopeConfig req) {
        SysRoleEntity existing = requireRole(id);
        String scope = normalizeDataScope(req == null ? null : req.dataScope());
        existing.setDataScope(scope);
        roleMapper.updateById(existing);

        roleOrgMapper.delete(new LambdaQueryWrapper<SysRoleOrgEntity>().eq(SysRoleOrgEntity::getRoleId, id));
        if ("2".equals(scope) && req != null && req.orgIds() != null) {
            for (String orgId : new LinkedHashSet<>(req.orgIds())) {
                if (orgId != null && !orgId.isBlank()) {
                    roleOrgMapper.insert(new SysRoleOrgEntity(id, orgId));
                }
            }
        }
    }

    public PageResult<RoleMemberRecord> pageAssignedUsers(
            String id, String username, String realName, String orgId, long pageNum, long pageSize
    ) {
        requireRole(id);
        List<String> assignedIds = loadAssignedUserIds(id);
        if (assignedIds.isEmpty()) {
            return PageResult.of(0, pageNum, pageSize, List.of());
        }
        LambdaQueryWrapper<SysUserEntity> qw = buildMemberQuery(username, realName, orgId)
                .in(SysUserEntity::getId, assignedIds);
        Page<SysUserEntity> page = userMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(),
                page.getRecords().stream().map(RoleMemberRecord::from).toList());
    }

    public PageResult<RoleMemberRecord> pageUnassignedUsers(
            String id, String username, String realName, String orgId, long pageNum, long pageSize
    ) {
        requireRole(id);
        List<String> assignedIds = loadAssignedUserIds(id);
        LambdaQueryWrapper<SysUserEntity> qw = buildMemberQuery(username, realName, orgId)
                .notIn(!assignedIds.isEmpty(), SysUserEntity::getId, assignedIds);
        Page<SysUserEntity> page = userMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(),
                page.getRecords().stream().map(RoleMemberRecord::from).toList());
    }

    @Transactional(rollbackFor = Exception.class)
    public int grantUsers(String id, RoleUserIdsRequest req) {
        requireRole(id);
        if (req == null || req.userIds() == null || req.userIds().isEmpty()) {
            throw new BusinessException(400, "请至少选择一名用户");
        }
        Set<String> existing = new HashSet<>(loadAssignedUserIds(id));
        int added = 0;
        for (String uid : new LinkedHashSet<>(req.userIds())) {
            if (uid == null || uid.isBlank() || existing.contains(uid)) continue;
            userRoleMapper.insert(new SysUserRoleEntity(uid, id));
            existing.add(uid);
            added++;
        }
        return added;
    }

    @Transactional(rollbackFor = Exception.class)
    public GrantByOrgResult grantUsersByOrg(String id, GrantByOrgRequest req) {
        requireRole(id);
        String orgId = req.orgId().trim();
        SysOrgEntity rootOrg = orgMapper.selectById(orgId);
        if (rootOrg == null) {
            throw new BusinessException(404, "目标机构不存在");
        }
        Set<String> targetOrgIds = new LinkedHashSet<>();
        targetOrgIds.add(orgId);
        if (Boolean.TRUE.equals(req.includeChildren())) {
            List<SysOrgEntity> allOrgs = orgMapper.selectList(null);
            for (SysOrgEntity o : allOrgs) {
                if (orgId.equals(o.getParentId()) || containsAncestor(o.getAncestors(), orgId)) {
                    targetOrgIds.add(o.getId());
                }
            }
        }
        List<SysUserEntity> orgUsers = userMapper.selectList(
                new LambdaQueryWrapper<SysUserEntity>().in(SysUserEntity::getOrgId, targetOrgIds)
        );
        Set<String> existing = new HashSet<>(loadAssignedUserIds(id));
        int added = 0;
        for (SysUserEntity u : orgUsers) {
            if (existing.contains(u.getId())) continue;
            userRoleMapper.insert(new SysUserRoleEntity(u.getId(), id));
            existing.add(u.getId());
            added++;
        }
        return new GrantByOrgResult(rootOrg.getOrgName(), added);
    }

    @Transactional(rollbackFor = Exception.class)
    public int revokeUsers(String id, RoleUserIdsRequest req) {
        SysRoleEntity role = requireRole(id);
        if (req == null || req.userIds() == null || req.userIds().isEmpty()) {
            throw new BusinessException(400, "请至少选择一名用户");
        }
        boolean isSuperAdminRole = StpInterfaceImpl.SUPER_ADMIN_ROLE.equals(role.getRoleCode());
        List<String> targetIds = new ArrayList<>();
        for (String uid : new LinkedHashSet<>(req.userIds())) {
            if (uid == null || uid.isBlank()) continue;
            if (isSuperAdminRole) {
                SysUserEntity u = userMapper.selectById(uid);
                if (u != null && "admin".equals(u.getUsername())) {
                    continue;
                }
            }
            targetIds.add(uid);
        }
        if (targetIds.isEmpty()) {
            throw new BusinessException(400, "内置超级管理员不可从超级管理员角色移除");
        }
        return userRoleMapper.delete(
                new LambdaQueryWrapper<SysUserRoleEntity>()
                        .eq(SysUserRoleEntity::getRoleId, id)
                        .in(SysUserRoleEntity::getUserId, targetIds)
        );
    }

    private String normalizeDataScope(String raw) {
        if (raw == null || raw.isBlank()) {
            return "1";
        }
        String scope = raw.trim();
        if (!VALID_DATA_SCOPES.contains(scope)) {
            throw new BusinessException(400, "无效的数据权限范围：" + scope);
        }
        return scope;
    }

    private SysRoleEntity requireRole(String id) {
        SysRoleEntity role = roleMapper.selectById(id);
        if (role == null) {
            throw new BusinessException(404, "角色不存在");
        }
        return role;
    }

    private List<String> loadAssignedUserIds(String roleId) {
        return userRoleMapper.selectList(
                new LambdaQueryWrapper<SysUserRoleEntity>().eq(SysUserRoleEntity::getRoleId, roleId)
        ).stream().map(SysUserRoleEntity::getUserId).distinct().toList();
    }

    private LambdaQueryWrapper<SysUserEntity> buildMemberQuery(String username, String realName, String orgId) {
        return new LambdaQueryWrapper<SysUserEntity>()
                .like(username != null && !username.isBlank(), SysUserEntity::getUsername, username == null ? null : username.trim())
                .like(realName != null && !realName.isBlank(), SysUserEntity::getRealName, realName == null ? null : realName.trim())
                .eq(orgId != null && !orgId.isBlank(), SysUserEntity::getOrgId, orgId == null ? null : orgId.trim())
                .orderByAsc(SysUserEntity::getId);
    }

    private Map<String, Long> buildRoleUserCountMap(List<SysRoleEntity> roles) {
        if (roles.isEmpty()) return Map.of();
        List<String> roleIds = roles.stream().map(SysRoleEntity::getId).toList();
        List<SysUserRoleEntity> links = userRoleMapper.selectList(
                new LambdaQueryWrapper<SysUserRoleEntity>().in(SysUserRoleEntity::getRoleId, roleIds)
        );
        if (links.isEmpty()) return Map.of();
        Set<String> activeUserIds = userMapper.selectList(
                new LambdaQueryWrapper<SysUserEntity>().select(SysUserEntity::getId)
        ).stream().map(SysUserEntity::getId).collect(Collectors.toSet());
        Map<String, Long> map = new HashMap<>();
        for (SysUserRoleEntity link : links) {
            if (activeUserIds.contains(link.getUserId())) {
                map.merge(link.getRoleId(), 1L, Long::sum);
            }
        }
        return map;
    }

    private boolean containsAncestor(String ancestors, String orgId) {
        if (ancestors == null || ancestors.isBlank()) return false;
        return ("," + ancestors + ",").contains("," + orgId + ",");
    }
}
