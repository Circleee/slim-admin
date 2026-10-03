package com.slimadmin.supervise.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.slimadmin.framework.log.OperLog;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.framework.web.R;
import com.slimadmin.supervise.model.CdcDiagnosticResult;
import com.slimadmin.supervise.service.SupCdcSourceService;
import com.slimadmin.supervise.service.SupCdcSourceService.CdcEventRecord;
import com.slimadmin.supervise.service.SupCdcSourceService.CdcSourceRecord;
import com.slimadmin.supervise.service.SupCdcSourceService.CdcSourceSaveRequest;
import com.slimadmin.supervise.service.SupCdcSourceService.ToggleStatusRequest;
import com.slimadmin.supervise.service.SupCdcSourceService.WebhookPushRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * CDC 采集源管理、事件流查询与外部 Webhook 推流接口
 */
@Tag(name = "数据监督-CDC采集源")
@RestController
@RequestMapping("/sup/cdc")
@RequiredArgsConstructor
public class SupCdcSourceController {

    private final SupCdcSourceService cdcSourceService;

    @Operation(summary = "分页查询 CDC 采集源")
    @SaCheckPermission("sup:cdc:list")
    @GetMapping("/page")
    public R<PageResult<CdcSourceRecord>> pageSources(
            @RequestParam(required = false) String sourceName,
            @RequestParam(required = false) String captureMode,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(cdcSourceService.pageSources(sourceName, captureMode, pageNum, pageSize));
    }

    @Operation(summary = "查询全部 CDC 采集源简要选项（供规则绑定下拉使用）")
    @GetMapping("/options")
    public R<List<CdcSourceRecord>> listSourceOptions() {
        return R.ok(cdcSourceService.listSourceOptions());
    }

    @Operation(summary = "新增 CDC 采集源")
    @SaCheckPermission("sup:cdc:edit")
    @OperLog(module = "数据监督", action = "新增CDC采集源")
    @PostMapping("/save")
    public R<CdcSourceRecord> saveSource(@Valid @RequestBody CdcSourceSaveRequest req) {
        return R.ok("新增采集源成功", cdcSourceService.saveSource(req));
    }

    @Operation(summary = "编辑 CDC 采集源")
    @SaCheckPermission("sup:cdc:edit")
    @OperLog(module = "数据监督", action = "编辑CDC采集源")
    @PutMapping("/update")
    public R<CdcSourceRecord> updateSource(@Valid @RequestBody CdcSourceSaveRequest req) {
        return R.ok("修改采集源成功", cdcSourceService.updateSource(req));
    }

    @Operation(summary = "启停 CDC 采集源")
    @SaCheckPermission("sup:cdc:edit")
    @OperLog(module = "数据监督", action = "启停CDC采集源")
    @PutMapping("/{id}/status")
    public R<CdcSourceRecord> toggleSourceStatus(@PathVariable String id, @RequestBody ToggleStatusRequest req) {
        return R.ok(req.enabled() ? "采集源已启动" : "采集源已停止", cdcSourceService.toggleSourceStatus(id, req.enabled()));
    }

    @Operation(summary = "环境前置诊断（检测 WAL/Binlog/触发器/连接权限）")
    @SaCheckPermission("sup:cdc:list")
    @PostMapping("/{id}/diagnose")
    public R<CdcDiagnosticResult> diagnoseSource(@PathVariable String id) {
        return R.ok(cdcSourceService.diagnoseSource(id));
    }

    @Operation(summary = "手动触发一次拉取/消费（用于 PG 触发器队列或快照轮询立即刷新）")
    @SaCheckPermission("sup:cdc:edit")
    @PostMapping("/{id}/poll-now")
    public R<Void> pollSourceNow(@PathVariable String id) {
        cdcSourceService.pollSourceNow(id);
        return R.ok("已触发立即同步", null);
    }

    @Operation(summary = "删除 CDC 采集源")
    @SaCheckPermission("sup:cdc:edit")
    @OperLog(module = "数据监督", action = "删除CDC采集源")
    @DeleteMapping("/{id}")
    public R<Void> deleteSource(@PathVariable String id) {
        cdcSourceService.deleteSource(id);
        return R.ok("删除成功", null);
    }

    @Operation(summary = "分页查询标准化 CDC 变更事件流")
    @SaCheckPermission("sup:cdc:list")
    @GetMapping("/events/page")
    public R<PageResult<CdcEventRecord>> pageEvents(
            @RequestParam(required = false) String sourceId,
            @RequestParam(required = false) String opType,
            @RequestParam(required = false) String pkValue,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(cdcSourceService.pageEvents(sourceId, opType, pkValue, pageNum, pageSize));
    }

    @Operation(summary = "清空变更事件历史")
    @SaCheckPermission("sup:cdc:edit")
    @DeleteMapping("/events/clean")
    public R<Void> cleanEvents(@RequestParam(required = false) String sourceId) {
        cdcSourceService.cleanEvents(sourceId);
        return R.ok("事件历史已清空", null);
    }

    @Operation(summary = "外部 Webhook 推流入口（兼容 Flink CDC / Debezium Server / Canal / 业务推送）")
    @PostMapping("/webhook/{sourceCode}")
    public R<Map<String, Object>> ingestWebhook(
            @PathVariable String sourceCode,
            @RequestHeader(value = "X-Cdc-Secret", required = false) String secretHeader,
            @RequestBody WebhookPushRequest req
    ) {
        return R.ok(cdcSourceService.ingestWebhook(sourceCode, secretHeader, req));
    }
}
