package com.slimadmin.app.demo.controller;

import cn.dev33.satoken.stp.StpUtil;
import com.slimadmin.app.demo.DemoAppDescriptor;
import com.slimadmin.framework.context.AppContextHolder;
import com.slimadmin.framework.web.R;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 示例业务应用接口：演示单端口（2929）下按 /app/{appCode} 前缀路由隔离、自动上下文识别与统一 Sa-Token 鉴权。
 */
@Tag(name = "示例业务应用（slim-app-demo）")
@RestController
@RequestMapping("/app/demo")
@RequiredArgsConstructor
public class DemoAppController {

    private final DemoAppDescriptor descriptor;
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public record AppPingVO(
            String appCode,
            String appName,
            String contextAppCode,
            String schemaName,
            String loginUserId,
            String serverTime
    ) {}

    public record DemoNoticeVO(
            String id,
            String title,
            String category,
            String status,
            String publishTime
    ) {}

    @Operation(summary = "业务模块健康探针（校验上下文识别与统一登录态）")
    @GetMapping("/ping")
    public R<AppPingVO> ping() {
        return R.ok(new AppPingVO(
                descriptor.appCode(),
                descriptor.appName(),
                AppContextHolder.getAppCode(),
                descriptor.schemaName(),
                StpUtil.getLoginIdAsString(),
                LocalDateTime.now().format(DT_FMT)
        ));
    }

    @Operation(summary = "示例公告列表（演示业务接口开发范式）")
    @GetMapping("/notices")
    public R<List<DemoNoticeVO>> listNotices() {
        return R.ok(List.of(
                new DemoNoticeVO("n-1", "关于启用统一协同办公门户的通知", "企业公告", "PUBLISHED", "2026-12-01 09:00:00"),
                new DemoNoticeVO("n-2", "2026 年第四季度研发项目里程碑计划", "项目动态", "PUBLISHED", "2026-12-01 10:30:00")
        ));
    }
}
