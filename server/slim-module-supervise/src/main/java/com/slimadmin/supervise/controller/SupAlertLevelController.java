package com.slimadmin.supervise.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.slimadmin.framework.log.OperLog;
import com.slimadmin.framework.web.R;
import com.slimadmin.supervise.service.SupAlertLevelService;
import com.slimadmin.supervise.service.SupAlertLevelService.AlertLevelRecord;
import com.slimadmin.supervise.service.SupAlertLevelService.AlertLevelSaveRequest;
import com.slimadmin.supervise.service.SupCdcSourceService.ToggleStatusRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 数据监督报警等级配置与分级策略接口
 */
@Tag(name = "数据监督-报警等级")
@RestController
@RequestMapping("/sup/level")
@RequiredArgsConstructor
public class SupAlertLevelController {

    private final SupAlertLevelService levelService;

    @Operation(summary = "查询全部报警等级及分级统计")
    @SaCheckPermission(value = {"sup:level:list", "sup:alert:list", "sup:rule:list"}, mode = SaMode.OR)
    @GetMapping("/list")
    public R<List<AlertLevelRecord>> listLevels() {
        return R.ok(levelService.listLevels(false));
    }

    @Operation(summary = "查询启用中的报警等级下拉选项")
    @SaCheckPermission(value = {"sup:level:list", "sup:alert:list", "sup:rule:list"}, mode = SaMode.OR)
    @GetMapping("/options")
    public R<List<AlertLevelRecord>> listEnabledOptions() {
        return R.ok(levelService.listLevels(true));
    }

    @Operation(summary = "新增自定义报警等级")
    @SaCheckPermission("sup:level:edit")
    @OperLog(module = "数据监督", action = "新增报警等级")
    @PostMapping("/save")
    public R<AlertLevelRecord> saveLevel(@Valid @RequestBody AlertLevelSaveRequest req) {
        return R.ok("保存成功", levelService.saveLevel(req));
    }

    @Operation(summary = "修改报警等级及分级策略/分管责任人")
    @SaCheckPermission("sup:level:edit")
    @OperLog(module = "数据监督", action = "编辑报警等级")
    @PutMapping("/update")
    public R<AlertLevelRecord> updateLevel(@Valid @RequestBody AlertLevelSaveRequest req) {
        return R.ok("保存成功", levelService.updateLevel(req));
    }

    @Operation(summary = "启停报警等级")
    @SaCheckPermission("sup:level:edit")
    @OperLog(module = "数据监督", action = "启停报警等级")
    @PutMapping("/{id}/status")
    public R<Void> toggleStatus(@PathVariable String id, @RequestBody ToggleStatusRequest req) {
        levelService.toggleStatus(id, req.enabled());
        return R.ok(req.enabled() ? "等级已启用" : "等级已停用", null);
    }

    @Operation(summary = "删除自定义报警等级")
    @SaCheckPermission("sup:level:edit")
    @OperLog(module = "数据监督", action = "删除报警等级")
    @DeleteMapping("/{id}")
    public R<Void> deleteLevel(@PathVariable String id) {
        levelService.deleteLevel(id);
        return R.ok("删除成功", null);
    }
}
