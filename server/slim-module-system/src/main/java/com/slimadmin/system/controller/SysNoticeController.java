package com.slimadmin.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.slimadmin.framework.log.OperLog;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.framework.web.R;
import com.slimadmin.system.service.SysNoticeService;
import com.slimadmin.system.service.SysNoticeService.MyNoticeInbox;
import com.slimadmin.system.service.SysNoticeService.NoticeRecord;
import com.slimadmin.system.service.SysNoticeService.NoticeSaveRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 通知公告与站内信控制器（后台管理发布 + 用户收件箱与已读回执）
 */
@Tag(name = "通知公告与站内信")
@RestController
@RequestMapping("/sys/notice")
@RequiredArgsConstructor
public class SysNoticeController {

    private final SysNoticeService noticeService;

    @Operation(summary = "分页查询通知公告（管理端）")
    @SaCheckPermission("sys:notice:list")
    @GetMapping("/page")
    public R<PageResult<NoticeRecord>> pageNotices(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String noticeType,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(noticeService.pageNotices(title, noticeType, status, pageNum, pageSize));
    }

    @Operation(summary = "新增通知公告")
    @SaCheckPermission("sys:notice:add")
    @OperLog(module = "通知公告", action = "新增公告")
    @PostMapping("/save")
    public R<NoticeRecord> saveNotice(@Valid @RequestBody NoticeSaveRequest req) {
        return R.ok("新增成功", noticeService.saveNotice(req));
    }

    @Operation(summary = "编辑通知公告")
    @SaCheckPermission("sys:notice:edit")
    @OperLog(module = "通知公告", action = "编辑公告")
    @PutMapping("/update")
    public R<NoticeRecord> updateNotice(@Valid @RequestBody NoticeSaveRequest req) {
        return R.ok("保存成功", noticeService.updateNotice(req));
    }

    @Operation(summary = "发布通知公告")
    @SaCheckPermission("sys:notice:publish")
    @OperLog(module = "通知公告", action = "发布公告")
    @PostMapping("/{id}/publish")
    public R<Void> publish(@PathVariable String id) {
        noticeService.publish(id);
        return R.ok("已发布", null);
    }

    @Operation(summary = "撤回通知公告")
    @SaCheckPermission("sys:notice:publish")
    @OperLog(module = "通知公告", action = "撤回公告")
    @PostMapping("/{id}/revoke")
    public R<Void> revoke(@PathVariable String id) {
        noticeService.revoke(id);
        return R.ok("已撤回", null);
    }

    @Operation(summary = "删除通知公告")
    @SaCheckPermission("sys:notice:delete")
    @OperLog(module = "通知公告", action = "删除公告")
    @DeleteMapping("/{id}")
    public R<Void> deleteNotice(@PathVariable String id) {
        noticeService.deleteNotice(id);
        return R.ok("删除成功", null);
    }

    @Operation(summary = "获取当前用户的站内通知与未读数量")
    @GetMapping("/my")
    public R<MyNoticeInbox> myNotices(@RequestParam(defaultValue = "20") int limit) {
        return R.ok(noticeService.myNotices(limit));
    }

    @Operation(summary = "标记单条通知已读")
    @PostMapping("/{id}/read")
    public R<Void> markRead(@PathVariable String id) {
        noticeService.markRead(id);
        return R.ok("已标记已读", null);
    }

    @Operation(summary = "全部标为已读")
    @PostMapping("/read-all")
    public R<Void> markAllRead() {
        noticeService.markAllRead();
        return R.ok("已全部标为已读", null);
    }
}
