package com.slimadmin.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.slimadmin.framework.log.OperLog;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.framework.web.R;
import com.slimadmin.system.service.SysOnlineUserService;
import com.slimadmin.system.service.SysOnlineUserService.OnlineUserRecord;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 在线用户会话监控与强制下线管理（基于 Sa-Token 实时会话，绝不向前端暴露明文令牌）
 */
@Tag(name = "在线用户管理")
@RestController
@RequestMapping("/sys/online")
@RequiredArgsConstructor
public class SysOnlineUserController {

    private final SysOnlineUserService onlineUserService;

    @Operation(summary = "分页查询当前在线用户会话")
    @SaCheckPermission("sys:online:list")
    @GetMapping("/page")
    public R<PageResult<OnlineUserRecord>> page(
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String realName,
            @RequestParam(required = false) String ipAddr,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(onlineUserService.page(username, realName, ipAddr, pageNum, pageSize));
    }

    @Operation(summary = "按会话编号强制下线指定会话")
    @SaCheckPermission("sys:online:forceLogout")
    @OperLog(module = "在线用户", action = "强制下线")
    @DeleteMapping("/{sessionId}")
    public R<Void> forceLogout(@PathVariable String sessionId) {
        onlineUserService.forceLogout(sessionId);
        return R.ok("已强制下线", null);
    }

    @Operation(summary = "强制踢出指定用户的全部在线会话")
    @SaCheckPermission("sys:online:forceLogout")
    @OperLog(module = "在线用户", action = "踢出用户全部会话")
    @PostMapping("/kick-user/{userId}")
    public R<Void> kickUser(@PathVariable String userId) {
        onlineUserService.kickUser(userId);
        return R.ok("已踢出该用户全部在线会话", null);
    }
}
