package com.slimadmin.system.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 低代码列表（ls-tab）增量列幂等自迁移（兼容老库直接启动无需手工补跑 DDL）
 */
@Slf4j
@Component
@Order(5)
@RequiredArgsConstructor
public class LsTabSchemaMigrationRunner implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        try {
            jdbcTemplate.execute("""
                    ALTER TABLE cmpt_lstab
                        ADD COLUMN IF NOT EXISTS allow_write  BOOLEAN NOT NULL DEFAULT FALSE,
                        ADD COLUMN IF NOT EXISTS show_summary BOOLEAN NOT NULL DEFAULT FALSE
                    """);
            jdbcTemplate.execute("""
                    ALTER TABLE cmpt_lstab_field
                        ADD COLUMN IF NOT EXISTS summary_type      VARCHAR(16) NOT NULL DEFAULT '',
                        ADD COLUMN IF NOT EXISTS detail_visible    BOOLEAN     NOT NULL DEFAULT TRUE,
                        ADD COLUMN IF NOT EXISTS form_visible      BOOLEAN     NOT NULL DEFAULT FALSE,
                        ADD COLUMN IF NOT EXISTS form_required     BOOLEAN     NOT NULL DEFAULT FALSE,
                        ADD COLUMN IF NOT EXISTS form_readonly     BOOLEAN     NOT NULL DEFAULT FALSE,
                        ADD COLUMN IF NOT EXISTS form_control_type VARCHAR(32) NOT NULL DEFAULT 'INPUT'
                    """);
        } catch (Exception e) {
            log.warn("ls-tab 增量列自迁移跳过：{}", e.getMessage());
        }
    }
}
