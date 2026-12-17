package com.slimadmin.flow.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.slimadmin.flow.model.FlowTreeModels.FlowTreeNode;
import com.slimadmin.flow.model.FlowTreeModels.ValidationError;
import com.slimadmin.flow.service.SlimFlowDefinitionService;
import com.slimadmin.flow.service.SlimFlowDefinitionService.*;
import com.slimadmin.framework.log.OperLog;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.framework.web.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 流程分类与流程模型设计管理接口
 */
@Tag(name = "审批流程模型管理")
@ConditionalOnProperty(prefix = "warm-flow", name = "enabled", havingValue = "true")
@RestController
@RequestMapping("/flow")
@RequiredArgsConstructor
public class FlowDefController {

    private final SlimFlowDefinitionService definitionService;

    public record CategorySaveReq(String id, String catCode, String catName, String icon, Integer sortNo, Boolean disabled) {}
    public record StatusToggleReq(boolean active) {}

    // ===== 流程分类 =====

    @Operation(summary = "查询流程分类列表")
    @GetMapping("/category/list")
    public R<List<CategoryRecord>> listCategories(@RequestParam(defaultValue = "false") boolean includeDisabled) {
        return R.ok(definitionService.listCategories(includeDisabled));
    }

    @Operation(summary = "新增流程分类")
    @SaCheckPermission("flow:def:add")
    @OperLog(module = "审批流程", action = "新增流程分类")
    @PostMapping("/category/save")
    public R<CategoryRecord> saveCategory(@RequestBody CategorySaveReq req) {
        return R.ok("保存成功", definitionService.saveCategory(req.catCode(), req.catName(), req.icon(), req.sortNo(), req.disabled()));
    }

    @Operation(summary = "编辑流程分类")
    @SaCheckPermission("flow:def:edit")
    @OperLog(module = "审批流程", action = "编辑流程分类")
    @PutMapping("/category/update")
    public R<CategoryRecord> updateCategory(@RequestBody CategorySaveReq req) {
        return R.ok("保存成功", definitionService.updateCategory(req.id(), req.catName(), req.icon(), req.sortNo(), req.disabled()));
    }

    @Operation(summary = "删除流程分类")
    @SaCheckPermission("flow:def:delete")
    @OperLog(module = "审批流程", action = "删除流程分类")
    @DeleteMapping("/category/{id}")
    public R<Void> deleteCategory(@PathVariable String id) {
        definitionService.deleteCategory(id);
        return R.ok("删除成功", null);
    }

    // ===== 流程模型定义 =====

    @Operation(summary = "分页查询流程模型")
    @SaCheckPermission("flow:def:list")
    @GetMapping("/def/page")
    public R<PageResult<FlowDefSummary>> pageDefs(
            @RequestParam(required = false) String flowName,
            @RequestParam(required = false) String flowCode,
            @RequestParam(required = false) String catId,
            @RequestParam(required = false) Integer isPublish,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(definitionService.pageDefinitions(flowName, flowCode, catId, isPublish, pageNum, pageSize));
    }

    @Operation(summary = "查询流程模型详情与设计图")
    @SaCheckPermission("flow:def:list")
    @GetMapping("/def/{defId}")
    public R<FlowDefDetail> getDef(@PathVariable Long defId) {
        return R.ok(definitionService.getDetail(defId));
    }

    @Operation(summary = "新建或保存流程模型与卡片设计图")
    @SaCheckPermission("flow:def:edit")
    @OperLog(module = "审批流程", action = "保存流程设计")
    @PostMapping("/def/save")
    public R<FlowDefDetail> saveDef(@RequestBody FlowDefSaveCmd cmd) {
        return R.ok("保存成功", definitionService.saveOrUpdate(cmd));
    }

    @Operation(summary = "校验流程卡片设计图合法性")
    @SaCheckPermission("flow:def:edit")
    @PostMapping("/def/validate")
    public R<List<ValidationError>> validateTree(@RequestBody FlowTreeNode uiTree) {
        return R.ok(definitionService.validateTree(uiTree));
    }

    @Operation(summary = "发布流程版本")
    @SaCheckPermission("flow:def:publish")
    @OperLog(module = "审批流程", action = "发布流程版本")
    @PostMapping("/def/{defId}/publish")
    public R<FlowDefDetail> publishDef(@PathVariable Long defId) {
        return R.ok("发布成功", definitionService.publish(defId));
    }

    @Operation(summary = "复制流程模型")
    @SaCheckPermission("flow:def:add")
    @OperLog(module = "审批流程", action = "复制流程模型")
    @PostMapping("/def/{defId}/copy")
    public R<FlowDefDetail> copyDef(@PathVariable Long defId) {
        return R.ok("复制成功", definitionService.copyDefinition(defId));
    }

    @Operation(summary = "启用或挂起流程模型")
    @SaCheckPermission("flow:def:edit")
    @OperLog(module = "审批流程", action = "变更流程状态")
    @PutMapping("/def/{defId}/status")
    public R<Void> toggleStatus(@PathVariable Long defId, @RequestBody StatusToggleReq req) {
        definitionService.toggleActivity(defId, req.active());
        return R.ok("状态已更新", null);
    }

    @Operation(summary = "删除流程模型")
    @SaCheckPermission("flow:def:delete")
    @OperLog(module = "审批流程", action = "删除流程模型")
    @DeleteMapping("/def/{defId}")
    public R<Void> deleteDef(@PathVariable Long defId) {
        definitionService.deleteDefinition(defId);
        return R.ok("删除成功", null);
    }

    @Operation(summary = "查询流程历史版本列表")
    @SaCheckPermission("flow:def:list")
    @GetMapping("/def/versions/{flowCode}")
    public R<List<FlowDefSummary>> listVersions(@PathVariable String flowCode) {
        return R.ok(definitionService.listVersions(flowCode));
    }
}
