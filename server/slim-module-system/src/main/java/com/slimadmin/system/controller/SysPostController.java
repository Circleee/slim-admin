package com.slimadmin.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import com.slimadmin.framework.log.OperLog;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.framework.web.R;
import com.slimadmin.system.service.SysPostService;
import com.slimadmin.system.service.SysPostService.PostOption;
import com.slimadmin.system.service.SysPostService.PostRecord;
import com.slimadmin.system.service.SysPostService.PostSaveRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 岗位管理控制器
 */
@Tag(name = "岗位管理")
@RestController
@RequestMapping("/sys/post")
@RequiredArgsConstructor
public class SysPostController {

    private final SysPostService postService;

    @Operation(summary = "分页查询岗位列表")
    @SaCheckPermission("sys:post:list")
    @GetMapping("/page")
    public R<PageResult<PostRecord>> page(
            @RequestParam(required = false) String postCode,
            @RequestParam(required = false) String postName,
            @RequestParam(required = false) Boolean disabled,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(postService.pagePosts(postCode, postName, disabled, pageNum, pageSize));
    }

    @Operation(summary = "查询全部岗位下拉选项")
    @SaCheckPermission(value = {"sys:post:list", "sys:user:list", "sys:user:add", "sys:user:edit"}, mode = SaMode.OR)
    @GetMapping("/options")
    public R<List<PostOption>> options() {
        return R.ok(postService.listOptions());
    }

    @Operation(summary = "新增岗位")
    @SaCheckPermission("sys:post:add")
    @OperLog(module = "岗位管理", action = "新增岗位")
    @PostMapping("/save")
    public R<PostRecord> save(@Valid @RequestBody PostSaveRequest req) {
        return R.ok("新增成功", postService.savePost(req));
    }

    @Operation(summary = "编辑岗位")
    @SaCheckPermission("sys:post:edit")
    @OperLog(module = "岗位管理", action = "编辑岗位")
    @PutMapping("/update")
    public R<PostRecord> update(@Valid @RequestBody PostSaveRequest req) {
        return R.ok("保存成功", postService.updatePost(req));
    }

    @Operation(summary = "删除岗位")
    @SaCheckPermission("sys:post:delete")
    @OperLog(module = "岗位管理", action = "删除岗位")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable String id) {
        postService.deletePost(id);
        return R.ok("删除成功", null);
    }
}
