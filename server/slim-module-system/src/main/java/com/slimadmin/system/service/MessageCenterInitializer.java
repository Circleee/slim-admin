package com.slimadmin.system.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 统一消息中心元数据与默认站内信通道自动初始化器（幂等）
 */
@Slf4j
@Component
@Order(15)
@RequiredArgsConstructor
public class MessageCenterInitializer implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        try {
            ensureSchemaAndSeeds();
        } catch (Exception e) {
            log.warn("初始化统一消息中心元数据跳过：{}", e.getMessage());
        }
    }

    public void ensureSchemaAndSeeds() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS sys_user_message (
                    id           VARCHAR(32)  PRIMARY KEY,
                    user_id      VARCHAR(32)  NOT NULL,
                    category     VARCHAR(32)  NOT NULL DEFAULT 'SYSTEM',
                    level        VARCHAR(16)  NOT NULL DEFAULT 'INFO',
                    title        VARCHAR(256) NOT NULL,
                    content      TEXT         DEFAULT '',
                    biz_type     VARCHAR(64)  DEFAULT '',
                    biz_id       VARCHAR(64)  DEFAULT '',
                    target_route VARCHAR(255) DEFAULT '',
                    sender_name  VARCHAR(64)  DEFAULT '系统消息',
                    is_read      BOOLEAN      NOT NULL DEFAULT FALSE,
                    read_time    TIMESTAMP,
                    create_time  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    deleted      SMALLINT     NOT NULL DEFAULT 0
                )
                """);
        jdbcTemplate.execute("""
                CREATE INDEX IF NOT EXISTS idx_sys_user_message_user_read
                    ON sys_user_message (user_id, is_read, create_time DESC)
                    WHERE deleted = 0
                """);
        jdbcTemplate.execute("""
                CREATE INDEX IF NOT EXISTS idx_sys_user_message_user_cat
                    ON sys_user_message (user_id, category, create_time DESC)
                    WHERE deleted = 0
                """);

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS sys_notify_channel (
                    id           VARCHAR(32)  PRIMARY KEY,
                    channel_code VARCHAR(64)  NOT NULL,
                    channel_name VARCHAR(128) NOT NULL,
                    channel_type VARCHAR(32)  NOT NULL DEFAULT 'IN_APP',
                    config_json  TEXT         DEFAULT '{}',
                    enabled      BOOLEAN      NOT NULL DEFAULT TRUE,
                    is_default   BOOLEAN      NOT NULL DEFAULT FALSE,
                    builtin      BOOLEAN      NOT NULL DEFAULT FALSE,
                    remark       VARCHAR(500) DEFAULT '',
                    create_by    VARCHAR(64),
                    update_by    VARCHAR(64),
                    create_time  TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
                    update_time  TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
                    deleted      SMALLINT     NOT NULL DEFAULT 0
                )
                """);
        jdbcTemplate.execute("""
                CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_notify_channel_code_active
                    ON sys_notify_channel (channel_code)
                    WHERE deleted = 0
                """);

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS sys_notify_log (
                    id                VARCHAR(32)  PRIMARY KEY,
                    channel_code      VARCHAR(64)  NOT NULL,
                    channel_name      VARCHAR(128) NOT NULL,
                    channel_type      VARCHAR(32)  NOT NULL DEFAULT 'IN_APP',
                    category          VARCHAR(32)  NOT NULL DEFAULT 'SYSTEM',
                    title             VARCHAR(256) NOT NULL,
                    recipient_count   INTEGER      NOT NULL DEFAULT 0,
                    recipient_summary VARCHAR(500) DEFAULT '',
                    biz_type          VARCHAR(64)  DEFAULT '',
                    biz_id            VARCHAR(64)  DEFAULT '',
                    status            VARCHAR(16)  NOT NULL DEFAULT 'SUCCESS',
                    error_msg         VARCHAR(500) DEFAULT '',
                    cost_ms           BIGINT       NOT NULL DEFAULT 0,
                    create_time       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);
        jdbcTemplate.execute("""
                CREATE INDEX IF NOT EXISTS idx_sys_notify_log_time
                    ON sys_notify_log (create_time DESC)
                """);
        jdbcTemplate.execute("""
                CREATE INDEX IF NOT EXISTS idx_sys_notify_log_channel_status
                    ON sys_notify_log (channel_code, status, create_time DESC)
                """);

        jdbcTemplate.execute("""
                INSERT INTO sys_notify_channel
                    (id, channel_code, channel_name, channel_type, config_json, enabled, is_default, builtin, remark, create_by)
                VALUES
                    ('ch_in_app_default', 'in_app_default', '系统站内信', 'IN_APP', '{}', TRUE, TRUE, TRUE,
                     '默认启用的站内消息通道，承接审批待办、预警提醒与系统公告推送', 'admin')
                ON CONFLICT (id) DO NOTHING
                """);

        jdbcTemplate.execute("""
                INSERT INTO sys_menu
                    (id, module_code, parent_id, menu_type, menu_name, path, icon, perm_code, sort_no, visible, disabled)
                VALUES
                    ('211',  'admin', '500', 'C', '我的消息', '/sys/message',        'Message',   'sys:message:view',          5, TRUE, FALSE),
                    ('212',  'admin', '500', 'C', '通知通道', '/sys/notify/channel', 'Promotion', 'sys:notify:channel:list',   6, TRUE, FALSE),
                    ('2121', 'admin', '212', 'F', '新增通道', '',                    '',          'sys:notify:channel:add',    1, TRUE, FALSE),
                    ('2122', 'admin', '212', 'F', '编辑通道', '',                    '',          'sys:notify:channel:edit',   2, TRUE, FALSE),
                    ('2123', 'admin', '212', 'F', '删除通道', '',                    '',          'sys:notify:channel:delete', 3, TRUE, FALSE),
                    ('2124', 'admin', '212', 'F', '通道测试', '',                    '',          'sys:notify:channel:test',   4, TRUE, FALSE),
                    ('213',  'admin', '500', 'C', '发送日志', '/sys/notify/log',     'Tickets',   'sys:notify:log:list',       7, TRUE, FALSE),
                    ('2131', 'admin', '213', 'F', '删除日志', '',                    '',          'sys:notify:log:delete',     1, TRUE, FALSE)
                ON CONFLICT (id) DO NOTHING
                """);

        jdbcTemplate.execute("""
                INSERT INTO sys_role_menu (role_id, menu_id)
                SELECT '1', id FROM sys_menu
                WHERE id IN ('211', '212', '2121', '2122', '2123', '2124', '213', '2131')
                ON CONFLICT (role_id, menu_id) DO NOTHING
                """);
    }
}
