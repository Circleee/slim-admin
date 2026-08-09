package com.slimadmin.system.controller;

import com.slimadmin.framework.web.PageResult;
import com.slimadmin.framework.web.R;
import com.slimadmin.system.service.SysUserMessageService;
import com.slimadmin.system.service.SysUserMessageService.MessageInboxSummary;
import com.slimadmin.system.service.SysUserMessageService.UserMessageRecord;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 个人站内信收件箱接口
 */
@Tag(name = "个人消息中心")
@RestController
@RequestMapping("/sys/message")
@RequiredArgsConstructor
public class SysUserMessageController {

    private final SysUserMessageService messageService;

    @Operation(summary = "查询当前用户未读统计与最近消息")
    @GetMapping("/summary")
    public R<MessageInboxSummary> summary(@RequestParam(defaultValue = "15") int limit) {
        return R.ok(messageService.getMySummary(limit));
    }

    @Operation(summary = "分页查询当前用户的站内消息")
    @GetMapping("/page")
    public R<PageResult<UserMessageRecord>> page(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String readStatus,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(messageService.pageMyMessages(category, readStatus, keyword, pageNum, pageSize));
    }

    @Operation(summary = "标记单条消息已读")
    @PostMapping("/{id}/read")
    public R<Void> readOne(@PathVariable String id) {
        messageService.markRead(id);
        return R.ok("已标记已读", null);
    }

    @Operation(summary = "批量标记消息已读")
    @PostMapping("/read-batch")
    public R<Void> readBatch(@RequestBody List<String> ids) {
        messageService.markBatchRead(ids);
        return R.ok("已标记已读", null);
    }

    @Operation(summary = "按分类或全部标记已读")
    @PostMapping("/read-all")
    public R<Void> readAll(@RequestParam(required = false) String category) {
        messageService.markAllRead(category);
        return R.ok("已全部标为已读", null);
    }

    @Operation(summary = "删除单条消息")
    @DeleteMapping("/{id}")
    public R<Void> removeOne(@PathVariable String id) {
        messageService.deleteMyMessage(id);
        return R.ok("删除成功", null);
    }

    @Operation(summary = "批量删除消息")
    @PostMapping("/delete-batch")
    public R<Void> removeBatch(@RequestBody List<String> ids) {
        messageService.deleteBatch(ids);
        return R.ok("删除成功", null);
    }

    @Operation(summary = "清空已读消息")
    @DeleteMapping("/clear-read")
    public R<Void> clearRead() {
        messageService.clearReadMessages();
        return R.ok("已清空已读消息", null);
    }
}
