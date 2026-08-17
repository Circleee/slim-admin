-- ============================================================================
-- SlimAdmin 服务监控与轻量定时任务初始化脚本（幂等，可重复执行）
-- ============================================================================

SET search_path TO slim_admin;

-- 1. 定时任务定义表
CREATE TABLE IF NOT EXISTS slim_admin.sys_job (
    id              VARCHAR(32)  PRIMARY KEY,
    job_name        VARCHAR(128) NOT NULL,
    job_group       VARCHAR(64)  NOT NULL DEFAULT 'DEFAULT',
    handler_code    VARCHAR(128) NOT NULL,
    cron_expression VARCHAR(64)  NOT NULL,
    job_param       TEXT         DEFAULT '',
    concurrent      BOOLEAN      NOT NULL DEFAULT FALSE,
    enabled         BOOLEAN      NOT NULL DEFAULT FALSE,
    last_run_time   TIMESTAMP,
    last_run_status SMALLINT,
    remark          VARCHAR(500) DEFAULT '',
    create_by       VARCHAR(64),
    update_by       VARCHAR(64),
    create_time     TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
    update_time     TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT     NOT NULL DEFAULT 0
);

-- 2. 定时任务执行日志表
CREATE TABLE IF NOT EXISTS slim_admin.sys_job_log (
    id           VARCHAR(32)  PRIMARY KEY,
    job_id       VARCHAR(32)  NOT NULL,
    job_name     VARCHAR(128) NOT NULL,
    handler_code VARCHAR(128) NOT NULL,
    job_param    TEXT         DEFAULT '',
    trigger_type VARCHAR(16)  NOT NULL DEFAULT 'AUTO',
    status       SMALLINT     NOT NULL DEFAULT 1,
    cost_ms      BIGINT       NOT NULL DEFAULT 0,
    message      VARCHAR(512) DEFAULT '',
    error_detail TEXT         DEFAULT '',
    start_time   TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
    end_time     TIMESTAMP    DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_sys_job_log_job
    ON slim_admin.sys_job_log (job_id, start_time DESC);

-- 3. 预置 3 条常用运维清理任务（默认暂停，按需在界面一键开启）
INSERT INTO slim_admin.sys_job (id, job_name, job_group, handler_code, cron_expression, job_param, concurrent, enabled, remark, create_by) VALUES
('job1001', '定时清理过期操作日志', 'SYSTEM', 'cleanOperLogJob',    '0 0 2 * * ?',  '{"retainDays": 90}',                    FALSE, FALSE, '每日凌晨 2 点自动清理 90 天前的操作审计日志', 'admin'),
('job1002', '定时清理过期登录日志', 'SYSTEM', 'cleanLoginLogJob',   '0 15 2 * * ?', '{"retainDays": 90}',                    FALSE, FALSE, '每日凌晨 2:15 自动清理 90 天前的登录审计日志', 'admin'),
('job1003', '定时清理过期临时文件', 'SYSTEM', 'cleanOrphanFileJob', '0 30 3 * * ?', '{"category": "temp", "retainDays": 7}', FALSE, FALSE, '每日凌晨 3:30 清理 temp 分类下超过 7 天的临时附件', 'admin')
ON CONFLICT (id) DO NOTHING;

-- 4. 新增「服务监控」「定时任务」菜单及超级管理员默认授权
INSERT INTO slim_admin.sys_menu (id, module_code, parent_id, menu_type, menu_name, path, icon, perm_code, sort_no, visible, disabled) VALUES
('404',  'admin', '400', 'C', '服务监控', '/log/monitor', 'Cpu',   'sys:monitor:view', 4, TRUE, FALSE),
('210',  'admin', '500', 'C', '定时任务', '/sys/job',     'Timer', 'sys:job:list',     4, TRUE, FALSE),
('2101', 'admin', '210', 'F', '任务新增', '',             '',      'sys:job:add',      1, TRUE, FALSE),
('2102', 'admin', '210', 'F', '任务编辑', '',             '',      'sys:job:edit',     2, TRUE, FALSE),
('2103', 'admin', '210', 'F', '任务删除', '',             '',      'sys:job:delete',   3, TRUE, FALSE),
('2104', 'admin', '210', 'F', '立即执行', '',             '',      'sys:job:run',      4, TRUE, FALSE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO slim_admin.sys_role_menu (role_id, menu_id)
SELECT '1', id FROM slim_admin.sys_menu WHERE id IN ('404', '210', '2101', '2102', '2103', '2104')
ON CONFLICT (role_id, menu_id) DO NOTHING;
