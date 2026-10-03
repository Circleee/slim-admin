package com.slimadmin.supervise.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.slimadmin.framework.log.OperLog;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.framework.web.R;
import com.slimadmin.supervise.engine.SuperviseRuleEngine;
import com.slimadmin.supervise.service.SupCdcSourceService.ToggleStatusRequest;
import com.slimadmin.supervise.service.SupRuleService;
import com.slimadmin.supervise.service.SupRuleService.RuleRecord;
import com.slimadmin.supervise.service.SupRuleService.RuleSaveRequest;
import com.slimadmin.supervise.service.SupRuleService.RuleSimulateRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 动态监督规则管理与在线试跑沙箱接口
 */
@Tag(name = "数据监督-监督规则")
@RestController
@RequestMapping("/sup/rule")
@RequiredArgsConstructor
public class SupRuleController {

    private final SupRuleService ruleService;

    @Operation(summary = "分页查询动态监督规则")
    @SaCheckPermission("sup:rule:list")
    @GetMapping("/page")
    public R<PageResult<RuleRecord>> pageRules(
            @RequestParam(required = false) String ruleName,
            @RequestParam(required = false) String ruleType,
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(ruleService.pageRules(ruleName, ruleType, severity, enabled, pageNum, pageSize));
    }

    @Operation(summary = "新增监督规则（热加载生效）")
    @SaCheckPermission("sup:rule:edit")
    @OperLog(module = "数据监督", action = "新增监督规则")
    @PostMapping("/save")
    public R<RuleRecord> saveRule(@Valid @RequestBody RuleSaveRequest req) {
        return R.ok("新增规则成功", ruleService.saveRule(req));
    }

    @Operation(summary = "编辑监督规则（热加载生效）")
    @SaCheckPermission("sup:rule:edit")
    @OperLog(module = "数据监督", action = "编辑监督规则")
    @PutMapping("/update")
    public R<RuleRecord> updateRule(@Valid @RequestBody RuleSaveRequest req) {
        return R.ok("修改规则成功", ruleService.updateRule(req));
    }

    @Operation(summary = "启停监督规则（热加载免重启）")
    @SaCheckPermission("sup:rule:edit")
    @OperLog(module = "数据监督", action = "启停监督规则")
    @PutMapping("/{id}/status")
    public R<Void> toggleRuleStatus(@PathVariable String id, @RequestBody ToggleStatusRequest req) {
        ruleService.toggleRuleStatus(id, req.enabled());
        return R.ok(req.enabled() ? "规则已启用" : "规则已停用", null);
    }

    @Operation(summary = "立即执行一次 SQL 巡检规则")
    @SaCheckPermission("sup:rule:edit")
    @PostMapping("/{id}/run-sql")
    public R<SuperviseRuleEngine.RuleEvalResult> runSqlRuleNow(@PathVariable String id) {
        return R.ok(ruleService.runSqlRuleNow(id));
    }

    @Operation(summary = "在线规则试跑沙箱（不产生真实预警，实时展示每条判定轨迹）")
    @SaCheckPermission("sup:rule:list")
    @PostMapping("/simulate")
    public R<SuperviseRuleEngine.RuleEvalResult> simulateRule(@Valid @RequestBody RuleSimulateRequest req) {
        return R.ok(ruleService.simulateRule(req));
    }

    @Operation(summary = "删除监督规则")
    @SaCheckPermission("sup:rule:edit")
    @OperLog(module = "数据监督", action = "删除监督规则")
    @DeleteMapping("/{id}")
    public R<Void> deleteRule(@PathVariable String id) {
        ruleService.deleteRule(id);
        return R.ok("删除成功", null);
    }
}
