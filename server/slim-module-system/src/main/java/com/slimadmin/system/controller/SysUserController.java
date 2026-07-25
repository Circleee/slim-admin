package com.slimadmin.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.slimadmin.framework.excel.ExcelImportResult;
import com.slimadmin.framework.excel.SlimExcelUtil;
import com.slimadmin.framework.log.OperLog;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.framework.web.R;
import com.slimadmin.system.service.SysUserService;
import com.slimadmin.system.service.SysUserService.AssignRolesRequest;
import com.slimadmin.system.service.SysUserService.BatchAssignResult;
import com.slimadmin.system.service.SysUserService.BatchAssignRolesRequest;
import com.slimadmin.system.service.SysUserService.ExportFile;
import com.slimadmin.system.service.SysUserService.UserRecord;
import com.slimadmin.system.service.SysUserService.UserSaveRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

/**
 * 用户管理 CRUD + 重置密码 + 分配角色 + 导入导出接口
 */
@Tag(name = "用户管理")
@RestController
@RequestMapping("/sys/user")
@RequiredArgsConstructor
public class SysUserController {

    private final SysUserService userService;

    @Operation(summary = "分页查询用户列表（附带角色并受数据权限过滤）")
    @SaCheckPermission("sys:user:list")
    @GetMapping("/page")
    public R<PageResult<UserRecord>> pageUsers(
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String realName,
            @RequestParam(required = false) String orgId,
            @RequestParam(required = false) Boolean disabled,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(userService.pageUsers(username, realName, orgId, disabled, pageNum, pageSize));
    }

    @Operation(summary = "新增用户（未填写密码时读取系统默认密码参数）")
    @SaCheckPermission("sys:user:add")
    @OperLog(module = "用户管理", action = "新增用户")
    @PostMapping("/save")
    public R<String> saveUser(@Valid @RequestBody UserSaveRequest req) {
        return R.ok("新增用户成功", userService.saveUser(req));
    }

    @Operation(summary = "编辑用户")
    @SaCheckPermission("sys:user:edit")
    @OperLog(module = "用户管理", action = "编辑用户")
    @PutMapping("/update")
    public R<Void> updateUser(@Valid @RequestBody UserSaveRequest req) {
        userService.updateUser(req);
        return R.ok("修改用户成功", null);
    }

    @Operation(summary = "重置用户密码")
    @SaCheckPermission("sys:user:resetPwd")
    @OperLog(module = "用户管理", action = "重置密码")
    @PostMapping("/{id}/reset-password")
    public R<Void> resetPassword(@PathVariable String id, @RequestParam(required = false) String password) {
        userService.resetPassword(id, password);
        return R.ok("密码重置成功", null);
    }

    @Operation(summary = "分配用户角色")
    @SaCheckPermission("sys:user:assignRole")
    @OperLog(module = "用户管理", action = "分配角色")
    @PutMapping("/{id}/roles")
    public R<Void> assignRoles(@PathVariable String id, @RequestBody AssignRolesRequest req) {
        userService.assignRoles(id, req == null ? List.of() : req.roleIds());
        return R.ok("角色分配成功", null);
    }

    @Operation(summary = "批量分配用户角色（支持 APPEND 追加 / REPLACE 覆盖 / REMOVE 移除）")
    @SaCheckPermission("sys:user:assignRole")
    @OperLog(module = "用户管理", action = "批量分配角色")
    @PostMapping("/batch-assign-roles")
    public R<Integer> batchAssignRoles(@RequestBody BatchAssignRolesRequest req) {
        BatchAssignResult result = userService.batchAssignRoles(req);
        return R.ok(result.message(), result.count());
    }

    @Operation(summary = "删除用户（逻辑删除）")
    @SaCheckPermission("sys:user:delete")
    @OperLog(module = "用户管理", action = "删除用户")
    @DeleteMapping("/{id}")
    public R<Void> deleteUser(@PathVariable String id) {
        userService.deleteUser(id);
        return R.ok("删除成功", null);
    }

    @Operation(summary = "导出用户列表（Excel .xlsx，受数据权限过滤）")
    @SaCheckPermission("sys:user:list")
    @OperLog(module = "用户管理", action = "导出用户")
    @GetMapping("/export")
    public void exportUsers(
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String realName,
            @RequestParam(required = false) String orgId,
            @RequestParam(required = false) Boolean disabled,
            HttpServletResponse response
    ) throws IOException {
        ExportFile file = userService.exportUsers(username, realName, orgId, disabled);
        SlimExcelUtil.writeResponse(response, file.filename(), file.bytes());
    }

    @Operation(summary = "下载用户批量导入模板（Excel .xlsx）")
    @SaCheckPermission("sys:user:add")
    @GetMapping("/import-template")
    public void downloadUserImportTemplate(HttpServletResponse response) throws IOException {
        ExportFile file = userService.buildImportTemplate();
        SlimExcelUtil.writeResponse(response, file.filename(), file.bytes());
    }

    @Operation(summary = "批量导入用户（Excel .xlsx / .xls）")
    @SaCheckPermission("sys:user:add")
    @OperLog(module = "用户管理", action = "批量导入用户")
    @PostMapping("/import")
    public R<ExcelImportResult> importUsers(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "false") boolean updateExisting
    ) throws IOException {
        return R.ok(userService.importUsers(file, updateExisting));
    }
}
