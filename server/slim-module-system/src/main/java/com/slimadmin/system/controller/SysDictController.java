package com.slimadmin.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.slimadmin.framework.log.OperLog;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.framework.web.R;
import com.slimadmin.system.service.SysDictService;
import com.slimadmin.system.service.SysDictService.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 数据字典管理（静态字典 + 树形字典 + 动态表字典 + 缓存联动）
 */
@Tag(name = "数据字典管理")
@RestController
@RequestMapping("/sys/dict")
@RequiredArgsConstructor
public class SysDictController {

    private final SysDictService dictService;

    @Operation(summary = "分页查询字典类型")
    @SaCheckPermission("sys:dict:list")
    @GetMapping("/type/page")
    public R<PageResult<DictTypeRecord>> pageTypes(
            @RequestParam(required = false) String dictName,
            @RequestParam(required = false) String dictType,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(dictService.pageTypes(dictName, dictType, pageNum, pageSize));
    }

    @Operation(summary = "新增字典类型")
    @SaCheckPermission("sys:dict:add")
    @OperLog(module = "字典管理", action = "新增字典类型")
    @PostMapping("/type/save")
    public R<DictTypeRecord> saveType(@Valid @RequestBody DictTypeSaveRequest req) {
        return R.ok("新增成功", dictService.saveType(req));
    }

    @Operation(summary = "编辑字典类型")
    @SaCheckPermission("sys:dict:edit")
    @OperLog(module = "字典管理", action = "编辑字典类型")
    @PutMapping("/type/update")
    public R<DictTypeRecord> updateType(@Valid @RequestBody DictTypeSaveRequest req) {
        return R.ok("保存成功", dictService.updateType(req));
    }

    @Operation(summary = "查询指定物理表的列名（用于动态表字典配置）")
    @SaCheckPermission("sys:dict:list")
    @GetMapping("/table-columns")
    public R<List<String>> listTableColumns(
            @RequestParam(defaultValue = "DEFAULT") String dsId,
            @RequestParam String tableName
    ) {
        return R.ok(dictService.listTableColumns(dsId, tableName));
    }

    @Operation(summary = "删除字典类型")
    @SaCheckPermission("sys:dict:delete")
    @OperLog(module = "字典管理", action = "删除字典类型")
    @DeleteMapping("/type/{id}")
    public R<Void> deleteType(@PathVariable String id) {
        dictService.deleteType(id);
        return R.ok("删除成功", null);
    }

    @Operation(summary = "查询指定字典类型下的全部字典项（静态项或动态表实时预览）")
    @SaCheckPermission("sys:dict:list")
    @GetMapping("/data/list")
    public R<List<DictDataRecord>> listData(@RequestParam String dictType) {
        return R.ok(dictService.listData(dictType));
    }

    @Operation(summary = "按字典类型获取启用的字典项（带缓存，登录态通用）")
    @GetMapping("/data/by-type/{dictType}")
    public R<List<DictDataRecord>> getByType(@PathVariable String dictType) {
        return R.ok(dictService.getByType(dictType));
    }

    @Operation(summary = "新增字典项")
    @SaCheckPermission("sys:dict:add")
    @OperLog(module = "字典管理", action = "新增字典项")
    @PostMapping("/data/save")
    public R<DictDataRecord> saveData(@Valid @RequestBody DictDataSaveRequest req) {
        return R.ok("新增成功", dictService.saveData(req));
    }

    @Operation(summary = "编辑字典项")
    @SaCheckPermission("sys:dict:edit")
    @OperLog(module = "字典管理", action = "编辑字典项")
    @PutMapping("/data/update")
    public R<DictDataRecord> updateData(@Valid @RequestBody DictDataSaveRequest req) {
        return R.ok("保存成功", dictService.updateData(req));
    }

    @Operation(summary = "删除字典项")
    @SaCheckPermission("sys:dict:delete")
    @OperLog(module = "字典管理", action = "删除字典项")
    @DeleteMapping("/data/{id}")
    public R<Void> deleteData(@PathVariable String id) {
        dictService.deleteData(id);
        return R.ok("删除成功", null);
    }

    @Operation(summary = "刷新字典缓存")
    @SaCheckPermission("sys:dict:edit")
    @PostMapping("/refresh-cache")
    public R<Void> refreshCache() {
        dictService.refreshCache();
        return R.ok("字典缓存已刷新", null);
    }
}
