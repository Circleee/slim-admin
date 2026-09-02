package com.slimadmin.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.slimadmin.framework.log.OperLog;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.framework.web.R;
import com.slimadmin.system.service.CmptDatasourceService;
import com.slimadmin.system.service.CmptDatasourceService.DatasourceOption;
import com.slimadmin.system.service.CmptDatasourceService.DatasourceRecord;
import com.slimadmin.system.service.CmptDatasourceService.DatasourceSaveRequest;
import com.slimadmin.system.service.CmptDatasourceService.DatasourceTestRequest;
import com.slimadmin.system.service.DynamicDataSourceManager;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 资源管理 - 数据源管理（支持内置主库 + 多外部 PostgreSQL / MySQL 连接）
 */
@Tag(name = "数据源管理")
@RestController
@RequestMapping("/cmpt/datasource")
@RequiredArgsConstructor
public class CmptDatasourceController {

    private final CmptDatasourceService datasourceService;

    @Operation(summary = "分页查询数据源")
    @SaCheckPermission("cmpt:ds:list")
    @GetMapping("/page")
    public R<PageResult<DatasourceRecord>> page(
            @RequestParam(required = false) String dsName,
            @RequestParam(required = false) String dbType,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(datasourceService.page(dsName, dbType, pageNum, pageSize));
    }

    @Operation(summary = "查询可用数据源下拉列表")
    @SaCheckPermission(value = {"cmpt:ds:list", "cmpt:res:list", "sys:dict:list", "sys:dict:add", "sys:dict:edit"}, mode = SaMode.OR)
    @GetMapping("/options")
    public R<List<DatasourceOption>> options() {
        return R.ok(datasourceService.options());
    }

    @Operation(summary = "新增数据源")
    @OperLog(module = "数据源管理", action = "新增数据源")
    @SaCheckPermission("cmpt:ds:add")
    @PostMapping("/save")
    public R<DatasourceRecord> save(@Valid @RequestBody DatasourceSaveRequest req) {
        return R.ok(datasourceService.save(req));
    }

    @Operation(summary = "更新数据源")
    @OperLog(module = "数据源管理", action = "编辑数据源")
    @SaCheckPermission("cmpt:ds:edit")
    @PutMapping("/update")
    public R<DatasourceRecord> update(@Valid @RequestBody DatasourceSaveRequest req) {
        return R.ok(datasourceService.update(req));
    }

    @Operation(summary = "删除数据源")
    @OperLog(module = "数据源管理", action = "删除数据源")
    @SaCheckPermission("cmpt:ds:delete")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable String id) {
        datasourceService.delete(id);
        return R.ok(null);
    }

    @Operation(summary = "测试数据库连接")
    @SaCheckPermission(value = {"cmpt:ds:add", "cmpt:ds:edit"}, mode = SaMode.OR)
    @PostMapping("/test")
    public R<DynamicDataSourceManager.ConnectionTestResult> test(@RequestBody DatasourceTestRequest req) {
        return R.ok(datasourceService.testConnection(req));
    }
}
