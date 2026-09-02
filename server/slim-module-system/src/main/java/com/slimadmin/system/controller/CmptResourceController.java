package com.slimadmin.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.slimadmin.framework.log.OperLog;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.framework.web.R;
import com.slimadmin.system.service.CmptCodegenService;
import com.slimadmin.system.service.CmptCodegenService.CodegenOptions;
import com.slimadmin.system.service.CmptCodegenService.CodegenPreviewResult;
import com.slimadmin.system.service.CmptCodegenService.CodegenZipFile;
import com.slimadmin.system.service.CmptResourceService;
import com.slimadmin.system.service.CmptResourceService.DbTableItem;
import com.slimadmin.system.service.CmptResourceService.ImportTableRequest;
import com.slimadmin.system.service.CmptResourceService.ResourceDetail;
import com.slimadmin.system.service.CmptResourceService.ResourceFieldRecord;
import com.slimadmin.system.service.CmptResourceService.ResourceFieldSaveItem;
import com.slimadmin.system.service.CmptResourceService.ResourceRecord;
import com.slimadmin.system.service.CmptResourceService.ResourceUpdateRequest;
import com.slimadmin.system.service.CmptResourceService.SqlResourceSaveRequest;
import com.slimadmin.system.service.CmptResourceService.SqlTestRequest;
import com.slimadmin.system.service.CmptResourceService.SqlTestResult;
import com.slimadmin.system.service.CmptResourceService.SyncDiffPreview;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 资源管理 - 数据表管理（TABLE）与 SQL 查询脚本管理（SQL）统一接口
 */
@Tag(name = "数据资源管理")
@RestController
@RequestMapping("/cmpt/resource")
@RequiredArgsConstructor
public class CmptResourceController {

    private final CmptResourceService resourceService;
    private final CmptCodegenService codegenService;

    @Operation(summary = "分页查询数据资源（按 TABLE / SQL 筛选）")
    @SaCheckPermission("cmpt:res:list")
    @GetMapping("/page")
    public R<PageResult<ResourceRecord>> page(
            @RequestParam(required = false) String resType,
            @RequestParam(required = false) String dsId,
            @RequestParam(required = false) String resName,
            @RequestParam(required = false) String resCode,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(resourceService.page(resType, dsId, resName, resCode, pageNum, pageSize));
    }

    @Operation(summary = "查询全部资源下拉选项")
    @SaCheckPermission(value = {"cmpt:res:list", "cmpt:lstab:list", "cmpt:dialog:list"}, mode = SaMode.OR)
    @GetMapping("/options")
    public R<List<ResourceRecord>> options(@RequestParam(required = false) String resType) {
        return R.ok(resourceService.options(resType));
    }

    @Operation(summary = "查询资源详情及字段列表")
    @SaCheckPermission(value = {"cmpt:res:list", "cmpt:lstab:list", "cmpt:dialog:list"}, mode = SaMode.OR)
    @GetMapping("/{id}")
    public R<ResourceDetail> detail(@PathVariable String id) {
        return R.ok(resourceService.detail(id));
    }

