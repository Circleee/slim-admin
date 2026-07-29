package com.slimadmin.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.slimadmin.framework.log.OperLog;
import com.slimadmin.framework.web.R;
import com.slimadmin.system.service.SysMenuService;
import com.slimadmin.system.service.SysMenuService.MenuModuleRecord;
import com.slimadmin.system.service.SysMenuService.MenuModuleSaveRequest;
import com.slimadmin.system.service.SysMenuService.MenuNode;
import com.slimadmin.system.service.SysMenuService.MenuSaveRequest;
import com.slimadmin.system.service.SysMenuService.ModuleMenuGroup;
import com.slimadmin.system.service.SysMenuService.ModuleUserAccess;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 菜单模块与权限管理 + 当前登录用户动态菜单树接口
 */
@Tag(name = "菜单权限管理")
@RestController
@RequestMapping("/sys/menu")
@RequiredArgsConstructor
public class SysMenuController {

    public static final String DEFAULT_MODULE_CODE = SysMenuService.DEFAULT_MODULE_CODE;

    private final SysMenuService menuService;

    @Operation(summary = "查询菜单模块列表（含各模块菜单数量统计）")
    @SaCheckPermission(value = {"sys:menu:list", "sys:role:assignMenu", "sys:role:list"}, mode = SaMode.OR)
    @GetMapping("/modules")
    public R<List<MenuModuleRecord>> listModules() {
        return R.ok(menuService.listModules());
    }

    @Operation(summary = "新增菜单模块（如独立前台应用或移动端）")
    @SaCheckPermission("sys:menu:add")
    @OperLog(module = "菜单权限", action = "新增菜单模块")
    @PostMapping("/module/save")
    public R<MenuModuleRecord> saveModule(@Valid @RequestBody MenuModuleSaveRequest req) {
        return R.ok("保存成功", menuService.saveModule(req));
    }

    @Operation(summary = "编辑菜单模块")
    @SaCheckPermission("sys:menu:edit")
    @OperLog(module = "菜单权限", action = "编辑菜单模块")
    @PutMapping("/module/update")
    public R<Void> updateModule(@Valid @RequestBody MenuModuleSaveRequest req) {
        menuService.updateModule(req);
        return R.ok("保存成功", null);
    }

    @Operation(summary = "删除菜单模块（需先清空模块下菜单）")
    @SaCheckPermission("sys:menu:delete")
    @OperLog(module = "菜单权限", action = "删除菜单模块")
    @DeleteMapping("/module/{id}")
    public R<Void> deleteModule(@PathVariable String id) {
        menuService.deleteModule(id);
        return R.ok("删除成功", null);
    }

    @Operation(summary = "查询菜单与按钮权限树（支持按 moduleCode 筛选）")
    @SaCheckPermission(value = {"sys:menu:list", "sys:role:assignMenu", "sys:role:list"}, mode = SaMode.OR)
    @GetMapping("/tree")
    public R<List<MenuNode>> fullTree(@RequestParam(required = false) String moduleCode) {
        return R.ok(menuService.fullTree(moduleCode));
    }

    @Operation(summary = "按菜单模块分组查询完整菜单与按钮权限树（角色授权专用）")
    @SaCheckPermission(value = {"sys:menu:list", "sys:role:assignMenu", "sys:role:list"}, mode = SaMode.OR)
    @GetMapping("/tree-by-modules")
    public R<List<ModuleMenuGroup>> treeByModules() {
        return R.ok(menuService.treeByModules());
    }

    @Operation(summary = "查询当前登录用户在指定模块下已授权的导航菜单树（默认 admin 管理后台）")
    @GetMapping("/user-tree")
    public R<List<MenuNode>> userMenuTree(
            @RequestParam(defaultValue = DEFAULT_MODULE_CODE) String moduleCode
    ) {
        return R.ok(menuService.userMenuTree(moduleCode));
    }

    @Operation(summary = "独立前台运行时拉取指定模块的导航菜单树与按钮权限标识")
    @GetMapping("/user-access")
    public R<ModuleUserAccess> userModuleAccess(@RequestParam String moduleCode) {
        return R.ok(menuService.userModuleAccess(moduleCode));
    }

    @Operation(summary = "新增菜单或按钮权限")
    @SaCheckPermission("sys:menu:add")
    @OperLog(module = "菜单权限", action = "新增菜单")
    @PostMapping("/save")
    public R<String> saveMenu(@Valid @RequestBody MenuSaveRequest req) {
        return R.ok("保存成功", menuService.saveMenu(req));
    }

    @Operation(summary = "编辑菜单或按钮权限")
    @SaCheckPermission("sys:menu:edit")
    @OperLog(module = "菜单权限", action = "编辑菜单")
    @PutMapping("/update")
    public R<Void> updateMenu(@Valid @RequestBody MenuSaveRequest req) {
        menuService.updateMenu(req);
        return R.ok("保存成功", null);
    }

    @Operation(summary = "删除菜单或按钮权限")
    @SaCheckPermission("sys:menu:delete")
    @OperLog(module = "菜单权限", action = "删除菜单")
    @DeleteMapping("/{id}")
    public R<Void> deleteMenu(@PathVariable String id) {
        menuService.deleteMenu(id);
        return R.ok("删除成功", null);
    }
}
