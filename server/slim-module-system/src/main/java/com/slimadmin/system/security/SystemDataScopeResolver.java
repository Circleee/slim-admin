package com.slimadmin.system.security;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.framework.datascope.DataScopePolicy;
import com.slimadmin.framework.datascope.DataScopeResolver;
import com.slimadmin.system.domain.SysOrgEntity;
import com.slimadmin.system.domain.SysRoleEntity;
import com.slimadmin.system.domain.SysRoleOrgEntity;
import com.slimadmin.system.domain.SysUserRoleEntity;
import com.slimadmin.system.mapper.SysOrgMapper;
import com.slimadmin.system.mapper.SysRoleMapper;
import com.slimadmin.system.mapper.SysRoleOrgMapper;
import com.slimadmin.system.mapper.SysUserRoleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 角色数据权限解析器（支持 5 档范围，多角色取最大并集，ROLE_ADMIN 直接放行全部数据）
 * 1=全部数据 | 2=自定义机构 | 3=本机构 | 4=本机构及以下 | 5=仅本人
 */
@Component
@RequiredArgsConstructor
public class SystemDataScopeResolver implements DataScopeResolver {

    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMapper roleMapper;
    private final SysRoleOrgMapper roleOrgMapper;
    private final SysOrgMapper orgMapper;

    @Override
    public DataScopePolicy resolveCurrentUserPolicy() {
        if (!StpUtil.isLogin()) {
            return DataScopePolicy.none();
        }
        String userId = StpUtil.getLoginIdAsString();
        SysUserEntity user = userMapper.selectById(userId);
        String username = user == null || user.getUsername() == null ? "" : user.getUsername();

        List<SysUserRoleEntity> links = userRoleMapper.selectList(
                new LambdaQueryWrapper<SysUserRoleEntity>().eq(SysUserRoleEntity::getUserId, userId)
        );
        if (links.isEmpty()) {
            return new DataScopePolicy(false, Set.of(), true, userId, username);
        }
        List<String> roleIds = links.stream().map(SysUserRoleEntity::getRoleId).toList();
        List<SysRoleEntity> roles = roleMapper.selectList(
                new LambdaQueryWrapper<SysRoleEntity>()
                        .in(SysRoleEntity::getId, roleIds)
                        .eq(SysRoleEntity::getDisabled, false)
        );
        if (roles.isEmpty()) {
            return new DataScopePolicy(false, Set.of(), true, userId, username);
        }

        for (SysRoleEntity role : roles) {
            if (StpInterfaceImpl.SUPER_ADMIN_ROLE.equals(role.getRoleCode())
                    || "1".equals(role.getDataScope())) {
                return DataScopePolicy.all();
            }
        }

        String userOrgId = user == null ? null : user.getOrgId();

        Set<String> allowedOrgs = new HashSet<>();
        boolean selfAllowed = false;

        for (SysRoleEntity role : roles) {
            String scope = role.getDataScope() == null ? "" : role.getDataScope().trim();
            switch (scope) {
                case "2" -> {
                    List<SysRoleOrgEntity> customOrgs = roleOrgMapper.selectList(
                            new LambdaQueryWrapper<SysRoleOrgEntity>().eq(SysRoleOrgEntity::getRoleId, role.getId())
                    );
                    customOrgs.forEach(ro -> allowedOrgs.add(ro.getOrgId()));
                }
                case "3" -> {
                    if (userOrgId != null && !userOrgId.isBlank()) {
                        allowedOrgs.add(userOrgId);
                    }
                }
                case "4" -> {
                    if (userOrgId != null && !userOrgId.isBlank()) {
                        allowedOrgs.add(userOrgId);
                        List<SysOrgEntity> allOrgs = orgMapper.selectList(null);
                        for (SysOrgEntity org : allOrgs) {
                            if (userOrgId.equals(org.getParentId()) || containsAncestor(org.getAncestors(), userOrgId)) {
                                allowedOrgs.add(org.getId());
                            }
                        }
                    }
                }
                case "5" -> selfAllowed = true;
                default -> {
                    // Fail-closed：未知或空数据范围值降级为仅本人，严禁越权放行全表
                    selfAllowed = true;
                }
            }
        }
        return new DataScopePolicy(false, allowedOrgs, selfAllowed, userId, username);
    }

    private boolean containsAncestor(String ancestors, String orgId) {
        if (ancestors == null || ancestors.isBlank()) return false;
        String wrapped = "," + ancestors + ",";
        return wrapped.contains("," + orgId + ",");
    }
}
