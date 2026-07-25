package com.slimadmin.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.slimadmin.framework.log.OperLog;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.framework.web.R;
import com.slimadmin.system.service.SysRoleService;
import com.slimadmin.system.service.SysRoleService.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 角色管理 CRUD + 菜单/按钮授权 + 数据权限配置 + 批量成员授权
 */
@Tag(name = "角色管理")
@RestController
@RequestMapping("/sys/role")
@RequiredArgsConstructor
public class SysRoleController {

    private final SysRoleService roleService;

    @Operation(summary = "查询全部启用角色（下拉选择用）")
    @GetMapping("/list")
    public R<List<RoleRecord>> listAllRoles() {
        return R.ok(roleService.listAllRoles());
    }

    @Operation(summary = "分页查询角色列表")
    @SaCheckPermission("sys:role:list")
    @GetMapping("/page")
    public R<PageResult<RoleRecord>> pageRoles(
            @RequestParam(required = false) String roleCode,
            @RequestParam(required = false) String roleName,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(roleService.pageRoles(roleCode, roleName, pageNum, pageSize));
    }

    @Operation(summary = "新增角色")
    @SaCheckPermission("sys:role:add")
    @OperLog(module = "角色管理", action = "新增角色")
    @PostMapping("/save")
    public R<RoleRecord> saveRole(@Valid @RequestBody RoleSaveRequest req) {
        return R.ok("新增角色成功", roleService.saveRole(req));
    }

    @Operation(summary = "编辑角色")
    @SaCheckPermission("sys:role:edit")
    @OperLog(module = "角色管理", action = "编辑角色")
    @PutMapping("/update")
    public R<RoleRecord> updateRole(@Valid @RequestBody RoleSaveRequest req) {
        return R.ok("修改角色成功", roleService.updateRole(req));
    }

    @Operation(summary = "删除角色")
    @SaCheckPermission("sys:role:delete")
    @OperLog(module = "角色管理", action = "删除角色")
    @DeleteMapping("/{id}")
    public R<Void> deleteRole(@PathVariable String id) {
        roleService.deleteRole(id);
        return R.ok("删除成功", null);
    }

    @Operation(summary = "获取角色已授权的菜单与按钮 ID 列表")
    @SaCheckPermission("sys:role:list")
    @GetMapping("/{id}/menus")
    public R<List<String>> getRoleMenus(@PathVariable String id) {
        return R.ok(roleService.getRoleMenus(id));
    }

    @Operation(summary = "保存角色菜单与按钮权限授权")
    @SaCheckPermission("sys:role:assignMenu")
    @OperLog(module = "角色管理", action = "菜单授权")
    @PutMapping("/{id}/menus")
    public R<Void> assignRoleMenus(@PathVariable String id, @RequestBody AssignMenusRequest req) {
        roleService.assignRoleMenus(id, req);
        return R.ok("权限授权已保存", null);
    }

    @Operation(summary = "获取角色数据权限配置（数据范围与自定义机构 ID 列表）")
    @SaCheckPermission("sys:role:list")
    @GetMapping("/{id}/data-scope")
    public R<DataScopeConfig> getRoleDataScope(@PathVariable String id) {
        return R.ok(roleService.getRoleDataScope(id));
    }

    @Operation(summary = "保存角色数据权限配置")
    @SaCheckPermission("sys:role:edit")
    @OperLog(module = "角色管理", action = "数据权限配置")
    @PutMapping("/{id}/data-scope")
    public R<Void> assignRoleDataScope(@PathVariable String id, @RequestBody DataScopeConfig req) {
        roleService.assignRoleDataScope(id, req);
        return R.ok("数据权限已保存", null);
    }

    @Operation(summary = "分页查询角色已授权用户列表")
    @SaCheckPermission("sys:role:list")
    @GetMapping("/{id}/users/page")
    public R<PageResult<RoleMemberRecord>> pageAssignedUsers(
            @PathVariable String id,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String realName,
            @RequestParam(required = false) String orgId,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(roleService.pageAssignedUsers(id, username, realName, orgId, pageNum, pageSize));
    }

    @Operation(summary = "分页查询角色未授权用户列表（用于批量添加成员）")
    @SaCheckPermission("sys:role:list")
    @GetMapping("/{id}/users/unassigned")
    public R<PageResult<RoleMemberRecord>> pageUnassignedUsers(
            @PathVariable String id,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String realName,
            @RequestParam(required = false) String orgId,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(roleService.pageUnassignedUsers(id, username, realName, orgId, pageNum, pageSize));
    }

    @Operation(summary = "批量将用户添加到角色")
    @SaCheckPermission("sys:user:assignRole")
    @OperLog(module = "角色管理", action = "批量授权用户")
    @PostMapping("/{id}/users/grant")
    public R<Integer> grantUsers(@PathVariable String id, @RequestBody RoleUserIdsRequest req) {
        int added = roleService.grantUsers(id, req);
        return R.ok("已成功添加 " + added + " 名成员", added);
    }

    @Operation(summary = "按机构一键批量授权角色（可选包含下属子机构）")
    @SaCheckPermission("sys:user:assignRole")
    @OperLog(module = "角色管理", action = "按机构批量授权")
    @PostMapping("/{id}/users/grant-by-org")
    public R<Integer> grantUsersByOrg(@PathVariable String id, @Valid @RequestBody GrantByOrgRequest req) {
        GrantByOrgResult res = roleService.grantUsersByOrg(id, req);
        return R.ok("已为「" + res.orgName() + "」新增授权 " + res.added() + " 名成员", res.added());
    }

    @Operation(summary = "批量从角色移除用户")
    @SaCheckPermission("sys:user:assignRole")
    @OperLog(module = "角色管理", action = "批量移除成员")
    @PostMapping("/{id}/users/revoke")
    public R<Integer> revokeUsers(@PathVariable String id, @RequestBody RoleUserIdsRequest req) {
        int removed = roleService.revokeUsers(id, req);
        return R.ok("已移除 " + removed + " 名成员", removed);
    }
}
