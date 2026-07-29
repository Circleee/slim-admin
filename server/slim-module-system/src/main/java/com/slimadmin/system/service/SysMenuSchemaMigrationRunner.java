package com.slimadmin.system.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 菜单增强字段（iframe / 外链 / 缓存 / 标签页 / 高亮 / 动效等）幂等自迁移
 */
@Slf4j
@Component
@Order(4)
@RequiredArgsConstructor
public class SysMenuSchemaMigrationRunner implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        try {
            jdbcTemplate.execute("""
                    ALTER TABLE sys_menu
                        ADD COLUMN IF NOT EXISTS frame_src        VARCHAR(512) NOT NULL DEFAULT '',
                        ADD COLUMN IF NOT EXISTS frame_loading    BOOLEAN      NOT NULL DEFAULT TRUE,
                        ADD COLUMN IF NOT EXISTS keep_alive       BOOLEAN      NOT NULL DEFAULT TRUE,
                        ADD COLUMN IF NOT EXISTS hidden_tag       BOOLEAN      NOT NULL DEFAULT FALSE,
                        ADD COLUMN IF NOT EXISTS fixed_tag        BOOLEAN      NOT NULL DEFAULT FALSE,
                        ADD COLUMN IF NOT EXISTS active_path      VARCHAR(255) NOT NULL DEFAULT '',
                        ADD COLUMN IF NOT EXISTS show_parent      BOOLEAN      NOT NULL DEFAULT TRUE,
                        ADD COLUMN IF NOT EXISTS extra_icon       VARCHAR(64)  NOT NULL DEFAULT '',
                        ADD COLUMN IF NOT EXISTS redirect         VARCHAR(255) NOT NULL DEFAULT '',
                        ADD COLUMN IF NOT EXISTS enter_transition VARCHAR(64)  NOT NULL DEFAULT '',
                        ADD COLUMN IF NOT EXISTS leave_transition VARCHAR(64)  NOT NULL DEFAULT ''
                    """);
        } catch (Exception e) {
            log.warn("sys_menu 增强字段自迁移跳过：{}", e.getMessage());
        }
    }
}
