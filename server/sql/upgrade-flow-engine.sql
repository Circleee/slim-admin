-- ============================================================================
-- SlimAdmin 审批引擎初始化脚本（Warm-Flow 1.8.9 内核 8 表 + SlimAdmin 业务扩展 4 表）
-- 执行环境：PostgreSQL (slim_admin Schema)
-- ============================================================================

SET search_path TO slim_admin;

-- ----------------------------------------------------------------------------
-- 1. Warm-Flow 1.8.9 内核表（PostgreSQL 版）
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS flow_definition (
    id              BIGINT       NOT NULL,
    flow_code       VARCHAR(40)  NOT NULL,
    flow_name       VARCHAR(100) NOT NULL,
    model_value     VARCHAR(40)  NOT NULL DEFAULT 'CLASSICS',
    category        VARCHAR(100),
    version         VARCHAR(20)  NOT NULL,
    is_publish      SMALLINT     NOT NULL DEFAULT 0,
    form_custom     CHAR(1)      DEFAULT 'N',
    form_path       VARCHAR(100),
    activity_status SMALLINT     NOT NULL DEFAULT 1,
    listener_type   VARCHAR(100),
    listener_path   VARCHAR(400),
    ext             VARCHAR(500),
    create_time     TIMESTAMP,
    create_by       VARCHAR(64)  DEFAULT '',
    update_time     TIMESTAMP,
    update_by       VARCHAR(64)  DEFAULT '',
    del_flag        CHAR(1)      DEFAULT '0',
    tenant_id       VARCHAR(40),
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS flow_node (
    id              BIGINT       NOT NULL,
    node_type       SMALLINT     NOT NULL,
    definition_id   BIGINT       NOT NULL,
    node_code       VARCHAR(100) NOT NULL,
    node_name       VARCHAR(100),
    permission_flag VARCHAR(200),
    node_ratio      VARCHAR(200),
    coordinate      VARCHAR(100),
    any_node_skip   VARCHAR(100),
    listener_type   VARCHAR(100),
    listener_path   VARCHAR(400),
    form_custom     CHAR(1)      DEFAULT 'N',
    form_path       VARCHAR(100),
    version         VARCHAR(20)  NOT NULL,
    create_time     TIMESTAMP,
    create_by       VARCHAR(64)  DEFAULT '',
    update_time     TIMESTAMP,
    update_by       VARCHAR(64)  DEFAULT '',
    ext             TEXT,
    del_flag        CHAR(1)      DEFAULT '0',
    tenant_id       VARCHAR(40),
    PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_wf_node_def ON flow_node (definition_id);

CREATE TABLE IF NOT EXISTS flow_skip (
    id              BIGINT       NOT NULL,
    definition_id   BIGINT       NOT NULL,
    now_node_code   VARCHAR(100) NOT NULL,
    now_node_type   SMALLINT,
    next_node_code  VARCHAR(100) NOT NULL,
    next_node_type  SMALLINT,
    skip_name       VARCHAR(100),
    skip_type       VARCHAR(40),
    skip_condition  VARCHAR(200),
    coordinate      VARCHAR(100),
    create_time     TIMESTAMP,
    create_by       VARCHAR(64)  DEFAULT '',
    update_time     TIMESTAMP,
    update_by       VARCHAR(64)  DEFAULT '',
    del_flag        CHAR(1)      DEFAULT '0',
    tenant_id       VARCHAR(40),
    PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_wf_skip_def ON flow_skip (definition_id);

CREATE TABLE IF NOT EXISTS flow_instance (
    id              BIGINT       NOT NULL,
    definition_id   BIGINT       NOT NULL,
    business_id     VARCHAR(64)  NOT NULL,
    node_type       SMALLINT     NOT NULL,
    node_code       VARCHAR(100) NOT NULL,
    node_name       VARCHAR(100),
    variable        TEXT,
    flow_status     VARCHAR(20)  NOT NULL,
    activity_status SMALLINT     NOT NULL DEFAULT 1,
    def_json        TEXT,
    create_time     TIMESTAMP,
    create_by       VARCHAR(64)  DEFAULT '',
    update_time     TIMESTAMP,
    update_by       VARCHAR(64)  DEFAULT '',
    ext             VARCHAR(500),
    del_flag        CHAR(1)      DEFAULT '0',
    tenant_id       VARCHAR(40),
    PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_wf_ins_def ON flow_instance (definition_id);
CREATE INDEX IF NOT EXISTS idx_wf_ins_biz ON flow_instance (business_id);

CREATE TABLE IF NOT EXISTS flow_task (
    id              BIGINT       NOT NULL,
    node_code       VARCHAR(100) NOT NULL,
    node_name       VARCHAR(100),
    node_type       SMALLINT     NOT NULL,
    definition_id   BIGINT       NOT NULL,
    instance_id     BIGINT       NOT NULL,
    flow_status     VARCHAR(20)  NOT NULL,
    form_custom     CHAR(1)      DEFAULT 'N',
    form_path       VARCHAR(100),
    create_time     TIMESTAMP,
    create_by       VARCHAR(64)  DEFAULT '',
    update_time     TIMESTAMP,
    update_by       VARCHAR(64)  DEFAULT '',
    del_flag        CHAR(1)      DEFAULT '0',
    tenant_id       VARCHAR(40),
    PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_wf_task_ins ON flow_task (instance_id);

CREATE TABLE IF NOT EXISTS flow_his_task (
    id               BIGINT       NOT NULL,
    node_code        VARCHAR(100),
    node_name        VARCHAR(100),
    node_type        SMALLINT,
    target_node_code VARCHAR(200),
    target_node_name VARCHAR(200),
    approver         VARCHAR(64),
    cooperate_type   SMALLINT     NOT NULL DEFAULT 0,
    collaborator     VARCHAR(500),
    skip_type        VARCHAR(10),
    flow_status      VARCHAR(20)  NOT NULL,
    form_custom      CHAR(1)      DEFAULT 'N',
    form_path        VARCHAR(100),
    message          VARCHAR(500),
    variable         TEXT,
    ext              TEXT,
    create_time      TIMESTAMP,
    update_time      TIMESTAMP,
    del_flag         CHAR(1)      DEFAULT '0',
    tenant_id        VARCHAR(40),
    definition_id    BIGINT       NOT NULL,
    instance_id      BIGINT       NOT NULL,
    task_id          BIGINT       NOT NULL,
    PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_wf_his_ins ON flow_his_task (instance_id);
CREATE INDEX IF NOT EXISTS idx_wf_his_approver ON flow_his_task (approver);

CREATE TABLE IF NOT EXISTS flow_user (
    id           BIGINT      NOT NULL,
    type         CHAR(1)     NOT NULL,
    processed_by VARCHAR(80),
    associated   BIGINT      NOT NULL,
    create_time  TIMESTAMP,
    create_by    VARCHAR(80),
    update_time  TIMESTAMP,
    update_by    VARCHAR(80),
    del_flag     CHAR(1)     DEFAULT '0',
    tenant_id    VARCHAR(40),
    PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_wf_user_assoc ON flow_user (associated);
CREATE INDEX IF NOT EXISTS idx_wf_user_proc ON flow_user (processed_by);

CREATE TABLE IF NOT EXISTS flow_form (
    id           BIGINT       NOT NULL,
    form_code    VARCHAR(40)  NOT NULL,
    form_name    VARCHAR(100) NOT NULL,
    version      VARCHAR(20)  NOT NULL,
    is_publish   SMALLINT     NOT NULL DEFAULT 0,
    form_type    SMALLINT     DEFAULT 0,
    form_path    VARCHAR(100),
    form_content TEXT,
    ext          TEXT,
    create_time  TIMESTAMP,
    create_by    VARCHAR(64)  DEFAULT '',
    update_time  TIMESTAMP,
    update_by    VARCHAR(64)  DEFAULT '',
    del_flag     CHAR(1)      DEFAULT '0',
    tenant_id    VARCHAR(40),
    PRIMARY KEY (id)
);

-- ----------------------------------------------------------------------------
-- 2. SlimAdmin 审批业务扩展表（4 张）
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS fa_flow_category (
    id          VARCHAR(32)  PRIMARY KEY,
    cat_code    VARCHAR(64)  NOT NULL UNIQUE,
    cat_name    VARCHAR(64)  NOT NULL,
    icon        VARCHAR(64)  NOT NULL DEFAULT 'Folder',
    sort_no     INT          NOT NULL DEFAULT 10,
    disabled    BOOLEAN      NOT NULL DEFAULT FALSE,
    create_by   VARCHAR(64)  DEFAULT '',
    update_by   VARCHAR(64)  DEFAULT '',
    create_time TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
    deleted     SMALLINT     NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS fa_flow_def_ext (
    id                 VARCHAR(32)  PRIMARY KEY,
    def_id             BIGINT       NOT NULL UNIQUE,
    flow_code          VARCHAR(64)  NOT NULL,
    flow_name          VARCHAR(128) NOT NULL,
    cat_id             VARCHAR(32)  DEFAULT '',
    app_id             VARCHAR(32)  DEFAULT '',
    icon               VARCHAR(64)  DEFAULT 'Stamp',
    theme_color        VARCHAR(32)  DEFAULT '#165DFF',
    title_tmpl         VARCHAR(256) DEFAULT '{starterName}发起的{flowName}',
    biz_type           VARCHAR(32)  NOT NULL DEFAULT 'SUMMARY',
    biz_ref            VARCHAR(256) DEFAULT '',
    var_schema_json    TEXT         DEFAULT '[]',
    ui_json            TEXT         DEFAULT '{}',
    node_ext_json      TEXT         DEFAULT '{}',
    edge_cond_json     TEXT         DEFAULT '{}',
    starter_scope_json TEXT         DEFAULT '{"type":"ALL"}',
    remark             VARCHAR(500) DEFAULT '',
    create_by          VARCHAR(64)  DEFAULT '',
    update_by          VARCHAR(64)  DEFAULT '',
    create_time        TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
    update_time        TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
    deleted            SMALLINT     NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_fa_def_ext_code ON fa_flow_def_ext (flow_code);

CREATE TABLE IF NOT EXISTS fa_flow_instance_ext (
    id               VARCHAR(32)  PRIMARY KEY,
    instance_id      BIGINT       NOT NULL UNIQUE,
    instance_no      VARCHAR(64)  NOT NULL,
    def_id           BIGINT       NOT NULL,
    flow_code        VARCHAR(64)  NOT NULL,
    flow_name        VARCHAR(128) NOT NULL,
    title            VARCHAR(256) NOT NULL,
    biz_type         VARCHAR(32)  NOT NULL DEFAULT 'SUMMARY',
    biz_key          VARCHAR(64)  NOT NULL,
    biz_ref          VARCHAR(256) DEFAULT '',
    biz_summary      TEXT         DEFAULT '{}',
    attachments_json TEXT         DEFAULT '[]',
    starter_id       VARCHAR(32)  NOT NULL,
    starter_name     VARCHAR(64)  DEFAULT '',
    starter_org_id   VARCHAR(32)  DEFAULT '',
    starter_org_name VARCHAR(128) DEFAULT '',
    biz_status       VARCHAR(32)  NOT NULL DEFAULT 'RUNNING',
    start_time       TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
    end_time         TIMESTAMP,
    create_by        VARCHAR(64)  DEFAULT '',
    update_by        VARCHAR(64)  DEFAULT '',
    create_time      TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
    update_time      TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
    deleted          SMALLINT     NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_fa_ins_ext_biz ON fa_flow_instance_ext (biz_type, biz_key);
CREATE INDEX IF NOT EXISTS idx_fa_ins_ext_starter ON fa_flow_instance_ext (starter_id);

CREATE TABLE IF NOT EXISTS fa_flow_cc (
    id          VARCHAR(32)  PRIMARY KEY,
    instance_id BIGINT       NOT NULL,
    node_code   VARCHAR(64)  DEFAULT '',
    node_name   VARCHAR(128) DEFAULT '',
    user_id     VARCHAR(32)  NOT NULL,
    user_name   VARCHAR(64)  DEFAULT '',
    is_read     BOOLEAN      NOT NULL DEFAULT FALSE,
    read_time   TIMESTAMP,
    create_time TIMESTAMP    DEFAULT CURRENT_TIMESTAMP,
    deleted     SMALLINT     NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_fa_cc_user ON fa_flow_cc (user_id, is_read);
CREATE INDEX IF NOT EXISTS idx_fa_cc_ins ON fa_flow_cc (instance_id);

-- ----------------------------------------------------------------------------
-- 3. 初始分类与菜单权限种子数据
-- ----------------------------------------------------------------------------

INSERT INTO fa_flow_category (id, cat_code, cat_name, icon, sort_no) VALUES
('fc_hr',      'hr',      '人事行政', 'User',     10),
('fc_finance', 'finance', '财务审批', 'Wallet',   20),
('fc_ops',     'ops',     '运营协作', 'Document', 30)
ON CONFLICT (cat_code) DO NOTHING;

-- 审批中心一级目录与子菜单
INSERT INTO sys_menu (id, parent_id, menu_type, menu_name, path, icon, perm_code, sort_no, visible, disabled, deleted) VALUES
('900',  '0',   'M', '审批中心', '/flow',                 'Stamp',         '',                  35, TRUE, FALSE, 0),
('901',  '900', 'C', '发起申请', '/flow/start',           'Promotion',     'flow:center:start',  1, TRUE, FALSE, 0),
('902',  '900', 'C', '我的待办', '/flow/todo',            'Bell',          'flow:center:todo',   2, TRUE, FALSE, 0),
('903',  '900', 'C', '我的已办', '/flow/done',            'CircleCheck',   'flow:center:done',   3, TRUE, FALSE, 0),
('904',  '900', 'C', '我发起的', '/flow/started',         'Tickets',       'flow:center:started',4, TRUE, FALSE, 0),
('905',  '900', 'C', '抄送我的', '/flow/cc',              'Message',       'flow:center:cc',     5, TRUE, FALSE, 0),
('906',  '900', 'C', '流程模型', '/flow/manage/def',      'Share',         'flow:def:list',      6, TRUE, FALSE, 0),
('9061', '906', 'F', '新增流程', '',                      '',              'flow:def:add',       1, TRUE, FALSE, 0),
('9062', '906', 'F', '编辑设计', '',                      '',              'flow:def:edit',      2, TRUE, FALSE, 0),
('9063', '906', 'F', '发布版本', '',                      '',              'flow:def:publish',   3, TRUE, FALSE, 0),
('9064', '906', 'F', '删除流程', '',                      '',              'flow:def:delete',    4, TRUE, FALSE, 0),
('907',  '900', 'C', '流程监控', '/flow/manage/instance', 'Odometer',      'flow:admin:list',    7, TRUE, FALSE, 0),
('9071', '907', 'F', '运维干预', '',                      '',              'flow:admin:operate', 1, TRUE, FALSE, 0),
('808',  '800', 'C', '审批组件', '/help/flow',            'Stamp',         'cmpt:help:view',     7, TRUE, FALSE, 0)
ON CONFLICT (id) DO NOTHING;

-- 授权给系统管理员（角色 1）
INSERT INTO sys_role_menu (role_id, menu_id) VALUES
('1', '900'), ('1', '901'), ('1', '902'), ('1', '903'), ('1', '904'), ('1', '905'),
('1', '906'), ('1', '9061'), ('1', '9062'), ('1', '9063'), ('1', '9064'),
('1', '907'), ('1', '9071'), ('1', '808')
ON CONFLICT DO NOTHING;

-- 授权审批中心基础办公菜单给运维/普通角色（角色 2）
INSERT INTO sys_role_menu (role_id, menu_id) VALUES
('2', '900'), ('2', '901'), ('2', '902'), ('2', '903'), ('2', '904'), ('2', '905')
ON CONFLICT DO NOTHING;
