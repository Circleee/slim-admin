package com.slimadmin.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.slimadmin.framework.log.OperLog;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.framework.web.R;
import com.slimadmin.system.service.SysConfigService;
import com.slimadmin.system.service.SysConfigService.ConfigRecord;
import com.slimadmin.system.service.SysConfigService.ConfigSaveRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 系统参数配置管理（动态 KV 配置 + 缓存联动）
 */
@Tag(name = "系统参数配置")
@RestController
@RequestMapping("/sys/config")
@RequiredArgsConstructor
public class SysConfigController {

    private final SysConfigService configService;

    @Operation(summary = "分页查询系统参数")
    @SaCheckPermission("sys:config:list")
    @GetMapping("/page")
    public R<PageResult<ConfigRecord>> pageConfigs(
            @RequestParam(required = false) String configName,
            @RequestParam(required = false) String configKey,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(configService.pageConfigs(configName, configKey, pageNum, pageSize));
    }

    @Operation(summary = "按键名读取系统参数值（带缓存，敏感键名需参数查询权限）")
    @GetMapping("/value/{configKey}")
    public R<String> getValue(@PathVariable String configKey) {
        return R.ok(configService.getValue(configKey));
    }

    @Operation(summary = "新增系统参数")
    @SaCheckPermission("sys:config:add")
    @OperLog(module = "参数配置", action = "新增参数")
    @PostMapping("/save")
    public R<ConfigRecord> saveConfig(@Valid @RequestBody ConfigSaveRequest req) {
        return R.ok("新增成功", configService.saveConfig(req));
    }

    @Operation(summary = "编辑系统参数")
    @SaCheckPermission("sys:config:edit")
    @OperLog(module = "参数配置", action = "编辑参数")
    @PutMapping("/update")
    public R<ConfigRecord> updateConfig(@Valid @RequestBody ConfigSaveRequest req) {
        return R.ok("保存成功", configService.updateConfig(req));
    }

    @Operation(summary = "删除系统参数")
    @SaCheckPermission("sys:config:delete")
    @OperLog(module = "参数配置", action = "删除参数")
    @DeleteMapping("/{id}")
    public R<Void> deleteConfig(@PathVariable String id) {
        configService.deleteConfig(id);
        return R.ok("删除成功", null);
    }

    @Operation(summary = "刷新系统参数缓存")
    @SaCheckPermission("sys:config:edit")
    @PostMapping("/refresh-cache")
    public R<Void> refreshCache() {
        configService.refreshCache();
        return R.ok("参数缓存已刷新", null);
    }
}
