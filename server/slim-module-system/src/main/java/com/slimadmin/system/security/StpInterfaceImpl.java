package com.slimadmin.system.security;

import cn.dev33.satoken.stp.StpInterface;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.slimadmin.system.domain.*;
import com.slimadmin.system.mapper.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Sa-Token 真实 RBAC 权限与角色数据源（统一基于 sys_menu + sys_role_menu，支持多菜单模块）
 */
@Component
@RequiredArgsConstructor
public class StpInterfaceImpl implements StpInterface {

    public static final String SUPER_ADMIN_ROLE = "ROLE_ADMIN";

    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMapper roleMapper;
    private final SysRoleMenuMapper roleMenuMapper;
    private final SysMenuMapper menuMapper;
    private final SysMenuModuleMapper menuModuleMapper;

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        List<SysRoleEntity> roles = loadUserRoles(String.valueOf(loginId));
        return roles.stream().map(SysRoleEntity::getRoleCode).distinct().toList();
    }

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        List<SysRoleEntity> roles = loadUserRoles(String.valueOf(loginId));
        if (roles.isEmpty()) {
            return List.of();
        }
        boolean isSuper = roles.stream().anyMatch(r -> SUPER_ADMIN_ROLE.equals(r.getRoleCode()));
        if (isSuper) {
            return List.of("*");
        }
        List<String> roleIds = roles.stream().map(SysRoleEntity::getId).distinct().toList();
        List<SysRoleMenuEntity> rms = roleMenuMapper.selectList(
                new LambdaQueryWrapper<SysRoleMenuEntity>().in(SysRoleMenuEntity::getRoleId, roleIds)
        );
        if (rms.isEmpty()) {
            return List.of();
        }
        Set<String> disabledModuleCodes = new HashSet<>();
        for (SysMenuModuleEntity mod : menuModuleMapper.selectList(
                new LambdaQueryWrapper<SysMenuModuleEntity>().eq(SysMenuModuleEntity::getDisabled, true))) {
            if (mod.getModuleCode() != null && !mod.getModuleCode().isBlank()) {
                disabledModuleCodes.add(mod.getModuleCode().trim());
            }
        }

        Set<String> menuIds = new HashSet<>();
        rms.forEach(rm -> menuIds.add(rm.getMenuId()));
        List<SysMenuEntity> menus = menuMapper.selectList(
                new LambdaQueryWrapper<SysMenuEntity>()
                        .in(SysMenuEntity::getId, menuIds)
                        .eq(SysMenuEntity::getDisabled, false)
        );
        LinkedHashSet<String> perms = new LinkedHashSet<>();
        for (SysMenuEntity m : menus) {
            String mc = (m.getModuleCode() == null || m.getModuleCode().isBlank()) ? "admin" : m.getModuleCode().trim();
            if (disabledModuleCodes.contains(mc)) {
                continue;
            }
            if (m.getPermCode() != null && !m.getPermCode().isBlank()) {
                perms.add(m.getPermCode().trim());
            }
        }
        return new ArrayList<>(perms);
    }

    private List<SysRoleEntity> loadUserRoles(String userId) {
        List<SysUserRoleEntity> links = userRoleMapper.selectList(
                new LambdaQueryWrapper<SysUserRoleEntity>().eq(SysUserRoleEntity::getUserId, userId)
        );
        if (links.isEmpty()) {
            return List.of();
        }
        List<String> roleIds = links.stream().map(SysUserRoleEntity::getRoleId).toList();
        return roleMapper.selectList(
                new LambdaQueryWrapper<SysRoleEntity>()
                        .in(SysRoleEntity::getId, roleIds)
                        .eq(SysRoleEntity::getDisabled, false)
        );
    }
}
