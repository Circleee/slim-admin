package com.slimadmin.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.slimadmin.framework.excel.ExcelImportResult;
import com.slimadmin.framework.excel.SlimExcelUtil;
import com.slimadmin.framework.log.OperLog;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.framework.web.R;
import com.slimadmin.system.service.SysOrgService;
import com.slimadmin.system.service.SysOrgService.AreaNode;
import com.slimadmin.system.service.SysOrgService.ExportFile;
import com.slimadmin.system.service.SysOrgService.OrgRecord;
import com.slimadmin.system.service.SysOrgService.OrgSaveRequest;
import com.slimadmin.system.service.SysOrgService.OrgTreeNode;
import com.slimadmin.system.service.SysOrgService.OrgUserStat;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;

/**
 * 行政区划树 + 组织机构管理接口
 */
@Tag(name = "行政区划与机构管理")
@RestController
@RequestMapping("/sys")
@RequiredArgsConstructor
public class SysOrgController {

    private final SysOrgService orgService;

    @Operation(summary = "查询组织机构树（供数据权限与上级机构选择使用）")
    @GetMapping("/org/tree")
    public R<List<OrgTreeNode>> queryOrgTree() {
        return R.ok(orgService.queryOrgTree());
    }

    @Operation(summary = "查询各机构人员数量分布（供首页系统概况展示）")
    @GetMapping("/org/user-stats")
    public R<List<OrgUserStat>> queryOrgUserStats(@RequestParam(defaultValue = "10") int limit) {
        return R.ok(orgService.queryOrgUserStats(limit));
    }

    @Operation(summary = "查询行政区划树（真实统计各区机构数量）")
    @GetMapping("/area/query-area-tree")
    public R<List<AreaNode>> queryAreaTree() {
        return R.ok(orgService.queryAreaTree());
    }

    @Operation(summary = "分页查询组织机构列表（受数据权限约束）")
    @SaCheckPermission("sys:org:list")
    @GetMapping("/org/page")
    public R<PageResult<OrgRecord>> pageOrgs(
            @RequestParam(required = false) String areaCode,
            @RequestParam(required = false) String orgCode,
            @RequestParam(required = false) String orgName,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(orgService.pageOrgs(areaCode, orgCode, orgName, pageNum, pageSize));
    }

    @Operation(summary = "新增组织机构")
    @SaCheckPermission("sys:org:add")
    @OperLog(module = "机构管理", action = "新增机构")
    @PostMapping("/org/save")
    public R<OrgRecord> saveOrg(@Valid @RequestBody OrgSaveRequest req) {
        return R.ok("新增机构成功", orgService.saveOrg(req));
    }

    @Operation(summary = "更新组织机构")
    @SaCheckPermission("sys:org:edit")
    @OperLog(module = "机构管理", action = "编辑机构")
    @PutMapping("/org/update")
    public R<OrgRecord> updateOrg(@Valid @RequestBody OrgSaveRequest req) {
        return R.ok("修改机构成功", orgService.updateOrg(req));
    }

    @Operation(summary = "删除组织机构（逻辑删除）")
    @SaCheckPermission("sys:org:delete")
    @OperLog(module = "机构管理", action = "删除机构")
    @DeleteMapping("/org/{id}")
    public R<Void> deleteOrg(@PathVariable String id) {
        orgService.deleteOrg(id);
        return R.ok("删除成功", null);
    }

    @Operation(summary = "导出组织机构列表（Excel .xlsx，受数据权限约束）")
    @SaCheckPermission("sys:org:list")
    @OperLog(module = "机构管理", action = "导出机构")
    @GetMapping("/org/export")
    public void exportOrgs(
            @RequestParam(required = false) String areaCode,
            @RequestParam(required = false) String orgCode,
            @RequestParam(required = false) String orgName,
            HttpServletResponse response
    ) throws IOException {
        ExportFile file = orgService.exportOrgs(areaCode, orgCode, orgName);
        SlimExcelUtil.writeResponse(response, file.filename(), file.bytes());
    }

    @Operation(summary = "下载组织机构批量导入模板（Excel .xlsx）")
    @SaCheckPermission("sys:org:add")
    @GetMapping("/org/import-template")
    public void downloadOrgImportTemplate(HttpServletResponse response) throws IOException {
        ExportFile file = orgService.buildImportTemplate();
        SlimExcelUtil.writeResponse(response, file.filename(), file.bytes());
    }

    @Operation(summary = "批量导入组织机构（Excel .xlsx / .xls）")
    @SaCheckPermission("sys:org:add")
    @OperLog(module = "机构管理", action = "批量导入机构")
    @PostMapping("/org/import")
    public R<ExcelImportResult> importOrgs(
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "false") boolean updateExisting
    ) throws IOException {
        return R.ok(orgService.importOrgs(file, updateExisting));
    }
}
