package com.slimadmin.supervise.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.slimadmin.framework.excel.SlimExcelUtil;
import com.slimadmin.framework.log.OperLog;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.framework.web.R;
import com.slimadmin.supervise.service.SupAlertService;
import com.slimadmin.supervise.service.SupAlertService.AddWhitelistRequest;
import com.slimadmin.supervise.service.SupAlertService.AlertRecord;
import com.slimadmin.supervise.service.SupAlertService.ExportFile;
import com.slimadmin.supervise.service.SupAlertService.HandleAlertRequest;
import com.slimadmin.supervise.service.SupAlertService.SuperviseOverview;
import com.slimadmin.supervise.service.SupAlertService.WhitelistRecord;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;

/**
 * 数据监督概览、实时 SSE 推流、预警台账处置与规则豁免白名单接口
 */
@Tag(name = "数据监督-预警与概览")
@RestController
@RequestMapping("/sup")
@RequiredArgsConstructor
public class SupAlertController {

    private final SupAlertService alertService;

    @Operation(summary = "查询数据监督核心概览指标")
    @SaCheckPermission("sup:alert:list")
    @GetMapping("/overview")
    public R<SuperviseOverview> overview() {
        return R.ok(alertService.overview());
    }

    @Operation(summary = "订阅实时 CDC 事件与预警 SSE 推送流")
    @SaCheckPermission(value = {"sup:alert:list", "sup:cdc:list"}, mode = SaMode.OR)
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream() {
        return alertService.subscribeStream();
    }

    @Operation(summary = "分页查询预警台账")
    @SaCheckPermission("sup:alert:list")
    @GetMapping("/alert/page")
    public R<PageResult<AlertRecord>> pageAlerts(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Boolean onlyMine,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(alertService.pageAlerts(keyword, severity, status, onlyMine, pageNum, pageSize));
    }

    @Operation(summary = "导出预警台账（Excel .xlsx）")
    @SaCheckPermission("sup:alert:list")
    @GetMapping("/alert/export")
    public void exportAlerts(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Boolean onlyMine,
            HttpServletResponse response
    ) throws IOException {
        ExportFile file = alertService.exportAlerts(keyword, severity, status, onlyMine);
        SlimExcelUtil.writeResponse(response, file.filename(), file.bytes());
    }

    @Operation(summary = "处置预警（认领 / 已整改 / 已忽略）")
    @SaCheckPermission("sup:alert:handle")
    @OperLog(module = "数据监督", action = "处置预警")
    @PutMapping("/alert/{id}/handle")
    public R<AlertRecord> handleAlert(@PathVariable String id, @Valid @RequestBody HandleAlertRequest req) {
        return R.ok("处置已保存", alertService.handleAlert(id, req));
    }

    @Operation(summary = "将预警对应的规则与主键加入白名单（免重复打扰）")
    @SaCheckPermission("sup:alert:handle")
    @OperLog(module = "数据监督", action = "加入规则白名单")
    @PostMapping("/alert/{id}/whitelist")
    public R<Void> addAlertToWhitelist(@PathVariable String id, @RequestBody(required = false) AddWhitelistRequest req) {
        alertService.addAlertToWhitelist(id, req);
        return R.ok("已加入白名单", null);
    }

    @Operation(summary = "查询规则豁免白名单")
    @SaCheckPermission("sup:alert:list")
    @GetMapping("/whitelist/list")
    public R<List<WhitelistRecord>> listWhitelist() {
        return R.ok(alertService.listWhitelist());
    }

    @Operation(summary = "移除规则豁免白名单")
    @SaCheckPermission("sup:alert:handle")
    @DeleteMapping("/whitelist/{id}")
    public R<Void> removeWhitelist(@PathVariable String id) {
        alertService.removeWhitelist(id);
        return R.ok("已移除白名单", null);
    }
}
