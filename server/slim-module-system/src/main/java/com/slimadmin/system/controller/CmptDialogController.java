package com.slimadmin.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.slimadmin.framework.log.OperLog;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.framework.web.R;
import com.slimadmin.system.service.CmptDialogService;
import com.slimadmin.system.service.CmptDialogService.DialogDataRequest;
import com.slimadmin.system.service.CmptDialogService.DialogFullConfig;
import com.slimadmin.system.service.CmptDialogService.DialogSummary;
import com.slimadmin.system.service.CmptDialogService.ResolveLabelsRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 常用组件 - 自定义选择弹窗管理与运行时查询引擎
 */
@Tag(name = "自定义选择弹窗")
@RestController
@RequestMapping("/cmpt/dialog")
@RequiredArgsConstructor
public class CmptDialogController {

    private final CmptDialogService dialogService;

    @Operation(summary = "分页查询选择弹窗模型")
    @SaCheckPermission("cmpt:dialog:list")
    @GetMapping("/page")
    public R<PageResult<DialogSummary>> page(
            @RequestParam(required = false) String dialogName,
            @RequestParam(required = false) String dialogCode,
            @RequestParam(required = false) String selectionMode,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(dialogService.page(dialogName, dialogCode, selectionMode, pageNum, pageSize));
    }

    @Operation(summary = "查询选择弹窗详细配置")
    @SaCheckPermission("cmpt:dialog:list")
    @GetMapping("/{id}")
    public R<DialogFullConfig> detail(@PathVariable String id) {
        return R.ok(dialogService.detail(id));
    }

    @Operation(summary = "保存选择弹窗配置（新增或编辑）")
    @OperLog(module = "选择弹窗", action = "保存选择弹窗")
    @SaCheckPermission(value = {"cmpt:dialog:add", "cmpt:dialog:edit"}, mode = SaMode.OR)
    @PostMapping("/save")
    public R<DialogFullConfig> save(@Valid @RequestBody DialogFullConfig req) {
        return R.ok("保存成功", dialogService.save(req));
    }

    @Operation(summary = "删除选择弹窗")
    @OperLog(module = "选择弹窗", action = "删除选择弹窗")
    @SaCheckPermission("cmpt:dialog:delete")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable String id) {
        dialogService.delete(id);
        return R.ok("删除成功", null);
    }

    @Operation(summary = "运行时获取选择弹窗配置（登录态通用）")
    @GetMapping("/runtime/config/{dialogCode}")
    public R<DialogFullConfig> runtimeConfig(@PathVariable String dialogCode) {
        return R.ok(dialogService.runtimeConfig(dialogCode));
    }

    @Operation(summary = "运行时分页查询选择弹窗数据（登录态通用）")
    @PostMapping("/runtime/data")
    public R<PageResult<Map<String, Object>>> runtimeData(@Valid @RequestBody DialogDataRequest req) {
        return R.ok(dialogService.runtimeData(req));
    }

    @Operation(summary = "运行时按主键批量反查显示名称（供表单编辑态回显）")
    @PostMapping("/runtime/resolve-labels")
    public R<Map<String, String>> resolveLabels(@Valid @RequestBody ResolveLabelsRequest req) {
        return R.ok(dialogService.resolveLabels(req));
    }
}
