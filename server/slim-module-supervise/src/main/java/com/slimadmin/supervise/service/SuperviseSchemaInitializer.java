package com.slimadmin.supervise.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 数据监督中心幂等建表、历史四色分级迁移、演示采集源/规则及菜单权限初始化器
 */
@Component
@RequiredArgsConstructor
public class SuperviseSchemaInitializer {

    private final JdbcTemplate jdbcTemplate;

    public void ensureSchemaAndSeeds() {
        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS sup_cdc_source (
                    id                VARCHAR(32)  PRIMARY KEY,
                    source_code       VARCHAR(64)  NOT NULL,
                    source_name       VARCHAR(128) NOT NULL,
                    ds_id             VARCHAR(64)  NOT NULL DEFAULT 'DEFAULT',
                    db_type           VARCHAR(32)  NOT NULL DEFAULT 'POSTGRESQL',
                    schema_name       VARCHAR(128) DEFAULT 'slim_admin',
                    table_name        VARCHAR(128) NOT NULL,
                    pk_column         VARCHAR(64)  NOT NULL DEFAULT 'id',
                    capture_mode      VARCHAR(32)  NOT NULL DEFAULT 'PG_TRIGGER',
                    poll_interval_sec INTEGER      NOT NULL DEFAULT 5,
                    webhook_secret    VARCHAR(128) DEFAULT '',
                    enabled           BOOLEAN      NOT NULL DEFAULT FALSE,
                    run_status        VARCHAR(32)  NOT NULL DEFAULT 'STOPPED',
                    last_error        TEXT         DEFAULT '',
                    last_event_time   TIMESTAMP,
                    total_events      BIGINT       NOT NULL DEFAULT 0,
                    remark            VARCHAR(500) DEFAULT '',
                    create_by         VARCHAR(64),
                    update_by         VARCHAR(64),
                    create_time       TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
                    update_time       TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
                    deleted           SMALLINT     NOT NULL DEFAULT 0
                )
                """);
        jdbcTemplate.execute("CREATE UNIQUE INDEX IF NOT EXISTS uk_sup_cdc_source_code_active ON sup_cdc_source (source_code) WHERE deleted = 0");

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS sup_cdc_trigger_queue (
                    seq_id      BIGSERIAL    PRIMARY KEY,
                    source_id   VARCHAR(32)  NOT NULL,
                    schema_name VARCHAR(128) DEFAULT '',
                    table_name  VARCHAR(128) NOT NULL,
                    op_type     VARCHAR(16)  NOT NULL,
                    before_json TEXT,
                    after_json  TEXT,
                    event_time  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS sup_cdc_event (
                    id                 VARCHAR(32)  PRIMARY KEY,
                    source_id          VARCHAR(32)  NOT NULL,
                    source_code        VARCHAR(64)  NOT NULL,
                    table_name         VARCHAR(128) NOT NULL,
                    capture_mode       VARCHAR(32)  NOT NULL,
                    op_type            VARCHAR(16)  NOT NULL,
                    pk_value           VARCHAR(128) DEFAULT '',
                    before_json        TEXT         DEFAULT '{}',
                    after_json         TEXT         DEFAULT '{}',
                    changed_fields     TEXT         DEFAULT '[]',
                    diff_json          TEXT         DEFAULT '[]',
                    matched_rule_count INTEGER      NOT NULL DEFAULT 0,
                    event_time         TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_sup_cdc_event_src_time ON sup_cdc_event (source_id, event_time DESC)");
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_sup_cdc_event_time ON sup_cdc_event (event_time DESC)");

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS sup_rule (
                    id                 VARCHAR(32)  PRIMARY KEY,
                    rule_code          VARCHAR(64)  NOT NULL,
                    rule_name          VARCHAR(128) NOT NULL,
                    rule_type          VARCHAR(32)  NOT NULL DEFAULT 'CDC_CONDITION',
                    source_id          VARCHAR(32)  DEFAULT '',
                    ds_id              VARCHAR(64)  DEFAULT 'DEFAULT',
                    op_types           VARCHAR(64)  DEFAULT 'INSERT,UPDATE,DELETE',
                    config_json        TEXT         NOT NULL DEFAULT '{}',
                    severity           VARCHAR(16)  NOT NULL DEFAULT 'WARN',
                    silence_minutes    INTEGER      NOT NULL DEFAULT 5,
                    message_template   VARCHAR(500) DEFAULT '',
                    notify_in_app      BOOLEAN      NOT NULL DEFAULT TRUE,
                    notify_webhook_url VARCHAR(500) DEFAULT '',
                    cron_expression    VARCHAR(64)  DEFAULT '',
                    auto_resolve       BOOLEAN      NOT NULL DEFAULT FALSE,
                    resolve_expr       TEXT         DEFAULT '',
                    enabled            BOOLEAN      NOT NULL DEFAULT TRUE,
                    last_trigger_time  TIMESTAMP,
                    trigger_count      BIGINT       NOT NULL DEFAULT 0,
                    remark             VARCHAR(500) DEFAULT '',
                    create_by          VARCHAR(64),
                    update_by          VARCHAR(64),
                    create_time        TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
                    update_time        TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
                    deleted            SMALLINT     NOT NULL DEFAULT 0
                )
                """);
        jdbcTemplate.execute("CREATE UNIQUE INDEX IF NOT EXISTS uk_sup_rule_code_active ON sup_rule (rule_code) WHERE deleted = 0");
        jdbcTemplate.execute("ALTER TABLE sup_rule ADD COLUMN IF NOT EXISTS auto_resolve BOOLEAN NOT NULL DEFAULT FALSE");
        jdbcTemplate.execute("ALTER TABLE sup_rule ADD COLUMN IF NOT EXISTS resolve_expr TEXT DEFAULT ''");

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS sup_alert (
                    id              VARCHAR(32)  PRIMARY KEY,
                    rule_id         VARCHAR(32)  NOT NULL,
                    rule_code       VARCHAR(64)  NOT NULL,
                    rule_name       VARCHAR(128) NOT NULL,
                    source_code     VARCHAR(64)  DEFAULT '',
                    table_name      VARCHAR(128) DEFAULT '',
                    event_id        VARCHAR(32)  DEFAULT '',
                    op_type         VARCHAR(16)  DEFAULT '',
                    pk_value        VARCHAR(128) DEFAULT '',
                    severity        VARCHAR(16)  NOT NULL DEFAULT 'WARN',
                    title           VARCHAR(256) NOT NULL,
                    summary         VARCHAR(1000) DEFAULT '',
                    before_json     TEXT         DEFAULT '{}',
                    after_json      TEXT         DEFAULT '{}',
                    diff_json       TEXT         DEFAULT '[]',
                    hit_trace_json  TEXT         DEFAULT '[]',
                    status          VARCHAR(16)  NOT NULL DEFAULT 'OPEN',
                    handler_user_id VARCHAR(32)  DEFAULT '',
                    handler_name    VARCHAR(64)  DEFAULT '',
                    handle_note     VARCHAR(500) DEFAULT '',
                    handle_time     TIMESTAMP,
                    create_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_sup_alert_status_time ON sup_alert (status, create_time DESC)");
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_sup_alert_rule_time ON sup_alert (rule_id, create_time DESC)");

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS sup_whitelist (
                    id          VARCHAR(32)  PRIMARY KEY,
                    rule_id     VARCHAR(32)  NOT NULL,
                    pk_value    VARCHAR(128) NOT NULL,
                    reason      VARCHAR(300) DEFAULT '',
                    expire_time TIMESTAMP,
                    create_by   VARCHAR(64)  DEFAULT '',
                    create_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_sup_whitelist_rule_pk ON sup_whitelist (rule_id, pk_value)");

        jdbcTemplate.execute("""
                CREATE TABLE IF NOT EXISTS sup_alert_level (
                    id                      VARCHAR(32)  PRIMARY KEY,
                    level_code              VARCHAR(32)  NOT NULL,
                    level_name              VARCHAR(64)  NOT NULL,
                    color_hex               VARCHAR(16)  NOT NULL DEFAULT '#2563eb',
                    tag_type                VARCHAR(16)  NOT NULL DEFAULT 'primary',
                    sort_no                 INTEGER      NOT NULL DEFAULT 1,
                    default_silence_minutes INTEGER      NOT NULL DEFAULT 5,
                    sla_minutes             INTEGER      NOT NULL DEFAULT 240,
                    notify_in_app           BOOLEAN      NOT NULL DEFAULT TRUE,
                    notify_webhook_url      VARCHAR(500) DEFAULT '',
                    handler_role_ids        TEXT         DEFAULT '[]',
                    handler_user_ids        TEXT         DEFAULT '[]',
                    route_path              VARCHAR(128) DEFAULT '',
                    description             VARCHAR(500) DEFAULT '',
                    builtin                 BOOLEAN      NOT NULL DEFAULT FALSE,
                    enabled                 BOOLEAN      NOT NULL DEFAULT TRUE,
                    create_by               VARCHAR(64),
                    update_by               VARCHAR(64),
                    create_time             TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
                    update_time             TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
                    deleted                 SMALLINT     NOT NULL DEFAULT 0
                )
                """);
        jdbcTemplate.execute("CREATE UNIQUE INDEX IF NOT EXISTS uk_sup_alert_level_code_active ON sup_alert_level (level_code) WHERE deleted = 0");
        jdbcTemplate.execute("""
                INSERT INTO sup_alert_level (id, level_code, level_name, color_hex, tag_type, sort_no, default_silence_minutes, sla_minutes, notify_in_app, notify_webhook_url, handler_role_ids, handler_user_ids, route_path, description, builtin, enabled, create_by) VALUES
                ('sup_lvl_red',    'RED',    '红色预警', '#dc2626', 'danger',  1, 3,  60,   TRUE,  '', '[]', '[]', '/sup/alerts/RED',    '特大/严重风险，需最高优先级紧急响应与闭环处置', TRUE, TRUE, 'admin'),
                ('sup_lvl_orange', 'ORANGE', '橙色预警', '#ea580c', 'warning', 2, 5,  240,  TRUE,  '', '[]', '[]', '/sup/alerts/ORANGE', '高风险异常变动，需当日快速核查并反馈整改结果', TRUE, TRUE, 'admin'),
                ('sup_lvl_yellow', 'YELLOW', '黄色预警', '#ca8a04', 'warning', 3, 15, 1440, TRUE,  '', '[]', '[]', '/sup/alerts/YELLOW', '中风险常规预警，需在 24 小时内完成核验与处置', TRUE, TRUE, 'admin'),
                ('sup_lvl_blue',   'BLUE',   '蓝色预警', '#2563eb', 'primary', 4, 30, 4320, FALSE, '', '[]', '[]', '/sup/alerts/BLUE',   '低风险提示关注，可按周期批量复核归档',       TRUE, TRUE, 'admin')
                ON CONFLICT (id) DO NOTHING
                """);

        jdbcTemplate.execute("""
                INSERT INTO sup_cdc_source (id, source_code, source_name, ds_id, db_type, schema_name, table_name, pk_column, capture_mode, poll_interval_sec, webhook_secret, enabled, run_status, remark, create_by) VALUES
                ('sup_src_user',   'cdc_sys_user',   '用户档案实时监听', 'DEFAULT', 'POSTGRESQL', 'slim_admin', 'sys_user',   'id', 'PG_TRIGGER',       5, 'fa-cdc-user-demo',   FALSE, 'STOPPED', '基于触发器队列捕获用户表增删改及字段前后快照，开箱即用无需重启数据库', 'admin'),
                ('sup_src_config', 'cdc_sys_config', '系统参数跨库快照监听', 'DEFAULT', 'POSTGRESQL', 'slim_admin', 'sys_config', 'id', 'SNAPSHOT_POLLING', 5, 'fa-cdc-config-demo', FALSE, 'STOPPED', '基于跨库快照轮询对比捕获参数变动，支持任意只读关系型数据库', 'admin')
                ON CONFLICT (id) DO NOTHING
                """);

        jdbcTemplate.execute("""
                INSERT INTO sup_rule (id, rule_code, rule_name, rule_type, source_id, ds_id, op_types, config_json, severity, silence_minutes, message_template, notify_in_app, cron_expression, enabled, remark, create_by) VALUES
                ('sup_rule_1', 'rule_user_status_org', '用户停用或机构调动预警', 'CDC_CONDITION', 'sup_src_user', 'DEFAULT', 'UPDATE',
                 '{"logic":"OR","conditions":[{"field":"disabled","operator":"FROM_TO","fromValue":"false","value":"true"},{"field":"org_code","operator":"CHANGED","value":""}]}',
                 'ORANGE', 5, '账号 ${after.username}（${after.real_name}）发生敏感资料变动，涉及字段：${changedFields}', TRUE, '', TRUE, '监测账号被禁用或归属机构变更', 'admin'),
                ('sup_rule_2', 'rule_config_expr', '核心参数值篡改预警（表达式）', 'CDC_EXPR', 'sup_src_config', 'DEFAULT', 'UPDATE,DELETE',
                 '{"expression":"op == ''DELETE'' || (#changed(''config_value'') && after[''config_key''] != null)"}',
                 'RED', 3, '系统参数 ${after.config_key} 发生高敏变更（${op}），变更字段：${changedFields}', TRUE, '', TRUE, '安全沙箱表达式示例：监控参数值被修改或删除', 'admin'),
                ('sup_rule_3', 'rule_user_burst_mod', '短时高频批量删改用户预警（时间窗）', 'CDC_WINDOW', 'sup_src_user', 'DEFAULT', 'UPDATE,DELETE',
                 '{"windowSeconds":300,"thresholdCount":5,"groupByField":""}',
                 'RED', 10, '检测到 5 分钟内用户资料连续变更达到阈值，请关注是否存在批量误操作', TRUE, '', TRUE, '滑动时间窗 CEP 示例：防批量删改', 'admin'),
                ('sup_rule_4', 'rule_sql_login_fail', '近一小时高频登录失败巡检', 'SQL_SCHEDULE', '', 'DEFAULT', '',
                 '{"sql":"SELECT username, ip_addr, COUNT(1) AS fail_cnt FROM sys_login_log WHERE status = 0 AND login_time >= NOW() - INTERVAL ''1 hour'' GROUP BY username, ip_addr HAVING COUNT(1) >= 5","thresholdMode":"ROW_COUNT_GT","thresholdValue":0}',
                 'YELLOW', 15, '定时巡检发现近 1 小时存在高频登录失败异常账号，请核查安全日志', TRUE, '0 */15 * * * ?', FALSE, '定时只读 SQL 巡检示例（默认关闭，可手动立即巡检或按需开启）', 'admin')
                ON CONFLICT (id) DO NOTHING
                """);

        jdbcTemplate.execute("UPDATE sup_rule  SET severity = 'RED'    WHERE severity = 'CRITICAL'");
        jdbcTemplate.execute("UPDATE sup_rule  SET severity = 'ORANGE' WHERE severity = 'WARN'");
        jdbcTemplate.execute("UPDATE sup_rule  SET severity = 'BLUE'   WHERE severity = 'INFO'");
        jdbcTemplate.execute("UPDATE sup_alert SET severity = 'RED'    WHERE severity = 'CRITICAL'");
        jdbcTemplate.execute("UPDATE sup_alert SET severity = 'ORANGE' WHERE severity = 'WARN'");
        jdbcTemplate.execute("UPDATE sup_alert SET severity = 'BLUE'   WHERE severity = 'INFO'");

        jdbcTemplate.execute("DELETE FROM sys_role_menu WHERE menu_id = '7031' AND EXISTS (SELECT 1 FROM sys_menu WHERE id = '7031' AND perm_code = 'sup:cdc:edit')");
        jdbcTemplate.execute("DELETE FROM sys_menu WHERE id = '7031' AND perm_code = 'sup:cdc:edit'");
        jdbcTemplate.execute("DELETE FROM sys_role_menu WHERE menu_id IN (SELECT id FROM sys_menu WHERE parent_id = '1100' AND (id IN ('1104', '1105', '1106', '1107') OR path LIKE '/sup/alerts/%'))");
        jdbcTemplate.execute("DELETE FROM sys_menu WHERE parent_id = '1100' AND (id IN ('1104', '1105', '1106', '1107') OR path LIKE '/sup/alerts/%')");
        jdbcTemplate.execute("""
                INSERT INTO sys_menu (id, module_code, parent_id, menu_type, menu_name, path, icon, perm_code, sort_no, visible, disabled) VALUES
                ('1100',  'admin', '0',    'M', '数据监督',   '/sup',        'Aim',        '',                 6, TRUE, FALSE),
                ('1101',  'admin', '1100', 'C', '预警台账',   '/sup/center', 'Bell',       'sup:alert:list',   1, TRUE, FALSE),
                ('1108',  'admin', '1100', 'C', '报警等级',   '/sup/level',  'Flag',       'sup:level:list',   2, TRUE, FALSE),
                ('1102',  'admin', '1100', 'C', '监督规则',   '/sup/rule',   'SetUp',      'sup:rule:list',    3, TRUE, FALSE),
                ('1103',  'admin', '1100', 'C', 'CDC 采集源', '/sup/cdc',    'Connection', 'sup:cdc:list',     4, TRUE, FALSE),
                ('11011', 'admin', '1101', 'F', '预警处置',   '',            '',           'sup:alert:handle', 1, TRUE, FALSE),
                ('11081', 'admin', '1108', 'F', '等级管理',   '',            '',           'sup:level:edit',   1, TRUE, FALSE),
                ('11021', 'admin', '1102', 'F', '规则管理',   '',            '',           'sup:rule:edit',    1, TRUE, FALSE),
                ('11031', 'admin', '1103', 'F', '采集源管理', '',            '',           'sup:cdc:edit',     1, TRUE, FALSE)
                ON CONFLICT (id) DO NOTHING
                """);
        jdbcTemplate.execute("UPDATE sys_menu SET sort_no = 2 WHERE id = '1108'");
        jdbcTemplate.execute("UPDATE sys_menu SET sort_no = 3 WHERE id = '1102'");
        jdbcTemplate.execute("UPDATE sys_menu SET sort_no = 4 WHERE id = '1103'");
        jdbcTemplate.execute("""
                INSERT INTO sys_role_menu (role_id, menu_id)
                SELECT '1', id FROM sys_menu WHERE id IN ('1100', '1101', '1108', '1102', '1103', '11011', '11081', '11021', '11031')
                ON CONFLICT (role_id, menu_id) DO NOTHING
                """);
    }
}
