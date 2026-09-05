package com.slimadmin.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.slimadmin.framework.excel.SlimExcelUtil;
import com.slimadmin.framework.log.OperLog;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.framework.web.R;
import com.slimadmin.system.service.CmptLstabService;
import com.slimadmin.system.service.CmptLstabService.LstabFullConfig;
import com.slimadmin.system.service.CmptLstabService.LstabOption;
import com.slimadmin.system.service.CmptLstabService.LstabSummary;
import com.slimadmin.system.service.CmptLstabService.SimulateRuleRequest;
import com.slimadmin.system.service.LsTabRuntimeService;
import com.slimadmin.system.service.LsTabWriteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * 常用组件 - 低代码列表模型管理（ls-tab 设计态 + 运行时接口）
 */
@Tag(name = "低代码列表模型")
@RestController
@RequestMapping("/cmpt/lstab")
@RequiredArgsConstructor
public class CmptLstabController {

    private final CmptLstabService lstabService;
    private final LsTabRuntimeService runtimeService;
    private final LsTabWriteService writeService;

    @Operation(summary = "分页查询列表模型")
    @SaCheckPermission("cmpt:lstab:list")
    @GetMapping("/page")
    public R<PageResult<LstabSummary>> page(
            @RequestParam(required = false) String listName,
            @RequestParam(required = false) String listCode,
            @RequestParam(required = false) String resId,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(lstabService.page(listName, listCode, resId, pageNum, pageSize));
    }

    @Operation(summary = "查询启用中的列表模型选项（供菜单关联与组件选择使用）")
    @SaCheckPermission(value = {"cmpt:lstab:list", "sys:menu:add", "sys:menu:edit"}, mode = SaMode.OR)
    @GetMapping("/options")
    public R<List<LstabOption>> options() {
        return R.ok(lstabService.listOptions());
    }

    @Operation(summary = "查询列表模型完整配置")
    @SaCheckPermission("cmpt:lstab:list")
    @GetMapping("/{id}")
    public R<LstabFullConfig> detail(@PathVariable String id) {
        return R.ok(lstabService.loadFullConfig(id));
    }

    @Operation(summary = "保存列表模型全量配置（新增或更新）")
    @OperLog(module = "列表模型", action = "保存列表模型")
    @SaCheckPermission(value = {"cmpt:lstab:add", "cmpt:lstab:edit"}, mode = SaMode.OR)
    @PostMapping("/save")
    public R<LstabFullConfig> save(@Valid @RequestBody LstabFullConfig req) {
        return R.ok(lstabService.save(req));
    }

    @Operation(summary = "复制列表模型")
    @OperLog(module = "列表模型", action = "复制列表模型")
    @SaCheckPermission("cmpt:lstab:add")
    @PostMapping("/{id}/copy")
    public R<LstabFullConfig> copy(@PathVariable String id) {
        return R.ok(lstabService.copy(id));
    }

    @Operation(summary = "模拟验权：以指定用户身份验证列表数据权限规则")
    @SaCheckPermission("cmpt:lstab:list")
    @PostMapping("/{id}/rules/simulate")
    public R<LsTabRuntimeService.RuleSimulateResult> simulateRules(
            @PathVariable String id,
            @Valid @RequestBody SimulateRuleRequest req
    ) {
        return R.ok(runtimeService.simulateRules(id, req.userId()));
    }

    @Operation(summary = "删除列表模型")
    @OperLog(module = "列表模型", action = "删除列表模型")
    @SaCheckPermission("cmpt:lstab:delete")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable String id) {
        lstabService.delete(id);
        return R.ok(null);
    }

    @Operation(summary = "运行时：按 listCode 读取列表完整渲染配置")
    @GetMapping("/runtime/config/{listCode}")
    public R<LsTabRuntimeService.RuntimeConfig> runtimeConfig(@PathVariable String listCode) {
        return R.ok(runtimeService.getRuntimeConfig(listCode));
    }

    @Operation(summary = "运行时：动态分页查询数据（含全量合计行）")
    @PostMapping("/runtime/data")
    public R<LsTabRuntimeService.RuntimeDataResult> runtimeData(@RequestBody LsTabRuntimeService.RuntimeQueryRequest req) {
        return R.ok(runtimeService.queryData(req));
    }

    @Operation(summary = "运行时：受控单表新增记录")
    @OperLog(module = "动态列表", action = "新增记录")
    @PostMapping("/runtime/save")
    public R<Map<String, Object>> runtimeSave(@RequestBody LsTabWriteService.RuntimeSaveRequest req) {
        return R.ok(writeService.createRow(req));
    }

    @Operation(summary = "运行时：受控单表修改记录")
    @OperLog(module = "动态列表", action = "修改记录")
    @PutMapping("/runtime/update")
    public R<Void> runtimeUpdate(@RequestBody LsTabWriteService.RuntimeUpdateRequest req) {
        writeService.updateRow(req);
        return R.ok(null);
    }

    @Operation(summary = "运行时：受控单表删除记录（支持批量）")
    @OperLog(module = "动态列表", action = "删除记录")
    @PostMapping("/runtime/delete")
    public R<Integer> runtimeDelete(@RequestBody LsTabWriteService.RuntimeDeleteRequest req) {
        return R.ok(writeService.deleteRows(req));
    }

    @Operation(summary = "运行时：按当前查询条件导出 Excel（默认 .xlsx，支持 format=csv）")
    @PostMapping("/runtime/export")
    public void runtimeExport(
            @RequestBody LsTabRuntimeService.RuntimeQueryRequest req,
            @RequestParam(defaultValue = "xlsx") String format,
            HttpServletResponse response
    ) throws IOException {
        if ("csv".equalsIgnoreCase(format)) {
            byte[] bytes = runtimeService.exportCsv(req);
            String filename = URLEncoder.encode((req.listCode() == null ? "export" : req.listCode().replace(':', '_')) + ".csv", StandardCharsets.UTF_8);
            response.setContentType("text/csv;charset=UTF-8");
            response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + filename);
            response.getOutputStream().write(bytes);
            response.getOutputStream().flush();
            return;
        }
        LsTabRuntimeService.ExcelExportPayload payload = runtimeService.exportExcel(req);
        String baseName = (payload.sheetName() == null || payload.sheetName().isBlank())
                ? (req.listCode() == null ? "export" : req.listCode().replace(':', '_'))
                : payload.sheetName().replaceAll("[\\\\/:*?\"<>|]", "_");
        SlimExcelUtil.writeResponse(response, baseName + ".xlsx", payload.bytes());
    }
}
