package com.slimadmin.framework.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * 启用异步任务支持（供操作日志、登录日志等异步事件落库使用）
 */
@Configuration
@EnableAsync
public class AsyncConfig {
}
