package com.slimadmin.flow.engine;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.system.domain.SysUserRoleEntity;
import com.slimadmin.system.mapper.SysUserRoleMapper;
import lombok.RequiredArgsConstructor;
import org.dromara.warm.flow.core.handler.PermissionHandler;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Warm-Flow 权限处理器：无缝接入 Sa-Token 当前登录用户
 */
@ConditionalOnProperty(prefix = "warm-flow", name = "enabled", havingValue = "true")
@Component
@RequiredArgsConstructor
public class SlimPermissionHandler implements PermissionHandler {

    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;

    @Override
    public List<String> permissions() {
        String userId = getHandler();
        if (userId == null || userId.isBlank()) {
            return List.of();
        }
        List<String> perms = new ArrayList<>();
        perms.add(userId);
        perms.add("user:" + userId);
        SysUserEntity user = userMapper.selectById(userId);
        if (user != null && user.getOrgId() != null && !user.getOrgId().isBlank()) {
            perms.add("org:" + user.getOrgId());
        }
        List<SysUserRoleEntity> roles = userRoleMapper.selectList(
                new LambdaQueryWrapper<SysUserRoleEntity>().eq(SysUserRoleEntity::getUserId, userId));
        for (SysUserRoleEntity r : roles) {
            if (r.getRoleId() != null) {
                perms.add("role:" + r.getRoleId());
            }
        }
        return perms;
    }

    @Override
    public String getHandler() {
        try {
            if (StpUtil.isLogin()) {
                return StpUtil.getLoginIdAsString();
            }
        } catch (Exception ignored) {
            // 非 Web 请求上下文返回空
        }
        return "";
    }
}