    @Operation(summary = "浏览指定数据源的物理表与视图列表")
    @SaCheckPermission(value = {"cmpt:res:list", "sys:dict:add", "sys:dict:edit"}, mode = SaMode.OR)
    @GetMapping("/db-tables")
    public R<List<DbTableItem>> listDbTables(
            @RequestParam(defaultValue = "DEFAULT") String dsId,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "true") boolean includeViews
    ) {
        return R.ok(resourceService.listDbTables(dsId, keyword, includeViews));
    }

    @Operation(summary = "一键引用物理表并导入字段元数据")
    @OperLog(module = "数据表管理", action = "引用数据表")
    @SaCheckPermission("cmpt:res:add")
    @PostMapping("/import-table")
    public R<ResourceDetail> importTable(@Valid @RequestBody ImportTableRequest req) {
        return R.ok(resourceService.importTable(req));
    }

    @Operation(summary = "保存 SQL 查询脚本资源（新增或更新）")
    @OperLog(module = "SQL脚本管理", action = "保存SQL脚本")
    @SaCheckPermission(value = {"cmpt:res:add", "cmpt:res:edit"}, mode = SaMode.OR)
    @PostMapping("/save-sql")
    public R<ResourceDetail> saveSql(@Valid @RequestBody SqlResourceSaveRequest req) {
        return R.ok(resourceService.saveSql(req));
    }

    @Operation(summary = "编辑数据资源基础信息")
    @OperLog(module = "数据资源管理", action = "编辑资源")
    @SaCheckPermission("cmpt:res:edit")
    @PutMapping("/update")
    public R<ResourceRecord> update(@Valid @RequestBody ResourceUpdateRequest req) {
        return R.ok(resourceService.update(req));
    }

    @Operation(summary = "删除数据资源")
    @OperLog(module = "数据资源管理", action = "删除资源")
    @SaCheckPermission("cmpt:res:delete")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable String id) {
        resourceService.delete(id);
        return R.ok(null);
    }

    @Operation(summary = "查询资源字段元数据")
    @SaCheckPermission(value = {"cmpt:res:list", "cmpt:lstab:list", "cmpt:dialog:list"}, mode = SaMode.OR)
    @GetMapping("/{id}/fields")
    public R<List<ResourceFieldRecord>> getFields(@PathVariable String id) {
        return R.ok(resourceService.getFields(id));
    }

    @Operation(summary = "批量保存资源字段元数据")
    @OperLog(module = "数据资源管理", action = "保存字段元数据")
    @SaCheckPermission("cmpt:res:edit")
    @PutMapping("/{id}/fields")
    public R<List<ResourceFieldRecord>> saveFields(@PathVariable String id, @Valid @RequestBody List<ResourceFieldSaveItem> items) {
        return R.ok(resourceService.saveFields(id, items));
    }

    @Operation(summary = "预览物理表字段同步差异")
    @SaCheckPermission("cmpt:res:edit")
    @GetMapping("/{id}/sync-preview")
    public R<SyncDiffPreview> syncPreview(@PathVariable String id) {
        return R.ok(resourceService.syncPreview(id));
    }

    @Operation(summary = "执行物理表字段增量同步（保留已有中文名）")
    @OperLog(module = "数据表管理", action = "同步物理表字段")
    @SaCheckPermission("cmpt:res:edit")
    @PostMapping("/{id}/sync-fields")
    public R<List<ResourceFieldRecord>> syncFields(@PathVariable String id, @RequestParam(defaultValue = "false") boolean removeMissing) {
        return R.ok(resourceService.syncFields(id, removeMissing));
    }

    @Operation(summary = "测试 SQL 脚本并自动解析结果集字段")
    @OperLog(module = "SQL脚本管理", action = "测试SQL脚本")
    @SaCheckPermission(value = {"cmpt:res:add", "cmpt:res:edit"}, mode = SaMode.OR)
    @PostMapping("/test-sql")
    public R<SqlTestResult> testSql(@Valid @RequestBody SqlTestRequest req) {
        return R.ok(resourceService.testSql(req));
    }

    @Operation(summary = "基于数据表元数据预览生成代码（后端四层 + 前端 Vue + 菜单 SQL）")
    @SaCheckPermission("cmpt:res:list")
    @PostMapping("/{id}/codegen/preview")
    public R<CodegenPreviewResult> previewCodegen(
            @PathVariable String id,
            @RequestBody(required = false) CodegenOptions options
    ) {
        return R.ok(codegenService.preview(id, options));
    }

    @Operation(summary = "下载基于数据表元数据生成的完整代码 ZIP 包")
    @OperLog(module = "数据表管理", action = "下载生成代码")
    @SaCheckPermission("cmpt:res:list")
    @PostMapping("/{id}/codegen/zip")
    public ResponseEntity<byte[]> downloadCodegenZip(
            @PathVariable String id,
            @RequestBody(required = false) CodegenOptions options
    ) {
        CodegenZipFile zip = codegenService.buildZip(id, options);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
        headers.setContentDisposition(
                ContentDisposition.attachment().filename(zip.filename(), StandardCharsets.UTF_8).build()
        );
        return ResponseEntity.ok().headers(headers).body(zip.bytes());
    }
}
