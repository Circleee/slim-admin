package com.slimadmin;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * SlimAdmin 模块化单体统一启动入口
 */
@SpringBootApplication(scanBasePackages = "com.slimadmin")
public class SlimAdminApplication {

    public static void main(String[] args) {
        SpringApplication.run(SlimAdminApplication.class, args);
    }
}
