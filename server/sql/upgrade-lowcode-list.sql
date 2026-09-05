-- ============================================================================
-- SlimAdmin 低代码列表工具（资源管理 + ls-tab）建表与种子脚本（幂等，PostgreSQL 16+）
-- 包含：
--   1. cmpt_datasource      数据源管理（支持主库 + 多外部库）
--   2. cmpt_resource        数据资源（物理表/视图 + SQL查询脚本）
--   3. cmpt_resource_field  资源字段元数据
--   4. cmpt_lstab           列表模型主配置
--   5. cmpt_lstab_field     列表展示列与查询条件配置
--   6. cmpt_lstab_filter    列表快捷筛选分组
--   7. cmpt_lstab_action    列表头部/行内操作按钮
--   8. 菜单树（资源管理、常用组件/列表模型、组件帮助）与示例模型种子数据
-- ============================================================================

SET search_path TO slim_admin;

CREATE TABLE IF NOT EXISTS slim_admin.cmpt_datasource (
    id              VARCHAR(32)  PRIMARY KEY,
    ds_code         VARCHAR(64)  NOT NULL UNIQUE,
    ds_name         VARCHAR(128) NOT NULL,
    db_type         VARCHAR(32)  NOT NULL DEFAULT 'POSTGRESQL',
    jdbc_url        VARCHAR(512) NOT NULL DEFAULT '',
    schema_name     VARCHAR(128) DEFAULT '',
    username        VARCHAR(128) DEFAULT '',
    password        VARCHAR(256) DEFAULT '',
    is_default      BOOLEAN      NOT NULL DEFAULT FALSE,
    disabled        BOOLEAN      NOT NULL DEFAULT FALSE,
    remark          TEXT,
    create_by       VARCHAR(64),
    update_by       VARCHAR(64),
    create_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT     NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS slim_admin.cmpt_resource (
    id              VARCHAR(32)  PRIMARY KEY,
    res_code        VARCHAR(128) NOT NULL UNIQUE,
    res_name        VARCHAR(128) NOT NULL,
    res_type        VARCHAR(16)  NOT NULL DEFAULT 'TABLE',
    ds_id           VARCHAR(32)  NOT NULL DEFAULT 'DEFAULT',
    table_name      VARCHAR(160) DEFAULT '',
    is_view         BOOLEAN      NOT NULL DEFAULT FALSE,
    sql_text        TEXT         DEFAULT '',
    pk_field        VARCHAR(64)  DEFAULT 'id',
    remark          TEXT,
    create_by       VARCHAR(64),
    update_by       VARCHAR(64),
    create_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT     NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_cmpt_res_type ON slim_admin.cmpt_resource (res_type, ds_id);

CREATE TABLE IF NOT EXISTS slim_admin.cmpt_resource_field (
    id              VARCHAR(32)  PRIMARY KEY,
    res_id          VARCHAR(32)  NOT NULL,
    field_name      VARCHAR(128) NOT NULL,
    field_label     VARCHAR(128) NOT NULL DEFAULT '',
    data_type       VARCHAR(32)  NOT NULL DEFAULT 'STRING',
    jdbc_type       VARCHAR(64)  DEFAULT '',
    field_length    INT          DEFAULT 0,
    is_pk           BOOLEAN      NOT NULL DEFAULT FALSE,
    default_op      VARCHAR(32)  DEFAULT 'EQ',
    sort_no         INT          NOT NULL DEFAULT 0,
    create_by       VARCHAR(64),
    update_by       VARCHAR(64),
    create_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT     NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_cmpt_res_field_res ON slim_admin.cmpt_resource_field (res_id, sort_no);

CREATE TABLE IF NOT EXISTS slim_admin.cmpt_lstab (
    id                 VARCHAR(32)  PRIMARY KEY,
    list_code          VARCHAR(128) NOT NULL UNIQUE,
    list_name          VARCHAR(128) NOT NULL,
    res_id             VARCHAR(32)  NOT NULL,
    row_key            VARCHAR(64)  NOT NULL DEFAULT 'id',
    show_search        BOOLEAN      NOT NULL DEFAULT TRUE,
    query_cols         INT          NOT NULL DEFAULT 4,
    show_index         BOOLEAN      NOT NULL DEFAULT TRUE,
    show_selection     BOOLEAN      NOT NULL DEFAULT FALSE,
    show_pager         BOOLEAN      NOT NULL DEFAULT TRUE,
    page_size          INT          NOT NULL DEFAULT 20,
    page_sizes         VARCHAR(64)  NOT NULL DEFAULT '10,20,50,100',
    default_sort_field VARCHAR(64)  DEFAULT '',
    default_sort_order VARCHAR(16)  DEFAULT 'DESC',
    enable_export      BOOLEAN      NOT NULL DEFAULT TRUE,
    oper_col_width     INT          NOT NULL DEFAULT 160,
    fixed_oper         BOOLEAN      NOT NULL DEFAULT TRUE,
    disabled           BOOLEAN      NOT NULL DEFAULT FALSE,
    remark             TEXT,
    create_by          VARCHAR(64),
    update_by          VARCHAR(64),
    create_time        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted            SMALLINT     NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_cmpt_lstab_res ON slim_admin.cmpt_lstab (res_id);

CREATE TABLE IF NOT EXISTS slim_admin.cmpt_lstab_field (
    id              VARCHAR(32)  PRIMARY KEY,
    lstab_id        VARCHAR(32)  NOT NULL,
    field_usage     VARCHAR(16)  NOT NULL DEFAULT 'COLUMN',
    field_name      VARCHAR(128) NOT NULL,
    label           VARCHAR(128) NOT NULL DEFAULT '',
    visible         BOOLEAN      NOT NULL DEFAULT TRUE,
    sort_no         INT          NOT NULL DEFAULT 0,
    width           VARCHAR(32)  DEFAULT '',
    min_width       VARCHAR(32)  DEFAULT '',
    align           VARCHAR(16)  DEFAULT 'left',
    fixed           VARCHAR(16)  DEFAULT '',
    sortable        BOOLEAN      NOT NULL DEFAULT FALSE,
    exportable      BOOLEAN      NOT NULL DEFAULT TRUE,
    render_type     VARCHAR(32)  NOT NULL DEFAULT 'TEXT',
    dict_type       VARCHAR(128) DEFAULT '',
    static_options  TEXT         DEFAULT '',
    format_expr     VARCHAR(64)  DEFAULT '',
    query_op        VARCHAR(32)  DEFAULT 'LIKE',
    control_type    VARCHAR(32)  DEFAULT 'INPUT',
    default_value   VARCHAR(128) DEFAULT '',
    placeholder     VARCHAR(128) DEFAULT '',
    extra_props     TEXT         DEFAULT '',
    create_by       VARCHAR(64),
    update_by       VARCHAR(64),
    create_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT     NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_cmpt_lstab_field_tab ON slim_admin.cmpt_lstab_field (lstab_id, field_usage, sort_no);

CREATE TABLE IF NOT EXISTS slim_admin.cmpt_lstab_filter (
    id              VARCHAR(32)  PRIMARY KEY,
    lstab_id        VARCHAR(32)  NOT NULL,
    group_name      VARCHAR(64)  NOT NULL DEFAULT '状态筛选',
    label           VARCHAR(64)  NOT NULL,
    conditions_json TEXT         NOT NULL DEFAULT '[]',
    is_default      BOOLEAN      NOT NULL DEFAULT FALSE,
    sort_no         INT          NOT NULL DEFAULT 0,
    disabled        BOOLEAN      NOT NULL DEFAULT FALSE,
    create_by       VARCHAR(64),
    update_by       VARCHAR(64),
    create_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT     NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_cmpt_lstab_filter_tab ON slim_admin.cmpt_lstab_filter (lstab_id, sort_no);

CREATE TABLE IF NOT EXISTS slim_admin.cmpt_lstab_action (
    id              VARCHAR(32)  PRIMARY KEY,
    lstab_id        VARCHAR(32)  NOT NULL,
    action_code     VARCHAR(64)  NOT NULL,
    action_name     VARCHAR(64)  NOT NULL,
    position        VARCHAR(16)  NOT NULL DEFAULT 'TOOLBAR',
    btn_type        VARCHAR(16)  NOT NULL DEFAULT 'primary',
    icon            VARCHAR(64)  DEFAULT '',
    action_type     VARCHAR(24)  NOT NULL DEFAULT 'EMIT',
    action_target   VARCHAR(512) DEFAULT '',
    confirm_text    VARCHAR(256) DEFAULT '',
    perm_code       VARCHAR(128) DEFAULT '',
    sort_no         INT          NOT NULL DEFAULT 0,
    disabled        BOOLEAN      NOT NULL DEFAULT FALSE,
    create_by       VARCHAR(64),
    update_by       VARCHAR(64),
    create_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT     NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_cmpt_lstab_action_tab ON slim_admin.cmpt_lstab_action (lstab_id, position, sort_no);

-- ============================================================================
-- 种子数据：默认主数据源 + 2 套示例资源（物理表 + SQL脚本） + 2 套开箱即用列表模型
-- ============================================================================

INSERT INTO slim_admin.cmpt_datasource (id, ds_code, ds_name, db_type, jdbc_url, schema_name, username, password, is_default, disabled, remark)
VALUES ('DEFAULT', 'default', '主系统数据源（内置）', 'POSTGRESQL', 'builtin://primary', 'slim_admin', '', '', TRUE, FALSE, '复用当前平台默认主数据库连接，不可删除')
ON CONFLICT (id) DO NOTHING;

-- 示例资源 1：物理表 sys_user
INSERT INTO slim_admin.cmpt_resource (id, res_code, res_name, res_type, ds_id, table_name, is_view, sql_text, pk_field, remark) VALUES
('res_demo_user', 'table:sys_user', '系统用户表（示例）', 'TABLE', 'DEFAULT', 'sys_user', FALSE, '', 'id', '引用物理表 sys_user 的低代码列表资源示例'),
('res_demo_org_user', 'sql:org_user_view', '机构人员联合查询（SQL示例）', 'SQL', 'DEFAULT', '', FALSE,
 'SELECT u.id, u.username, u.real_name, u.employee_no, u.phone, u.gender, u.disabled, o.org_name, o.org_type, o.area_name, u.create_time FROM slim_admin.sys_user u LEFT JOIN slim_admin.sys_org o ON u.org_id = o.id WHERE u.deleted = 0',
 'id', '多表关联 SQL 脚本资源示例')
ON CONFLICT (id) DO NOTHING;

INSERT INTO slim_admin.cmpt_resource_field (id, res_id, field_name, field_label, data_type, jdbc_type, field_length, is_pk, default_op, sort_no) VALUES
('rf_u1', 'res_demo_user', 'id',          '主键ID',   'STRING',   'VARCHAR',   32,  TRUE,  'EQ',   1),
('rf_u2', 'res_demo_user', 'username',    '登录账号', 'STRING',   'VARCHAR',   64,  FALSE, 'LIKE', 2),
('rf_u3', 'res_demo_user', 'real_name',   '用户姓名', 'STRING',   'VARCHAR',   64,  FALSE, 'LIKE', 3),
('rf_u4', 'res_demo_user', 'employee_no', '工号',     'STRING',   'VARCHAR',   32,  FALSE, 'LIKE', 4),
('rf_u5', 'res_demo_user', 'org_name',    '所属机构', 'STRING',   'VARCHAR',   160, FALSE, 'LIKE', 5),
('rf_u6', 'res_demo_user', 'phone',       '手机号',   'STRING',   'VARCHAR',   32,  FALSE, 'LIKE', 6),
('rf_u7', 'res_demo_user', 'gender',      '性别',     'STRING',   'VARCHAR',   8,   FALSE, 'EQ',   7),
('rf_u8', 'res_demo_user', 'disabled',    '账号状态', 'BOOLEAN',  'BOOL',      1,   FALSE, 'EQ',   8),
('rf_u9', 'res_demo_user', 'create_time', '创建时间', 'DATETIME', 'TIMESTAMP', 0,   FALSE, 'BETWEEN', 9),
('rf_s1', 'res_demo_org_user', 'id',          '用户ID',   'STRING',   'VARCHAR',   32,  TRUE,  'EQ',   1),
('rf_s2', 'res_demo_org_user', 'username',    '登录账号', 'STRING',   'VARCHAR',   64,  FALSE, 'LIKE', 2),
('rf_s3', 'res_demo_org_user', 'real_name',   '姓名',     'STRING',   'VARCHAR',   64,  FALSE, 'LIKE', 3),
('rf_s4', 'res_demo_org_user', 'employee_no', '工号',     'STRING',   'VARCHAR',   32,  FALSE, 'LIKE', 4),
('rf_s5', 'res_demo_org_user', 'org_name',    '所属机构', 'STRING',   'VARCHAR',   160, FALSE, 'LIKE', 5),
('rf_s6', 'res_demo_org_user', 'org_type',    '机构类型', 'STRING',   'VARCHAR',   64,  FALSE, 'EQ',   6),
('rf_s7', 'res_demo_org_user', 'area_name',   '所在区域', 'STRING',   'VARCHAR',   128, FALSE, 'LIKE', 7),
('rf_s8', 'res_demo_org_user', 'phone',       '手机号',   'STRING',   'VARCHAR',   32,  FALSE, 'LIKE', 8),
('rf_s9', 'res_demo_org_user', 'gender',      '性别',     'STRING',   'VARCHAR',   8,   FALSE, 'EQ',   9),
('rf_s10','res_demo_org_user', 'disabled',    '账号状态', 'BOOLEAN',  'BOOL',      1,   FALSE, 'EQ',   10),
('rf_s11','res_demo_org_user', 'create_time', '创建时间', 'DATETIME', 'TIMESTAMP', 0,   FALSE, 'BETWEEN', 11)
ON CONFLICT (id) DO NOTHING;

-- 示例列表模型 1 & 2
INSERT INTO slim_admin.cmpt_lstab (id, list_code, list_name, res_id, row_key, show_search, query_cols, show_index, show_selection, show_pager, page_size, page_sizes, default_sort_field, default_sort_order, enable_export, oper_col_width, fixed_oper, disabled, remark) VALUES
('lt_demo_user',     'demo:user:list',     '用户台账列表（物理表示例）', 'res_demo_user',     'id', TRUE, 4, TRUE, TRUE,  TRUE, 20, '10,20,50,100', 'create_time', 'DESC', TRUE, 120, TRUE, FALSE, '基于物理表资源生成的低代码列表示例，含字典翻译、快捷筛选与导出'),
('lt_demo_org_user', 'demo:org-user:sql',  '机构人员联合台账（SQL示例）', 'res_demo_org_user', 'id', TRUE, 4, TRUE, FALSE, TRUE, 20, '10,20,50,100', 'create_time', 'DESC', TRUE, 0,   TRUE, FALSE, '基于多表 JOIN SQL 脚本生成的低代码列表示例')
ON CONFLICT (id) DO NOTHING;

INSERT INTO slim_admin.cmpt_lstab_field (id, lstab_id, field_usage, field_name, label, visible, sort_no, width, min_width, align, fixed, sortable, exportable, render_type, dict_type, static_options, format_expr, query_op, control_type, default_value, placeholder) VALUES
-- lt_demo_user 展示列
('lf_u_c1', 'lt_demo_user', 'COLUMN', 'username',    '登录账号', TRUE, 1, '130', '',    'left',   '', TRUE,  TRUE, 'TEXT',     '',                '', '', 'LIKE', 'INPUT', '', ''),
('lf_u_c2', 'lt_demo_user', 'COLUMN', 'real_name',   '姓名',     TRUE, 2, '120', '',    'left',   '', TRUE,  TRUE, 'TEXT',     '',                '', '', 'LIKE', 'INPUT', '', ''),
('lf_u_c3', 'lt_demo_user', 'COLUMN', 'employee_no', '工号',     TRUE, 3, '110', '',    'center', '', FALSE, TRUE, 'TEXT',     '',                '', '', 'LIKE', 'INPUT', '', ''),
('lf_u_c4', 'lt_demo_user', 'COLUMN', 'org_name',    '所属机构', TRUE, 4, '',    '170', 'left',   '', FALSE, TRUE, 'TEXT',     '',                '', '', 'LIKE', 'INPUT', '', ''),
('lf_u_c5', 'lt_demo_user', 'COLUMN', 'phone',       '手机号',   TRUE, 5, '135', '',    'center', '', FALSE, TRUE, 'TEXT',     '',                '', '', 'LIKE', 'INPUT', '', ''),
('lf_u_c6', 'lt_demo_user', 'COLUMN', 'gender',      '性别',     TRUE, 6, '90',  '',    'center', '', FALSE, TRUE, 'TAG',      'sys_user_gender', '', '', 'EQ',   'DICT_SELECT', '', ''),
('lf_u_c7', 'lt_demo_user', 'COLUMN', 'disabled',    '账号状态', TRUE, 7, '100', '',    'center', '', FALSE, TRUE, 'TAG',      '',                '[{"label":"正常","value":"false","tagType":"success"},{"label":"已禁用","value":"true","tagType":"danger"}]', '', 'EQ', 'SELECT', '', ''),
('lf_u_c8', 'lt_demo_user', 'COLUMN', 'create_time', '创建时间', TRUE, 8, '175', '',    'center', '', TRUE,  TRUE, 'DATETIME', '',                '', 'YYYY-MM-DD HH:mm:ss', 'BETWEEN', 'DATE_RANGE', '', ''),
-- lt_demo_user 查询条件
('lf_u_q1', 'lt_demo_user', 'QUERY',  'username',    '登录账号', TRUE, 1, '', '', 'left', '', FALSE, FALSE, 'TEXT', '', '', '', 'LIKE', 'INPUT',       '', '请输入登录账号'),
('lf_u_q2', 'lt_demo_user', 'QUERY',  'real_name',   '用户姓名', TRUE, 2, '', '', 'left', '', FALSE, FALSE, 'TEXT', '', '', '', 'LIKE', 'INPUT',       '', '请输入姓名'),
('lf_u_q3', 'lt_demo_user', 'QUERY',  'gender',      '性别',     TRUE, 3, '', '', 'left', '', FALSE, FALSE, 'TEXT', 'sys_user_gender', '', '', 'EQ', 'DICT_SELECT', '', '全部性别'),
-- lt_demo_org_user 展示列
('lf_s_c1', 'lt_demo_org_user', 'COLUMN', 'username',    '登录账号', TRUE, 1, '130', '',    'left',   '', TRUE,  TRUE, 'TEXT',     '',                '', '', 'LIKE', 'INPUT', '', ''),
('lf_s_c2', 'lt_demo_org_user', 'COLUMN', 'real_name',   '姓名',     TRUE, 2, '115', '',    'left',   '', FALSE, TRUE, 'TEXT',     '',                '', '', 'LIKE', 'INPUT', '', ''),
('lf_s_c3', 'lt_demo_org_user', 'COLUMN', 'org_name',    '所属机构', TRUE, 3, '',    '160', 'left',   '', FALSE, TRUE, 'TEXT',     '',                '', '', 'LIKE', 'INPUT', '', ''),
('lf_s_c4', 'lt_demo_org_user', 'COLUMN', 'org_type',    '机构类型', TRUE, 4, '115', '',    'center', '', FALSE, TRUE, 'TAG',      'sys_org_type',    '', '', 'EQ',   'DICT_SELECT', '', ''),
('lf_s_c5', 'lt_demo_org_user', 'COLUMN', 'area_name',   '所在区域', TRUE, 5, '130', '',    'left',   '', FALSE, TRUE, 'TEXT',     '',                '', '', 'LIKE', 'INPUT', '', ''),
('lf_s_c6', 'lt_demo_org_user', 'COLUMN', 'phone',       '手机号',   TRUE, 6, '135', '',    'center', '', FALSE, TRUE, 'TEXT',     '',                '', '', 'LIKE', 'INPUT', '', ''),
('lf_s_c7', 'lt_demo_org_user', 'COLUMN', 'create_time', '创建时间', TRUE, 7, '175', '',    'center', '', TRUE,  TRUE, 'DATETIME', '',                '', 'YYYY-MM-DD HH:mm:ss', 'BETWEEN', 'DATE_RANGE', '', ''),
-- lt_demo_org_user 查询条件
('lf_s_q1', 'lt_demo_org_user', 'QUERY',  'real_name',   '姓名',     TRUE, 1, '', '', 'left', '', FALSE, FALSE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '请输入姓名'),
('lf_s_q2', 'lt_demo_org_user', 'QUERY',  'org_name',    '所属机构', TRUE, 2, '', '', 'left', '', FALSE, FALSE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '请输入机构名称'),
('lf_s_q3', 'lt_demo_org_user', 'QUERY',  'org_type',    '机构类型', TRUE, 3, '', '', 'left', '', FALSE, FALSE, 'TEXT', 'sys_org_type', '', '', 'EQ', 'DICT_SELECT', '', '全部机构类型')
ON CONFLICT (id) DO NOTHING;

INSERT INTO slim_admin.cmpt_lstab_filter (id, lstab_id, group_name, label, conditions_json, is_default, sort_no, disabled) VALUES
('flt_u_1', 'lt_demo_user', '账号状态', '全部',   '[]',                                                      TRUE,  1, FALSE),
('flt_u_2', 'lt_demo_user', '账号状态', '正常',   '[{"field":"disabled","op":"EQ","value":false}]',          FALSE, 2, FALSE),
('flt_u_3', 'lt_demo_user', '账号状态', '已禁用', '[{"field":"disabled","op":"EQ","value":true}]',           FALSE, 3, FALSE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO slim_admin.cmpt_lstab_action (id, lstab_id, action_code, action_name, position, btn_type, icon, action_type, action_target, confirm_text, perm_code, sort_no, disabled) VALUES
('act_u_1', 'lt_demo_user', 'view', '查看详情', 'ROW', 'primary', 'View', 'EMIT', '', '', '', 1, FALSE)
ON CONFLICT (id) DO NOTHING;

-- ============================================================================
-- 菜单与权限种子：资源管理（独立根菜单）、常用组件（字典 + 列表模型）、组件帮助（独立根菜单）
-- ============================================================================

INSERT INTO slim_admin.sys_menu (id, parent_id, menu_type, menu_name, path, icon, perm_code, sort_no, visible, disabled) VALUES
('700',  '0',   'M', '资源管理',     '/res',             'Coin',       '',                4, TRUE, FALSE),
('701',  '700', 'C', '数据源管理',   '/res/datasource',  'Connection', 'cmpt:ds:list',    1, TRUE, FALSE),
('7011', '701', 'F', '数据源新增',   '',                 '',           'cmpt:ds:add',     1, TRUE, FALSE),
('7012', '701', 'F', '数据源编辑',   '',                 '',           'cmpt:ds:edit',    2, TRUE, FALSE),
('7013', '701', 'F', '数据源删除',   '',                 '',           'cmpt:ds:delete',  3, TRUE, FALSE),
('702',  '700', 'C', '数据表管理',   '/res/table',       'Files',      'cmpt:res:list',   2, TRUE, FALSE),
('7021', '702', 'F', '资源新增',     '',                 '',           'cmpt:res:add',    1, TRUE, FALSE),
('7022', '702', 'F', '资源编辑',     '',                 '',           'cmpt:res:edit',   2, TRUE, FALSE),
('7023', '702', 'F', '资源删除',     '',                 '',           'cmpt:res:delete', 3, TRUE, FALSE),
('703',  '700', 'C', 'SQL脚本管理',  '/res/script',      'Notebook',   'cmpt:res:list',   3, TRUE, FALSE),
('601',  '600', 'C', '列表模型',     '/cmpt/lstab',      'List',       'cmpt:lstab:list', 2, TRUE, FALSE),
('6011', '601', 'F', '列表模型新增', '',                 '',           'cmpt:lstab:add',  1, TRUE, FALSE),
('6012', '601', 'F', '列表模型编辑', '',                 '',           'cmpt:lstab:edit', 2, TRUE, FALSE),
('6013', '601', 'F', '列表模型删除', '',                 '',           'cmpt:lstab:delete',3, TRUE, FALSE),
('800',  '0',   'M', '组件帮助',     '/help',            'Reading',    '',                 8, TRUE, FALSE),
('801',  '800', 'C', '字典组件',     '/help/dict',       'Collection', 'cmpt:help:view',   1, TRUE, FALSE),
('802',  '800', 'C', '列表组件',     '/help/lstab',      'List',       'cmpt:help:view',   2, TRUE, FALSE),
('803',  '800', 'C', '权限帮助',     '/help/perm',       'Lock',       'cmpt:help:view',   3, TRUE, FALSE)
ON CONFLICT (id) DO NOTHING;

-- 调整一级菜单排序与组件帮助目录结构（兼容存量升级）
UPDATE slim_admin.sys_menu SET sort_no = 4 WHERE id = '700';
UPDATE slim_admin.sys_menu SET sort_no = 5 WHERE id = '600';
UPDATE slim_admin.sys_menu SET sort_no = 6 WHERE id = '400';
UPDATE slim_admin.sys_menu SET menu_type = 'M', path = '/help', perm_code = '', sort_no = 8 WHERE id = '800';

-- 超级管理员自动拥有全部菜单；其他内置角色默认授予组件帮助查看权限
INSERT INTO slim_admin.sys_role_menu (role_id, menu_id)
SELECT '1', id FROM slim_admin.sys_menu
ON CONFLICT (role_id, menu_id) DO NOTHING;

INSERT INTO slim_admin.sys_role_menu (role_id, menu_id) VALUES
('2', '800'), ('2', '801'), ('2', '802'), ('2', '803'),
('3', '800'), ('3', '801'), ('3', '802'), ('3', '803')
ON CONFLICT (role_id, menu_id) DO NOTHING;

-- ============================================================================
-- 扩展丰富种子：22 张物理数据表 + 22 条常见场景 SQL 脚本及完整字段元数据（幂等）
-- ============================================================================

-- ============================================================================
-- 一、数据表管理（TABLE）种子数据（含已有 res_demo_user，共 22 条）
-- ============================================================================
INSERT INTO slim_admin.cmpt_resource (
    id, res_code, res_name, res_type, ds_id, table_name, is_view, sql_text, pk_field, remark, create_time
) VALUES
('res_tbl_org',         'table:sys_org',             '组织机构表',         'TABLE', 'DEFAULT', 'sys_org',             FALSE, '', 'id',        '企业多级组织机构树与祖级路径主表',             CURRENT_TIMESTAMP - INTERVAL '22 hours'),
('res_tbl_role',        'table:sys_role',            '系统角色表',         'TABLE', 'DEFAULT', 'sys_role',            FALSE, '', 'id',        '系统角色定义与五档数据权限范围配置表',         CURRENT_TIMESTAMP - INTERVAL '21 hours'),
('res_tbl_menu',        'table:sys_menu',            '菜单与按钮权限表',   'TABLE', 'DEFAULT', 'sys_menu',            FALSE, '', 'id',        '目录、页面菜单与按钮级权限标识树表',           CURRENT_TIMESTAMP - INTERVAL '20 hours'),
('res_tbl_area',        'table:sys_area',            '行政区划表',         'TABLE', 'DEFAULT', 'sys_area',            FALSE, '', 'id',        '省市区多级行政区划基础编码表',                 CURRENT_TIMESTAMP - INTERVAL '19 hours'),
('res_tbl_user_role',   'table:sys_user_role',       '用户角色关联表',     'TABLE', 'DEFAULT', 'sys_user_role',       FALSE, '', 'user_id',   '用户与系统角色多对多授权关系表',               CURRENT_TIMESTAMP - INTERVAL '18 hours'),
('res_tbl_role_menu',   'table:sys_role_menu',       '角色菜单授权表',     'TABLE', 'DEFAULT', 'sys_role_menu',       FALSE, '', 'role_id',   '角色与菜单/按钮权限多对多关系表',              CURRENT_TIMESTAMP - INTERVAL '17 hours'),
('res_tbl_role_org',    'table:sys_role_org',        '角色自定义机构表',   'TABLE', 'DEFAULT', 'sys_role_org',        FALSE, '', 'role_id',   '自定义数据范围角色可访问的机构集合表',         CURRENT_TIMESTAMP - INTERVAL '16 hours'),
('res_tbl_dict_type',   'table:sys_dict_type',       '数据字典类型表',     'TABLE', 'DEFAULT', 'sys_dict_type',       FALSE, '', 'id',        '全局业务枚举字典类型主表',                     CURRENT_TIMESTAMP - INTERVAL '15 hours'),
('res_tbl_dict_data',   'table:sys_dict_data',       '数据字典项表',       'TABLE', 'DEFAULT', 'sys_dict_data',       FALSE, '', 'id',        '数据字典键值、中文标签与语义色配置表',         CURRENT_TIMESTAMP - INTERVAL '14 hours'),
('res_tbl_config',      'table:sys_config',          '系统参数配置表',     'TABLE', 'DEFAULT', 'sys_config',          FALSE, '', 'id',        '平台运行时动态键值对参数表',                   CURRENT_TIMESTAMP - INTERVAL '13 hours'),
('res_tbl_notice',      'table:sys_notice',          '通知公告表',         'TABLE', 'DEFAULT', 'sys_notice',          FALSE, '', 'id',        '平台站内通知与公告发布内容表',                 CURRENT_TIMESTAMP - INTERVAL '12 hours'),
('res_tbl_notice_read', 'table:sys_notice_read',     '公告已读回执表',     'TABLE', 'DEFAULT', 'sys_notice_read',     FALSE, '', 'notice_id', '用户阅读通知公告的回执记录表',                 CURRENT_TIMESTAMP - INTERVAL '11 hours'),
('res_tbl_file',        'table:sys_file',            '文件存储台账表',     'TABLE', 'DEFAULT', 'sys_file',            FALSE, '', 'id',        '本地与对象存储上传文件元数据台账表',           CURRENT_TIMESTAMP - INTERVAL '10 hours'),
('res_tbl_oper_log',    'table:sys_oper_log',        '系统操作日志表',     'TABLE', 'DEFAULT', 'sys_oper_log',        FALSE, '', 'id',        '后台接口请求参数、耗时与执行状态审计表',       CURRENT_TIMESTAMP - INTERVAL '9 hours'),
('res_tbl_login_log',   'table:sys_login_log',       '系统登录日志表',     'TABLE', 'DEFAULT', 'sys_login_log',       FALSE, '', 'id',        '用户登录登出 IP、浏览器与终端审计表',          CURRENT_TIMESTAMP - INTERVAL '8 hours'),
('res_tbl_datasource',  'table:cmpt_datasource',     '动态数据源配置表',   'TABLE', 'DEFAULT', 'cmpt_datasource',     FALSE, '', 'id',        '主库与外部数据库连接池配置表',                 CURRENT_TIMESTAMP - INTERVAL '4 hours'),
('res_tbl_resource',    'table:cmpt_resource',       '数据资源元模型表',   'TABLE', 'DEFAULT', 'cmpt_resource',       FALSE, '', 'id',        '物理数据表与只读 SQL 脚本统一元数据表',        CURRENT_TIMESTAMP - INTERVAL '3 hours'),
('res_tbl_lstab',       'table:cmpt_lstab',          '低代码列表模型表',   'TABLE', 'DEFAULT', 'cmpt_lstab',          FALSE, '', 'id',        '动态列表模型配置、分页与导出策略主表',         CURRENT_TIMESTAMP - INTERVAL '2 hours')
ON CONFLICT (res_code) DO NOTHING;

-- 自动从 PostgreSQL information_schema.columns 为上述 21 张物理表生成真实字段元数据（幂等）
DO $$
DECLARE
    rec RECORD;
    col RECORD;
    v_data_type TEXT;
    v_default_op TEXT;
    v_label TEXT;
    v_fid TEXT;
BEGIN
    FOR rec IN
        SELECT id, table_name, pk_field
        FROM slim_admin.cmpt_resource
        WHERE res_type = 'TABLE' AND id LIKE 'res_tbl_%'
    LOOP
        IF NOT EXISTS (SELECT 1 FROM slim_admin.cmpt_resource_field WHERE res_id = rec.id) THEN
            FOR col IN
                SELECT column_name, udt_name, COALESCE(character_maximum_length, 0) AS max_len, ordinal_position
                FROM information_schema.columns
                WHERE table_schema = 'slim_admin' AND table_name = rec.table_name
                ORDER BY ordinal_position
            LOOP
                v_data_type := CASE
                    WHEN col.udt_name IN ('bool', 'boolean') THEN 'BOOLEAN'
                    WHEN col.udt_name IN ('int2', 'int4', 'int8', 'numeric', 'float4', 'float8') THEN 'NUMBER'
                    WHEN col.udt_name = 'date' THEN 'DATE'
                    WHEN col.udt_name LIKE 'timestamp%' THEN 'DATETIME'
                    ELSE 'STRING'
                END;
                v_default_op := CASE
                    WHEN v_data_type = 'STRING' THEN 'LIKE'
                    WHEN v_data_type IN ('DATE', 'DATETIME') THEN 'BETWEEN'
                    ELSE 'EQ'
                END;
                v_label := CASE col.column_name
                    WHEN 'id'           THEN '主键ID'
                    WHEN 'parent_id'    THEN '上级ID'
                    WHEN 'ancestors'    THEN '祖级路径'
                    WHEN 'org_id'       THEN '机构ID'
                    WHEN 'org_code'     THEN '机构编码'
                    WHEN 'org_name'     THEN '机构名称'
                    WHEN 'org_type'     THEN '机构类型'
                    WHEN 'short_name'   THEN '简称'
                    WHEN 'area_code'    THEN '区域编码'
                    WHEN 'area_name'    THEN '区域名称'
                    WHEN 'area_type'    THEN '区域级别'
                    WHEN 'role_id'      THEN '角色ID'
                    WHEN 'role_code'    THEN '角色编码'
                    WHEN 'role_name'    THEN '角色名称'
                    WHEN 'data_scope'   THEN '数据范围'
                    WHEN 'user_id'      THEN '用户ID'
                    WHEN 'username'     THEN '登录账号'
                    WHEN 'real_name'    THEN '姓名'
                    WHEN 'menu_id'      THEN '菜单ID'
                    WHEN 'menu_type'    THEN '节点类型'
                    WHEN 'menu_name'    THEN '菜单名称'
                    WHEN 'menu_code'    THEN '菜单编码'
                    WHEN 'path'         THEN '路由地址'
                    WHEN 'icon'         THEN '图标'
                    WHEN 'perm_code'    THEN '权限标识'
                    WHEN 'visible'      THEN '是否可见'
                    WHEN 'dict_name'    THEN '字典名称'
                    WHEN 'dict_type'    THEN '字典类型'
                    WHEN 'dict_label'   THEN '显示标签'
                    WHEN 'dict_value'   THEN '字典键值'
                    WHEN 'tag_type'     THEN '标签样式'
                    WHEN 'is_default'   THEN '是否默认'
                    WHEN 'config_name'  THEN '参数名称'
                    WHEN 'config_key'   THEN '参数键名'
                    WHEN 'config_value' THEN '参数键值'
                    WHEN 'is_builtin'   THEN '是否内置'
                    WHEN 'title'        THEN '标题'
                    WHEN 'notice_type'  THEN '公告类型'
                    WHEN 'notice_id'    THEN '公告ID'
                    WHEN 'content'      THEN '正文内容'
                    WHEN 'status'       THEN '状态'
                    WHEN 'target_scope' THEN '发送范围'
                    WHEN 'publish_time' THEN '发布时间'
                    WHEN 'read_time'    THEN '阅读时间'
                    WHEN 'original_name' THEN '原文件名'
                    WHEN 'object_key'   THEN '存储键'
                    WHEN 'storage_type' THEN '存储方式'
                    WHEN 'content_type' THEN '文件类型'
                    WHEN 'file_size'    THEN '文件大小'
                    WHEN 'file_url'     THEN '访问地址'
                    WHEN 'category'     THEN '分类'
                    WHEN 'module'       THEN '业务模块'
                    WHEN 'action'       THEN '操作动作'
                    WHEN 'method'       THEN '处理方法'
                    WHEN 'http_method'  THEN '请求方式'
                    WHEN 'request_url'  THEN '请求路径'
                    WHEN 'oper_username' THEN '操作账号'
                    WHEN 'oper_real_name' THEN '操作人'
                    WHEN 'oper_org_name' THEN '所属机构'
                    WHEN 'oper_ip'      THEN '操作IP'
                    WHEN 'cost_ms'      THEN '耗时(ms)'
                    WHEN 'oper_time'    THEN '操作时间'
                    WHEN 'ip_addr'      THEN '登录IP'
                    WHEN 'browser'      THEN '浏览器'
                    WHEN 'os'           THEN '操作系统'
                    WHEN 'message'      THEN '提示信息'
                    WHEN 'login_time'   THEN '登录时间'
                    WHEN 'module_code'  THEN '模块编码'
                    WHEN 'module_name'  THEN '模块名称'
                    WHEN 'component'    THEN '页面组件'
                    WHEN 'open_mode'    THEN '打开方式'
                    WHEN 'ds_code'      THEN '数据源编码'
                    WHEN 'ds_name'      THEN '数据源名称'
                    WHEN 'db_type'      THEN '数据库类型'
                    WHEN 'jdbc_url'     THEN '连接地址'
                    WHEN 'schema_name'  THEN '模式名'
                    WHEN 'res_code'     THEN '资源编码'
                    WHEN 'res_name'     THEN '资源名称'
                    WHEN 'res_type'     THEN '资源类型'
                    WHEN 'ds_id'        THEN '数据源ID'
                    WHEN 'table_name'   THEN '物理表名'
                    WHEN 'list_code'    THEN '列表编码'
                    WHEN 'list_name'    THEN '列表名称'
                    WHEN 'res_id'       THEN '资源ID'
                    WHEN 'sort_no'      THEN '排序号'
                    WHEN 'disabled'     THEN '是否停用'
                    WHEN 'remark'       THEN '备注说明'
                    WHEN 'create_by'    THEN '创建人'
                    WHEN 'update_by'    THEN '更新人'
                    WHEN 'create_time'  THEN '创建时间'
                    WHEN 'update_time'  THEN '更新时间'
                    WHEN 'deleted'      THEN '删除标记'
                    ELSE col.column_name
                END;
                v_fid := SUBSTRING(rec.id || '_' || col.ordinal_position::TEXT, 1, 32);
                INSERT INTO slim_admin.cmpt_resource_field (
                    id, res_id, field_name, field_label, data_type, jdbc_type,
                    field_length, is_pk, default_op, sort_no
                ) VALUES (
                    v_fid, rec.id, col.column_name, v_label, v_data_type, UPPER(col.udt_name),
                    col.max_len, (col.column_name = rec.pk_field), v_default_op, col.ordinal_position
                ) ON CONFLICT (id) DO NOTHING;
            END LOOP;
        END IF;
    END LOOP;
END $$;

-- ============================================================================
-- 二、SQL 脚本管理（SQL）种子数据（含已有 res_demo_org_user，共 22 条真实可执行只读脚本）
-- ============================================================================
INSERT INTO slim_admin.cmpt_resource (
    id, res_code, res_name, res_type, ds_id, table_name, is_view, sql_text, pk_field, remark, create_time
) VALUES
-- 1. 多表关联 + 聚合拼接
('res_sql_user_role', 'sql:user_role_detail', '用户角色聚合台账', 'SQL', 'DEFAULT', '', FALSE,
 'SELECT u.id, u.username, u.real_name, u.employee_no, u.org_name, u.phone, u.disabled, COALESCE(STRING_AGG(r.role_name, ''、'' ORDER BY r.sort_no), ''未分配'') AS role_names, COUNT(r.id) AS role_count, u.create_time FROM slim_admin.sys_user u LEFT JOIN slim_admin.sys_user_role ur ON u.id = ur.user_id LEFT JOIN slim_admin.sys_role r ON ur.role_id = r.id AND r.deleted = 0 WHERE u.deleted = 0 GROUP BY u.id, u.username, u.real_name, u.employee_no, u.org_name, u.phone, u.disabled, u.create_time',
 'id', '多表左连接并用 STRING_AGG 聚合每位用户的角色名称与角色数量', CURRENT_TIMESTAMP - INTERVAL '21 hours'),

-- 2. 自关联查询
('res_sql_org_parent', 'sql:org_tree_with_parent', '机构含上级名称明细', 'SQL', 'DEFAULT', '', FALSE,
 'SELECT o.id, o.org_code, o.org_name, COALESCE(p.org_name, ''顶级机构'') AS parent_org_name, o.org_type, o.area_name, o.short_name, o.disabled, o.sort_no, o.create_time FROM slim_admin.sys_org o LEFT JOIN slim_admin.sys_org p ON o.parent_id = p.id AND p.deleted = 0 WHERE o.deleted = 0',
 'id', '组织机构自关联查询，直观展示每个部门及其直接上级机构名称', CURRENT_TIMESTAMP - INTERVAL '20 hours'),

-- 3. 三表联查权限矩阵
('res_sql_role_menu', 'sql:role_menu_matrix', '角色菜单权限明细视图', 'SQL', 'DEFAULT', '', FALSE,
 'SELECT (r.id || ''_'' || m.id) AS row_id, r.role_code, r.role_name, r.data_scope, m.menu_type, m.menu_name, m.path, m.perm_code FROM slim_admin.sys_role r INNER JOIN slim_admin.sys_role_menu rm ON r.id = rm.role_id INNER JOIN slim_admin.sys_menu m ON rm.menu_id = m.id AND m.deleted = 0 WHERE r.deleted = 0',
 'row_id', '三表联查展开每个角色已授权的全部目录、菜单与按钮权限标识', CURRENT_TIMESTAMP - INTERVAL '19 hours'),

-- 4. 字典类型与字典项全量视图
('res_sql_dict_full', 'sql:dict_full_view', '数据字典全量键值视图', 'SQL', 'DEFAULT', '', FALSE,
 'SELECT d.id, t.dict_name, t.dict_type, d.dict_label, d.dict_value, d.tag_type, d.sort_no, d.is_default, d.disabled, d.remark FROM slim_admin.sys_dict_data d INNER JOIN slim_admin.sys_dict_type t ON d.dict_type = t.dict_type AND t.deleted = 0 WHERE d.deleted = 0',
 'id', '关联字典类型与字典项明细，适用于全局枚举巡检与导出', CURRENT_TIMESTAMP - INTERVAL '18 hours'),

-- 5. 列表模型与资源关联台账
('res_sql_lstab_res', 'sql:lstab_resource_view', '列表模型与资源映射视图', 'SQL', 'DEFAULT', '', FALSE,
 'SELECT l.id, l.list_code, l.list_name, r.res_type, r.res_code, r.res_name, COALESCE(ds.ds_name, r.ds_id) AS ds_name, l.page_size, l.enable_export, l.disabled, l.create_time FROM slim_admin.cmpt_lstab l LEFT JOIN slim_admin.cmpt_resource r ON l.res_id = r.id AND r.deleted = 0 LEFT JOIN slim_admin.cmpt_datasource ds ON r.ds_id = ds.id AND ds.deleted = 0 WHERE l.deleted = 0',
 'id', '三表联查低代码列表模型、底层数据资源与目标数据源关系', CURRENT_TIMESTAMP - INTERVAL '16 hours'),

-- 7. 公告与阅读回执明细
('res_sql_notice_read', 'sql:notice_read_detail', '通知公告阅读回执明细', 'SQL', 'DEFAULT', '', FALSE,
 'SELECT (n.id || ''_'' || COALESCE(nr.user_id, ''0'')) AS row_id, n.title, n.notice_type, n.status, n.publish_time, u.username, u.real_name, u.org_name, nr.read_time FROM slim_admin.sys_notice n LEFT JOIN slim_admin.sys_notice_read nr ON n.id = nr.notice_id LEFT JOIN slim_admin.sys_user u ON nr.user_id = u.id AND u.deleted = 0 WHERE n.deleted = 0',
 'row_id', '查看已发布通知公告的成员阅读时间与所属机构明细', CURRENT_TIMESTAMP - INTERVAL '15 hours'),

-- 8. 机构人数与性别统计报表
('res_sql_org_stats', 'sql:org_user_stats', '各机构人员规模与性别统计', 'SQL', 'DEFAULT', '', FALSE,
 'SELECT o.id, o.org_code, o.org_name, o.org_type, o.area_name, COUNT(u.id) AS total_users, COUNT(u.id) FILTER (WHERE u.gender = ''1'') AS male_count, COUNT(u.id) FILTER (WHERE u.gender = ''2'') AS female_count, COUNT(u.id) FILTER (WHERE u.disabled = FALSE) AS active_count, COUNT(u.id) FILTER (WHERE u.disabled = TRUE) AS disabled_count FROM slim_admin.sys_org o LEFT JOIN slim_admin.sys_user u ON o.id = u.org_id AND u.deleted = 0 WHERE o.deleted = 0 GROUP BY o.id, o.org_code, o.org_name, o.org_type, o.area_name',
 'id', '使用 COUNT FILTER 条件聚合按组织统计人数、性别分布与在用账号数', CURRENT_TIMESTAMP - INTERVAL '14 hours'),

-- 9. 角色成员与权限数汇总
('res_sql_role_stats', 'sql:role_member_stats', '角色成员数与权限数统计', 'SQL', 'DEFAULT', '', FALSE,
 'SELECT r.id, r.role_code, r.role_name, r.data_scope, r.disabled, (SELECT COUNT(DISTINCT ur.user_id) FROM slim_admin.sys_user_role ur INNER JOIN slim_admin.sys_user u ON ur.user_id = u.id AND u.deleted = 0 WHERE ur.role_id = r.id) AS member_count, (SELECT COUNT(*) FROM slim_admin.sys_role_menu rm WHERE rm.role_id = r.id) AS menu_count, (SELECT COUNT(*) FROM slim_admin.sys_role_org ro WHERE ro.role_id = r.id) AS custom_org_count FROM slim_admin.sys_role r WHERE r.deleted = 0',
 'id', '汇总每个角色当前有效成员数、已授菜单权限数及自定义数据机构数', CURRENT_TIMESTAMP - INTERVAL '13 hours'),

-- 10. 操作日志按模块聚合统计
('res_sql_oper_mod', 'sql:oper_log_module_stats', '各业务模块操作频次与耗时统计', 'SQL', 'DEFAULT', '', FALSE,
 'SELECT COALESCE(NULLIF(module, ''''), ''未分类'') AS module_name, COUNT(*) AS total_calls, COUNT(*) FILTER (WHERE status = 1) AS success_calls, COUNT(*) FILTER (WHERE status <> 1) AS fail_calls, ROUND(AVG(cost_ms)::numeric, 1) AS avg_cost_ms, MAX(cost_ms) AS max_cost_ms, MAX(oper_time) AS last_oper_time FROM slim_admin.sys_oper_log GROUP BY COALESCE(NULLIF(module, ''''), ''未分类'')',
 'module_name', '按业务模块统计接口调用量、失败数、平均耗时与峰值耗时', CURRENT_TIMESTAMP - INTERVAL '12 hours'),

-- 11. 操作日志按日活跃趋势
('res_sql_oper_daily', 'sql:oper_log_daily_trend', '每日系统操作活跃度统计', 'SQL', 'DEFAULT', '', FALSE,
 'SELECT TO_CHAR(oper_time, ''YYYY-MM-DD'') AS stat_day, COUNT(*) AS total_ops, COUNT(DISTINCT oper_username) AS active_users, COUNT(*) FILTER (WHERE status <> 1) AS error_ops, ROUND(AVG(cost_ms)::numeric, 1) AS avg_cost_ms FROM slim_admin.sys_oper_log GROUP BY TO_CHAR(oper_time, ''YYYY-MM-DD'')',
 'stat_day', '按日期维度汇总平台每日操作量、活跃账号数与异常次数', CURRENT_TIMESTAMP - INTERVAL '11 hours'),

-- 12. 用户登录频次与最近登录统计
('res_sql_login_stats', 'sql:login_log_user_stats', '账号登录频次与最近活跃统计', 'SQL', 'DEFAULT', '', FALSE,
 'SELECT username, MAX(real_name) AS real_name, COUNT(*) AS login_total, COUNT(*) FILTER (WHERE status = 1) AS success_total, COUNT(*) FILTER (WHERE status <> 1) AS fail_total, MAX(ip_addr) AS last_ip, MAX(login_time) AS last_login_time FROM slim_admin.sys_login_log WHERE username <> '''' GROUP BY username',
 'username', '按登录账号聚合统计成功/失败登录次数与最近活跃时间', CURRENT_TIMESTAMP - INTERVAL '10 hours'),

-- 13. 字典项数量统计
('res_sql_dict_stats', 'sql:dict_item_count_stats', '数据字典类型选项数量统计', 'SQL', 'DEFAULT', '', FALSE,
 'SELECT t.id, t.dict_type, t.dict_name, t.disabled, COUNT(d.id) AS item_count, COUNT(d.id) FILTER (WHERE d.disabled = FALSE) AS active_item_count, t.create_time FROM slim_admin.sys_dict_type t LEFT JOIN slim_admin.sys_dict_data d ON t.dict_type = d.dict_type AND d.deleted = 0 WHERE t.deleted = 0 GROUP BY t.id, t.dict_type, t.dict_name, t.disabled, t.create_time',
 'id', '统计每个数据字典类型下的总选项数与启用选项数', CURRENT_TIMESTAMP - INTERVAL '9 hours'),

-- 14. 文件存储分类容量统计
('res_sql_file_stats', 'sql:file_category_stats', '文件存储分类数量与容量统计', 'SQL', 'DEFAULT', '', FALSE,
 'SELECT COALESCE(NULLIF(category, ''''), ''general'') AS file_category, storage_type, COUNT(*) AS file_count, COALESCE(SUM(file_size), 0) AS total_bytes, ROUND((COALESCE(SUM(file_size), 0) / 1024.0)::numeric, 2) AS total_kb, MAX(create_time) AS last_upload_time FROM slim_admin.sys_file WHERE deleted = 0 GROUP BY COALESCE(NULLIF(category, ''''), ''general''), storage_type',
 'file_category', '按业务分类与存储介质统计附件数量及占用空间（KB）', CURRENT_TIMESTAMP - INTERVAL '8 hours'),

-- 15. 菜单层级数量统计
('res_sql_menu_stats', 'sql:menu_type_stats', '菜单权限节点层级分布统计', 'SQL', 'DEFAULT', '', FALSE,
 'SELECT menu_type, CASE menu_type WHEN ''M'' THEN ''一级目录'' WHEN ''C'' THEN ''页面菜单'' ELSE ''按钮权限'' END AS type_label, COUNT(*) AS node_count, COUNT(*) FILTER (WHERE visible = TRUE) AS visible_count, COUNT(*) FILTER (WHERE disabled = TRUE) AS disabled_count FROM slim_admin.sys_menu WHERE deleted = 0 GROUP BY menu_type',
 'menu_type', '统计系统中目录、页面菜单与按钮权限节点的分布情况', CURRENT_TIMESTAMP - INTERVAL '7 hours'),

-- 16. 上下文变量：本机构同事通讯录
('res_sql_my_colleague', 'sql:my_org_members', '本机构同事通讯录（上下文变量）', 'SQL', 'DEFAULT', '', FALSE,
 'SELECT u.id, u.username, u.real_name, u.employee_no, u.org_name, u.phone, u.email, u.gender, u.create_time FROM slim_admin.sys_user u WHERE u.deleted = 0 AND u.disabled = FALSE AND u.org_id = #{user.orgId}',
 'id', '演示 #{user.orgId} 上下文变量：自动仅查询当前登录人所属机构的启用同事', CURRENT_TIMESTAMP - INTERVAL '6 hours'),

-- 17. 上下文变量：我的操作审计日志
('res_sql_my_operlog', 'sql:my_oper_logs', '我的近期操作记录（上下文变量）', 'SQL', 'DEFAULT', '', FALSE,
 'SELECT id, module, action, http_method, request_url, oper_ip, status, cost_ms, oper_time FROM slim_admin.sys_oper_log WHERE oper_username = #{user.username}',
 'id', '演示 #{user.username} 上下文变量：查询当前登录账号自身的操作日志', CURRENT_TIMESTAMP - INTERVAL '5 hours'),

-- 18. 上下文变量 + NOT EXISTS：当前用户未读公告
('res_sql_my_unread', 'sql:my_unread_notices', '我的未读公告清单（上下文变量）', 'SQL', 'DEFAULT', '', FALSE,
 'SELECT n.id, n.title, n.notice_type, n.target_scope, n.publish_time, n.create_by FROM slim_admin.sys_notice n WHERE n.deleted = 0 AND n.status = ''PUBLISHED'' AND NOT EXISTS (SELECT 1 FROM slim_admin.sys_notice_read nr WHERE nr.notice_id = n.id AND nr.user_id = #{user.id})',
 'id', '演示 #{user.id} + NOT EXISTS：筛选当前登录人尚未阅读的已发布公告', CURRENT_TIMESTAMP - INTERVAL '4 hours'),

-- 19. WITH CTE + CASE WHEN：慢接口分级排查
('res_sql_slow_oper', 'sql:slow_oper_top', '接口耗时分级排查清单（CTE）', 'SQL', 'DEFAULT', '', FALSE,
 'WITH ranked_ops AS (SELECT id, module, action, http_method, request_url, oper_username, cost_ms, status, oper_time, CASE WHEN cost_ms >= 500 THEN ''极慢'' WHEN cost_ms >= 150 THEN ''偏慢'' ELSE ''正常'' END AS perf_level FROM slim_admin.sys_oper_log) SELECT id, module, action, http_method, request_url, oper_username, cost_ms, perf_level, status, oper_time FROM ranked_ops',
 'id', '演示 WITH 公用表表达式与 CASE WHEN 耗时分级标注，适合性能巡检', CURRENT_TIMESTAMP - INTERVAL '3 hours'),

-- 20. 异常账号巡检（禁用或无角色）
('res_sql_abnormal_usr', 'sql:abnormal_user_audit', '异常账号巡检（禁用或未赋权）', 'SQL', 'DEFAULT', '', FALSE,
 'SELECT u.id, u.username, u.real_name, u.org_name, u.phone, u.disabled, COUNT(ur.role_id) AS role_count, CASE WHEN u.disabled = TRUE THEN ''已禁用'' WHEN COUNT(ur.role_id) = 0 THEN ''未分配角色'' ELSE ''正常'' END AS audit_flag, u.create_time FROM slim_admin.sys_user u LEFT JOIN slim_admin.sys_user_role ur ON u.id = ur.user_id WHERE u.deleted = 0 GROUP BY u.id, u.username, u.real_name, u.org_name, u.phone, u.disabled, u.create_time HAVING u.disabled = TRUE OR COUNT(ur.role_id) = 0',
 'id', '使用 GROUP BY + HAVING 巡检已停用账号或未绑定任何角色的孤立账号', CURRENT_TIMESTAMP - INTERVAL '2 hours'),

-- 21. 窗口函数：机构人数排名分析
('res_sql_org_rank', 'sql:org_rank_by_headcount', '机构人员规模排名分析（窗口函数）', 'SQL', 'DEFAULT', '', FALSE,
 'WITH org_cnt AS (SELECT o.id, o.org_code, o.org_name, o.org_type, COUNT(u.id) AS user_count FROM slim_admin.sys_org o LEFT JOIN slim_admin.sys_user u ON o.id = u.org_id AND u.deleted = 0 WHERE o.deleted = 0 GROUP BY o.id, o.org_code, o.org_name, o.org_type) SELECT id, org_code, org_name, org_type, user_count, DENSE_RANK() OVER (ORDER BY user_count DESC) AS headcount_rank, ROUND((user_count * 100.0 / NULLIF(SUM(user_count) OVER (), 0))::numeric, 1) AS ratio_pct FROM org_cnt',
 'id', '演示 DENSE_RANK 与 SUM() OVER() 窗口函数，输出各机构人数排名及占比', CURRENT_TIMESTAMP - INTERVAL '1 hour')
ON CONFLICT (res_code) DO NOTHING;

-- 为上述 21 条 SQL 脚本写入完整输出字段元数据（幂等）
INSERT INTO slim_admin.cmpt_resource_field (id, res_id, field_name, field_label, data_type, jdbc_type, field_length, is_pk, default_op, sort_no) VALUES
-- res_sql_user_role
('rf_ur_1', 'res_sql_user_role', 'id',          '用户ID',     'STRING',   'VARCHAR',   32,  TRUE,  'EQ',      1),
('rf_ur_2', 'res_sql_user_role', 'username',    '登录账号',   'STRING',   'VARCHAR',   64,  FALSE, 'LIKE',    2),
('rf_ur_3', 'res_sql_user_role', 'real_name',   '姓名',       'STRING',   'VARCHAR',   64,  FALSE, 'LIKE',    3),
('rf_ur_4', 'res_sql_user_role', 'employee_no', '工号',       'STRING',   'VARCHAR',   32,  FALSE, 'LIKE',    4),
('rf_ur_5', 'res_sql_user_role', 'org_name',    '所属机构',   'STRING',   'VARCHAR',   160, FALSE, 'LIKE',    5),
('rf_ur_6', 'res_sql_user_role', 'phone',       '手机号',     'STRING',   'VARCHAR',   32,  FALSE, 'LIKE',    6),
('rf_ur_7', 'res_sql_user_role', 'disabled',    '是否禁用',   'BOOLEAN',  'BOOL',      1,   FALSE, 'EQ',      7),
('rf_ur_8', 'res_sql_user_role', 'role_names',  '已分配角色', 'STRING',   'TEXT',      0,   FALSE, 'LIKE',    8),
('rf_ur_9', 'res_sql_user_role', 'role_count',  '角色数',     'NUMBER',   'INT8',      0,   FALSE, 'EQ',      9),
('rf_ur_10','res_sql_user_role', 'create_time', '创建时间',   'DATETIME', 'TIMESTAMP', 0,   FALSE, 'BETWEEN', 10),
-- res_sql_org_parent
('rf_op_1', 'res_sql_org_parent', 'id',              '机构ID',   'STRING',   'VARCHAR',   32,  TRUE,  'EQ',      1),
('rf_op_2', 'res_sql_org_parent', 'org_code',        '机构编码', 'STRING',   'VARCHAR',   64,  FALSE, 'LIKE',    2),
('rf_op_3', 'res_sql_org_parent', 'org_name',        '机构名称', 'STRING',   'VARCHAR',   160, FALSE, 'LIKE',    3),
('rf_op_4', 'res_sql_org_parent', 'parent_org_name', '上级机构', 'STRING',   'VARCHAR',   160, FALSE, 'LIKE',    4),
('rf_op_5', 'res_sql_org_parent', 'org_type',        '机构类型', 'STRING',   'VARCHAR',   64,  FALSE, 'EQ',      5),
('rf_op_6', 'res_sql_org_parent', 'area_name',       '所属区域', 'STRING',   'VARCHAR',   128, FALSE, 'LIKE',    6),
('rf_op_7', 'res_sql_org_parent', 'short_name',      '机构简称', 'STRING',   'VARCHAR',   64,  FALSE, 'LIKE',    7),
('rf_op_8', 'res_sql_org_parent', 'disabled',        '是否停用', 'BOOLEAN',  'BOOL',      1,   FALSE, 'EQ',      8),
('rf_op_9', 'res_sql_org_parent', 'sort_no',         '排序号',   'NUMBER',   'INT4',      0,   FALSE, 'EQ',      9),
('rf_op_10','res_sql_org_parent', 'create_time',     '创建时间', 'DATETIME', 'TIMESTAMP', 0,   FALSE, 'BETWEEN', 10),
-- res_sql_role_menu
('rf_rm_1', 'res_sql_role_menu', 'row_id',     '行主键',   'STRING', 'VARCHAR', 65,  TRUE,  'EQ',   1),
('rf_rm_2', 'res_sql_role_menu', 'role_code',  '角色编码', 'STRING', 'VARCHAR', 64,  FALSE, 'LIKE', 2),
('rf_rm_3', 'res_sql_role_menu', 'role_name',  '角色名称', 'STRING', 'VARCHAR', 128, FALSE, 'LIKE', 3),
('rf_rm_4', 'res_sql_role_menu', 'data_scope', '数据范围', 'STRING', 'VARCHAR', 8,   FALSE, 'EQ',   4),
('rf_rm_5', 'res_sql_role_menu', 'menu_type',  '节点类型', 'STRING', 'VARCHAR', 8,   FALSE, 'EQ',   5),
('rf_rm_6', 'res_sql_role_menu', 'menu_name',  '菜单名称', 'STRING', 'VARCHAR', 128, FALSE, 'LIKE', 6),
('rf_rm_7', 'res_sql_role_menu', 'path',       '路由地址', 'STRING', 'VARCHAR', 256, FALSE, 'LIKE', 7),
('rf_rm_8', 'res_sql_role_menu', 'perm_code',  '权限标识', 'STRING', 'VARCHAR', 128, FALSE, 'LIKE', 8),
-- res_sql_dict_full
('rf_df_1', 'res_sql_dict_full', 'id',         '字典项ID', 'STRING',  'VARCHAR', 32,  TRUE,  'EQ',   1),
('rf_df_2', 'res_sql_dict_full', 'dict_name',  '字典名称', 'STRING',  'VARCHAR', 128, FALSE, 'LIKE', 2),
('rf_df_3', 'res_sql_dict_full', 'dict_type',  '类型编码', 'STRING',  'VARCHAR', 128, FALSE, 'LIKE', 3),
('rf_df_4', 'res_sql_dict_full', 'dict_label', '显示标签', 'STRING',  'VARCHAR', 128, FALSE, 'LIKE', 4),
('rf_df_5', 'res_sql_dict_full', 'dict_value', '字典键值', 'STRING',  'VARCHAR', 128, FALSE, 'EQ',   5),
('rf_df_6', 'res_sql_dict_full', 'tag_type',   '标签样式', 'STRING',  'VARCHAR', 32,  FALSE, 'EQ',   6),
('rf_df_7', 'res_sql_dict_full', 'sort_no',    '排序号',   'NUMBER',  'INT4',    0,   FALSE, 'EQ',   7),
('rf_df_8', 'res_sql_dict_full', 'is_default', '是否默认', 'BOOLEAN', 'BOOL',    1,   FALSE, 'EQ',   8),
('rf_df_9', 'res_sql_dict_full', 'disabled',   '是否停用', 'BOOLEAN', 'BOOL',    1,   FALSE, 'EQ',   9),
('rf_df_10','res_sql_dict_full', 'remark',     '备注',     'STRING',  'TEXT',    0,   FALSE, 'LIKE', 10),
-- res_sql_lstab_res
('rf_lr_1', 'res_sql_lstab_res', 'id',            '模型ID',     'STRING',   'VARCHAR',   32,  TRUE,  'EQ',      1),
('rf_lr_2', 'res_sql_lstab_res', 'list_code',     '列表编码',   'STRING',   'VARCHAR',   128, FALSE, 'LIKE',    2),
('rf_lr_3', 'res_sql_lstab_res', 'list_name',     '列表名称',   'STRING',   'VARCHAR',   128, FALSE, 'LIKE',    3),
('rf_lr_4', 'res_sql_lstab_res', 'res_type',      '资源类型',   'STRING',   'VARCHAR',   16,  FALSE, 'EQ',      4),
('rf_lr_5', 'res_sql_lstab_res', 'res_code',      '资源编码',   'STRING',   'VARCHAR',   128, FALSE, 'LIKE',    5),
('rf_lr_6', 'res_sql_lstab_res', 'res_name',      '资源名称',   'STRING',   'VARCHAR',   128, FALSE, 'LIKE',    6),
('rf_lr_7', 'res_sql_lstab_res', 'ds_name',       '所属数据源', 'STRING',   'VARCHAR',   128, FALSE, 'LIKE',    7),
('rf_lr_8', 'res_sql_lstab_res', 'page_size',     '默认页大小', 'NUMBER',   'INT4',      0,   FALSE, 'EQ',      8),
('rf_lr_9', 'res_sql_lstab_res', 'enable_export', '允许导出',   'BOOLEAN',  'BOOL',      1,   FALSE, 'EQ',      9),
('rf_lr_10','res_sql_lstab_res', 'disabled',      '是否停用',   'BOOLEAN',  'BOOL',      1,   FALSE, 'EQ',      10),
('rf_lr_11','res_sql_lstab_res', 'create_time',   '创建时间',   'DATETIME', 'TIMESTAMP', 0,   FALSE, 'BETWEEN', 11),
-- res_sql_notice_read
('rf_nr_1', 'res_sql_notice_read', 'row_id',       '行主键',   'STRING',   'VARCHAR',   65,  TRUE,  'EQ',      1),
('rf_nr_2', 'res_sql_notice_read', 'title',        '公告标题', 'STRING',   'VARCHAR',   256, FALSE, 'LIKE',    2),
('rf_nr_3', 'res_sql_notice_read', 'notice_type',  '公告类型', 'STRING',   'VARCHAR',   16,  FALSE, 'EQ',      3),
('rf_nr_4', 'res_sql_notice_read', 'status',       '发布状态', 'STRING',   'VARCHAR',   16,  FALSE, 'EQ',      4),
('rf_nr_5', 'res_sql_notice_read', 'publish_time', '发布时间', 'DATETIME', 'TIMESTAMP', 0,   FALSE, 'BETWEEN', 5),
('rf_nr_6', 'res_sql_notice_read', 'username',     '已读账号', 'STRING',   'VARCHAR',   64,  FALSE, 'LIKE',    6),
('rf_nr_7', 'res_sql_notice_read', 'real_name',    '已读姓名', 'STRING',   'VARCHAR',   64,  FALSE, 'LIKE',    7),
('rf_nr_8', 'res_sql_notice_read', 'org_name',     '所属机构', 'STRING',   'VARCHAR',   160, FALSE, 'LIKE',    8),
('rf_nr_9', 'res_sql_notice_read', 'read_time',    '阅读时间', 'DATETIME', 'TIMESTAMP', 0,   FALSE, 'BETWEEN', 9),
-- res_sql_org_stats
('rf_os_1', 'res_sql_org_stats', 'id',             '机构ID',   'STRING', 'VARCHAR', 32,  TRUE,  'EQ',   1),
('rf_os_2', 'res_sql_org_stats', 'org_code',       '机构编码', 'STRING', 'VARCHAR', 64,  FALSE, 'LIKE', 2),
('rf_os_3', 'res_sql_org_stats', 'org_name',       '机构名称', 'STRING', 'VARCHAR', 160, FALSE, 'LIKE', 3),
('rf_os_4', 'res_sql_org_stats', 'org_type',       '机构类型', 'STRING', 'VARCHAR', 64,  FALSE, 'EQ',   4),
('rf_os_5', 'res_sql_org_stats', 'area_name',      '所属区域', 'STRING', 'VARCHAR', 128, FALSE, 'LIKE', 5),
('rf_os_6', 'res_sql_org_stats', 'total_users',    '总人数',   'NUMBER', 'INT8',    0,   FALSE, 'EQ',   6),
('rf_os_7', 'res_sql_org_stats', 'male_count',     '男性人数', 'NUMBER', 'INT8',    0,   FALSE, 'EQ',   7),
('rf_os_8', 'res_sql_org_stats', 'female_count',   '女性人数', 'NUMBER', 'INT8',    0,   FALSE, 'EQ',   8),
('rf_os_9', 'res_sql_org_stats', 'active_count',   '正常账号', 'NUMBER', 'INT8',    0,   FALSE, 'EQ',   9),
('rf_os_10','res_sql_org_stats', 'disabled_count', '禁用账号', 'NUMBER', 'INT8',    0,   FALSE, 'EQ',   10),
-- res_sql_role_stats
('rf_rs_1', 'res_sql_role_stats', 'id',               '角色ID',       'STRING',  'VARCHAR', 32,  TRUE,  'EQ',   1),
('rf_rs_2', 'res_sql_role_stats', 'role_code',        '角色编码',     'STRING',  'VARCHAR', 64,  FALSE, 'LIKE', 2),
('rf_rs_3', 'res_sql_role_stats', 'role_name',        '角色名称',     'STRING',  'VARCHAR', 128, FALSE, 'LIKE', 3),
('rf_rs_4', 'res_sql_role_stats', 'data_scope',       '数据范围',     'STRING',  'VARCHAR', 8,   FALSE, 'EQ',   4),
('rf_rs_5', 'res_sql_role_stats', 'disabled',         '是否停用',     'BOOLEAN', 'BOOL',    1,   FALSE, 'EQ',   5),
('rf_rs_6', 'res_sql_role_stats', 'member_count',     '成员人数',     'NUMBER',  'INT8',    0,   FALSE, 'EQ',   6),
('rf_rs_7', 'res_sql_role_stats', 'menu_count',       '已授权限数',   'NUMBER',  'INT8',    0,   FALSE, 'EQ',   7),
('rf_rs_8', 'res_sql_role_stats', 'custom_org_count', '自定义机构数', 'NUMBER',  'INT8',    0,   FALSE, 'EQ',   8),
-- res_sql_oper_mod
('rf_om_1', 'res_sql_oper_mod', 'module_name',    '业务模块',   'STRING',   'VARCHAR',   128, TRUE,  'LIKE',    1),
('rf_om_2', 'res_sql_oper_mod', 'total_calls',    '总调用次数', 'NUMBER',   'INT8',      0,   FALSE, 'EQ',      2),
('rf_om_3', 'res_sql_oper_mod', 'success_calls',  '成功次数',   'NUMBER',   'INT8',      0,   FALSE, 'EQ',      3),
('rf_om_4', 'res_sql_oper_mod', 'fail_calls',     '失败次数',   'NUMBER',   'INT8',      0,   FALSE, 'EQ',      4),
('rf_om_5', 'res_sql_oper_mod', 'avg_cost_ms',    '平均耗时ms', 'NUMBER',   'NUMERIC',   0,   FALSE, 'EQ',      5),
('rf_om_6', 'res_sql_oper_mod', 'max_cost_ms',    '峰值耗时ms', 'NUMBER',   'INT8',      0,   FALSE, 'EQ',      6),
('rf_om_7', 'res_sql_oper_mod', 'last_oper_time', '最近操作',   'DATETIME', 'TIMESTAMP', 0,   FALSE, 'BETWEEN', 7),
-- res_sql_oper_daily
('rf_od_1', 'res_sql_oper_daily', 'stat_day',     '统计日期',   'STRING', 'VARCHAR', 16, TRUE,  'EQ', 1),
('rf_od_2', 'res_sql_oper_daily', 'total_ops',    '总操作数',   'NUMBER', 'INT8',    0,  FALSE, 'EQ', 2),
('rf_od_3', 'res_sql_oper_daily', 'active_users', '活跃人数',   'NUMBER', 'INT8',    0,  FALSE, 'EQ', 3),
('rf_od_4', 'res_sql_oper_daily', 'error_ops',    '异常次数',   'NUMBER', 'INT8',    0,  FALSE, 'EQ', 4),
('rf_od_5', 'res_sql_oper_daily', 'avg_cost_ms',  '平均耗时ms', 'NUMBER', 'NUMERIC', 0,  FALSE, 'EQ', 5),
-- res_sql_login_stats
('rf_ls_1', 'res_sql_login_stats', 'username',        '登录账号', 'STRING',   'VARCHAR',   64, TRUE,  'LIKE',    1),
('rf_ls_2', 'res_sql_login_stats', 'real_name',       '姓名',     'STRING',   'VARCHAR',   64, FALSE, 'LIKE',    2),
('rf_ls_3', 'res_sql_login_stats', 'login_total',     '登录总次', 'NUMBER',   'INT8',      0,  FALSE, 'EQ',      3),
('rf_ls_4', 'res_sql_login_stats', 'success_total',   '成功次数', 'NUMBER',   'INT8',      0,  FALSE, 'EQ',      4),
('rf_ls_5', 'res_sql_login_stats', 'fail_total',      '失败次数', 'NUMBER',   'INT8',      0,  FALSE, 'EQ',      5),
('rf_ls_6', 'res_sql_login_stats', 'last_ip',         '最近IP',   'STRING',   'VARCHAR',   64, FALSE, 'LIKE',    6),
('rf_ls_7', 'res_sql_login_stats', 'last_login_time', '最近登录', 'DATETIME', 'TIMESTAMP', 0,  FALSE, 'BETWEEN', 7),
-- res_sql_dict_stats
('rf_ds_1', 'res_sql_dict_stats', 'id',                '字典ID',     'STRING',   'VARCHAR',   32,  TRUE,  'EQ',      1),
('rf_ds_2', 'res_sql_dict_stats', 'dict_type',         '字典编码',   'STRING',   'VARCHAR',   128, FALSE, 'LIKE',    2),
('rf_ds_3', 'res_sql_dict_stats', 'dict_name',         '字典名称',   'STRING',   'VARCHAR',   128, FALSE, 'LIKE',    3),
('rf_ds_4', 'res_sql_dict_stats', 'disabled',          '是否停用',   'BOOLEAN',  'BOOL',      1,   FALSE, 'EQ',      4),
('rf_ds_5', 'res_sql_dict_stats', 'item_count',        '总选项数',   'NUMBER',   'INT8',      0,   FALSE, 'EQ',      5),
('rf_ds_6', 'res_sql_dict_stats', 'active_item_count', '启用选项数', 'NUMBER',   'INT8',      0,   FALSE, 'EQ',      6),
('rf_ds_7', 'res_sql_dict_stats', 'create_time',       '创建时间',   'DATETIME', 'TIMESTAMP', 0,   FALSE, 'BETWEEN', 7),
-- res_sql_file_stats
('rf_fs_1', 'res_sql_file_stats', 'file_category',    '文件分类', 'STRING',   'VARCHAR',   64, TRUE,  'LIKE',    1),
('rf_fs_2', 'res_sql_file_stats', 'storage_type',     '存储方式', 'STRING',   'VARCHAR',   16, FALSE, 'EQ',      2),
('rf_fs_3', 'res_sql_file_stats', 'file_count',       '文件数量', 'NUMBER',   'INT8',      0,  FALSE, 'EQ',      3),
('rf_fs_4', 'res_sql_file_stats', 'total_bytes',      '总字节数', 'NUMBER',   'INT8',      0,  FALSE, 'EQ',      4),
('rf_fs_5', 'res_sql_file_stats', 'total_kb',         '总大小KB', 'NUMBER',   'NUMERIC',   0,  FALSE, 'EQ',      5),
('rf_fs_6', 'res_sql_file_stats', 'last_upload_time', '最近上传', 'DATETIME', 'TIMESTAMP', 0,  FALSE, 'BETWEEN', 6),
-- res_sql_menu_stats
('rf_ms_1', 'res_sql_menu_stats', 'menu_type',      '类型编码', 'STRING', 'VARCHAR', 8,  TRUE,  'EQ', 1),
('rf_ms_2', 'res_sql_menu_stats', 'type_label',     '节点层级', 'STRING', 'VARCHAR', 32, FALSE, 'EQ', 2),
('rf_ms_3', 'res_sql_menu_stats', 'node_count',     '节点总数', 'NUMBER', 'INT8',    0,  FALSE, 'EQ', 3),
('rf_ms_4', 'res_sql_menu_stats', 'visible_count',  '可见数量', 'NUMBER', 'INT8',    0,  FALSE, 'EQ', 4),
('rf_ms_5', 'res_sql_menu_stats', 'disabled_count', '停用数量', 'NUMBER', 'INT8',    0,  FALSE, 'EQ', 5),
-- res_sql_my_colleague
('rf_mc_1', 'res_sql_my_colleague', 'id',          '用户ID',   'STRING',   'VARCHAR',   32,  TRUE,  'EQ',      1),
('rf_mc_2', 'res_sql_my_colleague', 'username',    '登录账号', 'STRING',   'VARCHAR',   64,  FALSE, 'LIKE',    2),
('rf_mc_3', 'res_sql_my_colleague', 'real_name',   '姓名',     'STRING',   'VARCHAR',   64,  FALSE, 'LIKE',    3),
('rf_mc_4', 'res_sql_my_colleague', 'employee_no', '工号',     'STRING',   'VARCHAR',   32,  FALSE, 'LIKE',    4),
('rf_mc_5', 'res_sql_my_colleague', 'org_name',    '所属机构', 'STRING',   'VARCHAR',   160, FALSE, 'LIKE',    5),
('rf_mc_6', 'res_sql_my_colleague', 'phone',       '手机号',   'STRING',   'VARCHAR',   32,  FALSE, 'LIKE',    6),
('rf_mc_7', 'res_sql_my_colleague', 'email',       '邮箱',     'STRING',   'VARCHAR',   128, FALSE, 'LIKE',    7),
('rf_mc_8', 'res_sql_my_colleague', 'gender',      '性别',     'STRING',   'VARCHAR',   8,   FALSE, 'EQ',      8),
('rf_mc_9', 'res_sql_my_colleague', 'create_time', '入职时间', 'DATETIME', 'TIMESTAMP', 0,   FALSE, 'BETWEEN', 9),
-- res_sql_my_operlog
('rf_mo_1', 'res_sql_my_operlog', 'id',          '日志ID',   'STRING',   'VARCHAR',   32,  TRUE,  'EQ',      1),
('rf_mo_2', 'res_sql_my_operlog', 'module',      '业务模块', 'STRING',   'VARCHAR',   128, FALSE, 'LIKE',    2),
('rf_mo_3', 'res_sql_my_operlog', 'action',      '操作动作', 'STRING',   'VARCHAR',   128, FALSE, 'LIKE',    3),
('rf_mo_4', 'res_sql_my_operlog', 'http_method', '请求方式', 'STRING',   'VARCHAR',   16,  FALSE, 'EQ',      4),
('rf_mo_5', 'res_sql_my_operlog', 'request_url', '请求路径', 'STRING',   'VARCHAR',   512, FALSE, 'LIKE',    5),
('rf_mo_6', 'res_sql_my_operlog', 'oper_ip',     '操作IP',   'STRING',   'VARCHAR',   64,  FALSE, 'LIKE',    6),
('rf_mo_7', 'res_sql_my_operlog', 'status',      '状态',     'NUMBER',   'INT2',      0,   FALSE, 'EQ',      7),
('rf_mo_8', 'res_sql_my_operlog', 'cost_ms',     '耗时(ms)', 'NUMBER',   'INT8',      0,   FALSE, 'EQ',      8),
('rf_mo_9', 'res_sql_my_operlog', 'oper_time',   '操作时间', 'DATETIME', 'TIMESTAMP', 0,   FALSE, 'BETWEEN', 9),
-- res_sql_my_unread
('rf_mu_1', 'res_sql_my_unread', 'id',           '公告ID',   'STRING',   'VARCHAR',   32,  TRUE,  'EQ',      1),
('rf_mu_2', 'res_sql_my_unread', 'title',        '公告标题', 'STRING',   'VARCHAR',   256, FALSE, 'LIKE',    2),
('rf_mu_3', 'res_sql_my_unread', 'notice_type',  '公告类型', 'STRING',   'VARCHAR',   16,  FALSE, 'EQ',      3),
('rf_mu_4', 'res_sql_my_unread', 'target_scope', '发布范围', 'STRING',   'VARCHAR',   16,  FALSE, 'EQ',      4),
('rf_mu_5', 'res_sql_my_unread', 'publish_time', '发布时间', 'DATETIME', 'TIMESTAMP', 0,   FALSE, 'BETWEEN', 5),
('rf_mu_6', 'res_sql_my_unread', 'create_by',    '发布人',   'STRING',   'VARCHAR',   64,  FALSE, 'LIKE',    6),
-- res_sql_slow_oper
('rf_so_1', 'res_sql_slow_oper', 'id',            '日志ID',   'STRING',   'VARCHAR',   32,  TRUE,  'EQ',      1),
('rf_so_2', 'res_sql_slow_oper', 'module',        '业务模块', 'STRING',   'VARCHAR',   128, FALSE, 'LIKE',    2),
('rf_so_3', 'res_sql_slow_oper', 'action',        '操作动作', 'STRING',   'VARCHAR',   128, FALSE, 'LIKE',    3),
('rf_so_4', 'res_sql_slow_oper', 'http_method',   '请求方式', 'STRING',   'VARCHAR',   16,  FALSE, 'EQ',      4),
('rf_so_5', 'res_sql_slow_oper', 'request_url',   '请求路径', 'STRING',   'VARCHAR',   512, FALSE, 'LIKE',    5),
('rf_so_6', 'res_sql_slow_oper', 'oper_username', '操作账号', 'STRING',   'VARCHAR',   64,  FALSE, 'LIKE',    6),
('rf_so_7', 'res_sql_slow_oper', 'cost_ms',       '耗时(ms)', 'NUMBER',   'INT8',      0,   FALSE, 'EQ',      7),
('rf_so_8', 'res_sql_slow_oper', 'perf_level',    '耗时等级', 'STRING',   'VARCHAR',   16,  FALSE, 'EQ',      8),
('rf_so_9', 'res_sql_slow_oper', 'status',        '执行状态', 'NUMBER',   'INT2',      0,   FALSE, 'EQ',      9),
('rf_so_10','res_sql_slow_oper', 'oper_time',     '操作时间', 'DATETIME', 'TIMESTAMP', 0,   FALSE, 'BETWEEN', 10),
-- res_sql_abnormal_usr
('rf_au_1', 'res_sql_abnormal_usr', 'id',          '用户ID',   'STRING',   'VARCHAR',   32,  TRUE,  'EQ',      1),
('rf_au_2', 'res_sql_abnormal_usr', 'username',    '登录账号', 'STRING',   'VARCHAR',   64,  FALSE, 'LIKE',    2),
('rf_au_3', 'res_sql_abnormal_usr', 'real_name',   '姓名',     'STRING',   'VARCHAR',   64,  FALSE, 'LIKE',    3),
('rf_au_4', 'res_sql_abnormal_usr', 'org_name',    '所属机构', 'STRING',   'VARCHAR',   160, FALSE, 'LIKE',    4),
('rf_au_5', 'res_sql_abnormal_usr', 'phone',       '手机号',   'STRING',   'VARCHAR',   32,  FALSE, 'LIKE',    5),
('rf_au_6', 'res_sql_abnormal_usr', 'disabled',    '是否禁用', 'BOOLEAN',  'BOOL',      1,   FALSE, 'EQ',      6),
('rf_au_7', 'res_sql_abnormal_usr', 'role_count',  '角色数',   'NUMBER',   'INT8',      0,   FALSE, 'EQ',      7),
('rf_au_8', 'res_sql_abnormal_usr', 'audit_flag',  '异常原因', 'STRING',   'VARCHAR',   32,  FALSE, 'EQ',      8),
('rf_au_9', 'res_sql_abnormal_usr', 'create_time', '创建时间', 'DATETIME', 'TIMESTAMP', 0,   FALSE, 'BETWEEN', 9),
-- res_sql_org_rank
('rf_or_1', 'res_sql_org_rank', 'id',             '机构ID',   'STRING', 'VARCHAR', 32,  TRUE,  'EQ',   1),
('rf_or_2', 'res_sql_org_rank', 'org_code',       '机构编码', 'STRING', 'VARCHAR', 64,  FALSE, 'LIKE', 2),
('rf_or_3', 'res_sql_org_rank', 'org_name',       '机构名称', 'STRING', 'VARCHAR', 160, FALSE, 'LIKE', 3),
('rf_or_4', 'res_sql_org_rank', 'org_type',       '机构类型', 'STRING', 'VARCHAR', 64,  FALSE, 'EQ',   4),
('rf_or_5', 'res_sql_org_rank', 'user_count',     '机构人数', 'NUMBER', 'INT8',    0,   FALSE, 'EQ',   5),
('rf_or_6', 'res_sql_org_rank', 'headcount_rank', '规模排名', 'NUMBER', 'INT8',    0,   FALSE, 'EQ',   6),
('rf_or_7', 'res_sql_org_rank', 'ratio_pct',      '人数占比%', 'NUMBER', 'NUMERIC', 0,   FALSE, 'EQ',   7)
ON CONFLICT (id) DO NOTHING;


-- ============================================================================
-- 三、低代码列表模型（cmpt_lstab）丰富示例（含已有 2 套，共 8 套开箱即用模型，幂等）
-- ============================================================================
INSERT INTO slim_admin.cmpt_lstab (
    id, list_code, list_name, res_id, row_key,
    show_search, query_cols, show_index, show_selection, show_pager,
    page_size, page_sizes, default_sort_field, default_sort_order,
    enable_export, oper_col_width, fixed_oper, disabled, remark, create_time
) VALUES
('lt_demo_user_role',  'demo:user-role:sql',      '用户角色聚合台账',     'res_sql_user_role',    'id', TRUE, 4, TRUE, TRUE,  TRUE, 20, '10,20,50,100', 'create_time',    'DESC', TRUE, 110, TRUE, FALSE, '基于多表聚合 SQL 展示每位用户的全部角色、角色数量与状态筛选', CURRENT_TIMESTAMP - INTERVAL '6 hours'),
('lt_demo_org_stats',  'demo:org-stats:sql',      '机构人员规模统计',     'res_sql_org_stats',    'id', TRUE, 4, TRUE, FALSE, TRUE, 20, '10,20,50,100', 'total_users',    'DESC', TRUE, 0,   TRUE, FALSE, '按组织机构汇总总人数、男女分布与启停账号数统计报表',         CURRENT_TIMESTAMP - INTERVAL '5 hours'),
('lt_demo_org_rank',   'demo:org-rank:sql',       '机构人数排名分析',     'res_sql_org_rank',     'id', TRUE, 4, TRUE, FALSE, TRUE, 20, '10,20,50,100', 'headcount_rank', 'ASC',  TRUE, 0,   TRUE, FALSE, '基于窗口函数 DENSE_RANK 输出各机构人数排名及全员占比',       CURRENT_TIMESTAMP - INTERVAL '4 hours'),
('lt_demo_oper_audit', 'demo:oper-audit:sql',     '接口耗时分级巡检',     'res_sql_slow_oper',    'id', TRUE, 4, TRUE, FALSE, TRUE, 20, '10,20,50,100', 'oper_time',      'DESC', TRUE, 110, TRUE, FALSE, '基于 CTE 耗时分级规则对系统操作日志进行慢接口巡检',         CURRENT_TIMESTAMP - INTERVAL '3 hours'),
('lt_demo_colleagues', 'demo:my-colleagues:sql',  '本机构同事通讯录',     'res_sql_my_colleague', 'id', TRUE, 4, TRUE, FALSE, TRUE, 20, '10,20,50,100', 'create_time',    'DESC', TRUE, 0,   TRUE, FALSE, '演示 #{user.orgId} 上下文变量，自动只展示当前登录人同机构同事', CURRENT_TIMESTAMP - INTERVAL '2 hours'),
('lt_demo_abnormal',   'demo:abnormal-users:sql', '异常账号巡检清单',     'res_sql_abnormal_usr', 'id', TRUE, 4, TRUE, TRUE,  TRUE, 20, '10,20,50,100', 'create_time',    'DESC', TRUE, 110, TRUE, FALSE, '自动巡检已禁用或未分配角色的异常账号，便于安全治理',         CURRENT_TIMESTAMP - INTERVAL '1 hour')
ON CONFLICT (list_code) DO NOTHING;

INSERT INTO slim_admin.cmpt_lstab_field (
    id, lstab_id, field_usage, field_name, label, visible, sort_no,
    width, min_width, align, fixed, sortable, exportable,
    render_type, dict_type, static_options, format_expr,
    query_op, control_type, default_value, placeholder
) VALUES
-- 1. lt_demo_user_role（用户角色聚合台账）
('lf_ur_c1', 'lt_demo_user_role', 'COLUMN', 'username',    '登录账号',   TRUE, 1, '125', '',    'left',   '', TRUE,  TRUE, 'TEXT',     '', '', '', 'LIKE', 'INPUT', '', ''),
('lf_ur_c2', 'lt_demo_user_role', 'COLUMN', 'real_name',   '姓名',       TRUE, 2, '110', '',    'left',   '', TRUE,  TRUE, 'TEXT',     '', '', '', 'LIKE', 'INPUT', '', ''),
('lf_ur_c3', 'lt_demo_user_role', 'COLUMN', 'employee_no', '工号',       TRUE, 3, '100', '',    'center', '', FALSE, TRUE, 'TEXT',     '', '', '', 'LIKE', 'INPUT', '', ''),
('lf_ur_c4', 'lt_demo_user_role', 'COLUMN', 'org_name',    '所属机构',   TRUE, 4, '',    '150', 'left',   '', FALSE, TRUE, 'TEXT',     '', '', '', 'LIKE', 'INPUT', '', ''),
('lf_ur_c5', 'lt_demo_user_role', 'COLUMN', 'role_names',  '已分配角色', TRUE, 5, '',    '200', 'left',   '', FALSE, TRUE, 'TEXT',     '', '', '', 'LIKE', 'INPUT', '', ''),
('lf_ur_c6', 'lt_demo_user_role', 'COLUMN', 'role_count',  '角色数',     TRUE, 6, '85',  '',    'center', '', TRUE,  TRUE, 'NUMBER',   '', '', '', 'EQ',   'INPUT', '', ''),
('lf_ur_c7', 'lt_demo_user_role', 'COLUMN', 'phone',       '手机号',     TRUE, 7, '130', '',    'center', '', FALSE, TRUE, 'TEXT',     '', '', '', 'LIKE', 'INPUT', '', ''),
('lf_ur_c8', 'lt_demo_user_role', 'COLUMN', 'disabled',    '账号状态',   TRUE, 8, '95',  '',    'center', '', FALSE, TRUE, 'TAG',      '', '[{"label":"正常","value":"false","tagType":"success"},{"label":"已禁用","value":"true","tagType":"danger"}]', '', 'EQ', 'SELECT', '', ''),
('lf_ur_c9', 'lt_demo_user_role', 'COLUMN', 'create_time', '创建时间',   TRUE, 9, '170', '',    'center', '', TRUE,  TRUE, 'DATETIME', '', '', 'YYYY-MM-DD HH:mm:ss', 'BETWEEN', 'DATE_RANGE', '', ''),
('lf_ur_q1', 'lt_demo_user_role', 'QUERY',  'username',    '登录账号',   TRUE, 1, '', '', 'left', '', FALSE, FALSE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '请输入登录账号'),
('lf_ur_q2', 'lt_demo_user_role', 'QUERY',  'real_name',   '姓名',       TRUE, 2, '', '', 'left', '', FALSE, FALSE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '请输入姓名'),
('lf_ur_q3', 'lt_demo_user_role', 'QUERY',  'org_name',    '所属机构',   TRUE, 3, '', '', 'left', '', FALSE, FALSE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '请输入机构名称'),

-- 2. lt_demo_org_stats（机构人员规模统计）
('lf_os_c1', 'lt_demo_org_stats', 'COLUMN', 'org_code',       '机构编码', TRUE, 1, '140', '',    'left',   '', FALSE, TRUE, 'TEXT',   '',             '', '', 'LIKE', 'INPUT', '', ''),
('lf_os_c2', 'lt_demo_org_stats', 'COLUMN', 'org_name',       '机构名称', TRUE, 2, '',    '170', 'left',   '', FALSE, TRUE, 'TEXT',   '',             '', '', 'LIKE', 'INPUT', '', ''),
('lf_os_c3', 'lt_demo_org_stats', 'COLUMN', 'org_type',       '机构类型', TRUE, 3, '115', '',    'center', '', FALSE, TRUE, 'TAG',    'sys_org_type', '', '', 'EQ',   'DICT_SELECT', '', ''),
('lf_os_c4', 'lt_demo_org_stats', 'COLUMN', 'area_name',      '所属区域', TRUE, 4, '135', '',    'left',   '', FALSE, TRUE, 'TEXT',   '',             '', '', 'LIKE', 'INPUT', '', ''),
('lf_os_c5', 'lt_demo_org_stats', 'COLUMN', 'total_users',    '总人数',   TRUE, 5, '95',  '',    'center', '', TRUE,  TRUE, 'NUMBER', '',             '', '', 'EQ',   'INPUT', '', ''),
('lf_os_c6', 'lt_demo_org_stats', 'COLUMN', 'male_count',     '男',       TRUE, 6, '85',  '',    'center', '', FALSE, TRUE, 'NUMBER', '',             '', '', 'EQ',   'INPUT', '', ''),
('lf_os_c7', 'lt_demo_org_stats', 'COLUMN', 'female_count',   '女',       TRUE, 7, '85',  '',    'center', '', FALSE, TRUE, 'NUMBER', '',             '', '', 'EQ',   'INPUT', '', ''),
('lf_os_c8', 'lt_demo_org_stats', 'COLUMN', 'active_count',   '正常账号', TRUE, 8, '100', '',    'center', '', FALSE, TRUE, 'NUMBER', '',             '', '', 'EQ',   'INPUT', '', ''),
('lf_os_c9', 'lt_demo_org_stats', 'COLUMN', 'disabled_count', '禁用账号', TRUE, 9, '100', '',    'center', '', FALSE, TRUE, 'NUMBER', '',             '', '', 'EQ',   'INPUT', '', ''),
('lf_os_q1', 'lt_demo_org_stats', 'QUERY',  'org_name',       '机构名称', TRUE, 1, '', '', 'left', '', FALSE, FALSE, 'TEXT', '',             '', '', 'LIKE', 'INPUT',       '', '请输入机构名称'),
('lf_os_q2', 'lt_demo_org_stats', 'QUERY',  'org_type',       '机构类型', TRUE, 2, '', '', 'left', '', FALSE, FALSE, 'TEXT', 'sys_org_type', '', '', 'EQ',   'DICT_SELECT', '', '全部机构类型'),
('lf_os_q3', 'lt_demo_org_stats', 'QUERY',  'area_name',      '所属区域', TRUE, 3, '', '', 'left', '', FALSE, FALSE, 'TEXT', '',             '', '', 'LIKE', 'INPUT',       '', '请输入区域名称'),

-- 3. lt_demo_org_rank（机构人数排名分析）
('lf_or_c1', 'lt_demo_org_rank', 'COLUMN', 'headcount_rank', '规模排名',  TRUE, 1, '100', '',    'center', '', TRUE,  TRUE, 'NUMBER', '',             '', '', 'EQ',   'INPUT', '', ''),
('lf_or_c2', 'lt_demo_org_rank', 'COLUMN', 'org_code',       '机构编码',  TRUE, 2, '145', '',    'left',   '', FALSE, TRUE, 'TEXT',   '',             '', '', 'LIKE', 'INPUT', '', ''),
('lf_or_c3', 'lt_demo_org_rank', 'COLUMN', 'org_name',       '机构名称',  TRUE, 3, '',    '180', 'left',   '', FALSE, TRUE, 'TEXT',   '',             '', '', 'LIKE', 'INPUT', '', ''),
('lf_or_c4', 'lt_demo_org_rank', 'COLUMN', 'org_type',       '机构类型',  TRUE, 4, '120', '',    'center', '', FALSE, TRUE, 'TAG',    'sys_org_type', '', '', 'EQ',   'DICT_SELECT', '', ''),
('lf_or_c5', 'lt_demo_org_rank', 'COLUMN', 'user_count',     '机构人数',  TRUE, 5, '115', '',    'center', '', TRUE,  TRUE, 'NUMBER', '',             '', '', 'EQ',   'INPUT', '', ''),
('lf_or_c6', 'lt_demo_org_rank', 'COLUMN', 'ratio_pct',      '人数占比%', TRUE, 6, '120', '',    'center', '', TRUE,  TRUE, 'NUMBER', '',             '', '', 'EQ',   'INPUT', '', ''),
('lf_or_q1', 'lt_demo_org_rank', 'QUERY',  'org_name',       '机构名称',  TRUE, 1, '', '', 'left', '', FALSE, FALSE, 'TEXT', '',             '', '', 'LIKE', 'INPUT',       '', '请输入机构名称'),
('lf_or_q2', 'lt_demo_org_rank', 'QUERY',  'org_type',       '机构类型',  TRUE, 2, '', '', 'left', '', FALSE, FALSE, 'TEXT', 'sys_org_type', '', '', 'EQ',   'DICT_SELECT', '', '全部机构类型'),

-- 4. lt_demo_oper_audit（接口耗时分级巡检）
('lf_oa_c1', 'lt_demo_oper_audit', 'COLUMN', 'module',        '业务模块', TRUE, 1, '130', '',    'left',   '', FALSE, TRUE, 'TEXT',     '', '', '', 'LIKE', 'INPUT', '', ''),
('lf_oa_c2', 'lt_demo_oper_audit', 'COLUMN', 'action',        '操作动作', TRUE, 2, '135', '',    'left',   '', FALSE, TRUE, 'TEXT',     '', '', '', 'LIKE', 'INPUT', '', ''),
('lf_oa_c3', 'lt_demo_oper_audit', 'COLUMN', 'http_method',   '请求方式', TRUE, 3, '95',  '',    'center', '', FALSE, TRUE, 'TAG',      '', '[{"label":"GET","value":"GET","tagType":"info"},{"label":"POST","value":"POST","tagType":"primary"},{"label":"PUT","value":"PUT","tagType":"warning"},{"label":"DELETE","value":"DELETE","tagType":"danger"}]', '', 'EQ', 'SELECT', '', ''),
('lf_oa_c4', 'lt_demo_oper_audit', 'COLUMN', 'request_url',   '请求路径', TRUE, 4, '',    '200', 'left',   '', FALSE, TRUE, 'TEXT',     '', '', '', 'LIKE', 'INPUT', '', ''),
('lf_oa_c5', 'lt_demo_oper_audit', 'COLUMN', 'oper_username', '操作账号', TRUE, 5, '115', '',    'center', '', FALSE, TRUE, 'TEXT',     '', '', '', 'LIKE', 'INPUT', '', ''),
('lf_oa_c6', 'lt_demo_oper_audit', 'COLUMN', 'cost_ms',       '耗时(ms)', TRUE, 6, '105', '',    'center', '', TRUE,  TRUE, 'NUMBER',   '', '', '', 'EQ',   'INPUT', '', ''),
('lf_oa_c7', 'lt_demo_oper_audit', 'COLUMN', 'perf_level',    '耗时等级', TRUE, 7, '100', '',    'center', '', FALSE, TRUE, 'TAG',      '', '[{"label":"正常","value":"正常","tagType":"success"},{"label":"偏慢","value":"偏慢","tagType":"warning"},{"label":"极慢","value":"极慢","tagType":"danger"}]', '', 'EQ', 'SELECT', '', ''),
('lf_oa_c8', 'lt_demo_oper_audit', 'COLUMN', 'oper_time',     '操作时间', TRUE, 8, '170', '',    'center', '', TRUE,  TRUE, 'DATETIME', '', '', 'YYYY-MM-DD HH:mm:ss', 'BETWEEN', 'DATE_RANGE', '', ''),
('lf_oa_q1', 'lt_demo_oper_audit', 'QUERY',  'module',        '业务模块', TRUE, 1, '', '', 'left', '', FALSE, FALSE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '请输入业务模块'),
('lf_oa_q2', 'lt_demo_oper_audit', 'QUERY',  'oper_username', '操作账号', TRUE, 2, '', '', 'left', '', FALSE, FALSE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '请输入操作账号'),
('lf_oa_q3', 'lt_demo_oper_audit', 'QUERY',  'request_url',   '请求路径', TRUE, 3, '', '', 'left', '', FALSE, FALSE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '请输入路径关键词'),

-- 5. lt_demo_colleagues（本机构同事通讯录）
('lf_mc_c1', 'lt_demo_colleagues', 'COLUMN', 'username',    '登录账号', TRUE, 1, '130', '',    'left',   '', TRUE,  TRUE, 'TEXT',     '',                '', '', 'LIKE', 'INPUT', '', ''),
('lf_mc_c2', 'lt_demo_colleagues', 'COLUMN', 'real_name',   '姓名',     TRUE, 2, '115', '',    'left',   '', FALSE, TRUE, 'TEXT',     '',                '', '', 'LIKE', 'INPUT', '', ''),
('lf_mc_c3', 'lt_demo_colleagues', 'COLUMN', 'employee_no', '工号',     TRUE, 3, '105', '',    'center', '', FALSE, TRUE, 'TEXT',     '',                '', '', 'LIKE', 'INPUT', '', ''),
('lf_mc_c4', 'lt_demo_colleagues', 'COLUMN', 'org_name',    '所属机构', TRUE, 4, '',    '155', 'left',   '', FALSE, TRUE, 'TEXT',     '',                '', '', 'LIKE', 'INPUT', '', ''),
('lf_mc_c5', 'lt_demo_colleagues', 'COLUMN', 'gender',      '性别',     TRUE, 5, '85',  '',    'center', '', FALSE, TRUE, 'TAG',      'sys_user_gender', '', '', 'EQ',   'DICT_SELECT', '', ''),
('lf_mc_c6', 'lt_demo_colleagues', 'COLUMN', 'phone',       '手机号',   TRUE, 6, '135', '',    'center', '', FALSE, TRUE, 'TEXT',     '',                '', '', 'LIKE', 'INPUT', '', ''),
('lf_mc_c7', 'lt_demo_colleagues', 'COLUMN', 'email',       '邮箱',     TRUE, 7, '',    '185', 'left',   '', FALSE, TRUE, 'TEXT',     '',                '', '', 'LIKE', 'INPUT', '', ''),
('lf_mc_c8', 'lt_demo_colleagues', 'COLUMN', 'create_time', '入职时间', TRUE, 8, '170', '',    'center', '', TRUE,  TRUE, 'DATETIME', '',                '', 'YYYY-MM-DD HH:mm:ss', 'BETWEEN', 'DATE_RANGE', '', ''),
('lf_mc_q1', 'lt_demo_colleagues', 'QUERY',  'real_name',   '姓名',     TRUE, 1, '', '', 'left', '', FALSE, FALSE, 'TEXT', '',                '', '', 'LIKE', 'INPUT',       '', '请输入同事姓名'),
('lf_mc_q2', 'lt_demo_colleagues', 'QUERY',  'phone',       '手机号',   TRUE, 2, '', '', 'left', '', FALSE, FALSE, 'TEXT', '',                '', '', 'LIKE', 'INPUT',       '', '请输入手机号'),
('lf_mc_q3', 'lt_demo_colleagues', 'QUERY',  'gender',      '性别',     TRUE, 3, '', '', 'left', '', FALSE, FALSE, 'TEXT', 'sys_user_gender', '', '', 'EQ',   'DICT_SELECT', '', '全部性别'),

-- 6. lt_demo_abnormal（异常账号巡检清单）
('lf_au_c1', 'lt_demo_abnormal', 'COLUMN', 'username',    '登录账号', TRUE, 1, '130', '',    'left',   '', TRUE,  TRUE, 'TEXT',     '', '', '', 'LIKE', 'INPUT', '', ''),
('lf_au_c2', 'lt_demo_abnormal', 'COLUMN', 'real_name',   '姓名',     TRUE, 2, '115', '',    'left',   '', FALSE, TRUE, 'TEXT',     '', '', '', 'LIKE', 'INPUT', '', ''),
('lf_au_c3', 'lt_demo_abnormal', 'COLUMN', 'org_name',    '所属机构', TRUE, 3, '',    '165', 'left',   '', FALSE, TRUE, 'TEXT',     '', '', '', 'LIKE', 'INPUT', '', ''),
('lf_au_c4', 'lt_demo_abnormal', 'COLUMN', 'phone',       '手机号',   TRUE, 4, '135', '',    'center', '', FALSE, TRUE, 'TEXT',     '', '', '', 'LIKE', 'INPUT', '', ''),
('lf_au_c5', 'lt_demo_abnormal', 'COLUMN', 'role_count',  '角色数',   TRUE, 5, '90',  '',    'center', '', TRUE,  TRUE, 'NUMBER',   '', '', '', 'EQ',   'INPUT', '', ''),
('lf_au_c6', 'lt_demo_abnormal', 'COLUMN', 'audit_flag',  '异常原因', TRUE, 6, '125', '',    'center', '', FALSE, TRUE, 'TAG',      '', '[{"label":"已禁用","value":"已禁用","tagType":"danger"},{"label":"未分配角色","value":"未分配角色","tagType":"warning"}]', '', 'EQ', 'SELECT', '', ''),
('lf_au_c7', 'lt_demo_abnormal', 'COLUMN', 'create_time', '创建时间', TRUE, 7, '170', '',    'center', '', TRUE,  TRUE, 'DATETIME', '', '', 'YYYY-MM-DD HH:mm:ss', 'BETWEEN', 'DATE_RANGE', '', ''),
('lf_au_q1', 'lt_demo_abnormal', 'QUERY',  'username',    '登录账号', TRUE, 1, '', '', 'left', '', FALSE, FALSE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '请输入登录账号'),
('lf_au_q2', 'lt_demo_abnormal', 'QUERY',  'org_name',    '所属机构', TRUE, 2, '', '', 'left', '', FALSE, FALSE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '请输入所属机构')
ON CONFLICT (id) DO NOTHING;

INSERT INTO slim_admin.cmpt_lstab_filter (id, lstab_id, group_name, label, conditions_json, is_default, sort_no, disabled) VALUES
('flt_ur_1', 'lt_demo_user_role',  '账号状态', '全部',       '[]',                                                        TRUE,  1, FALSE),
('flt_ur_2', 'lt_demo_user_role',  '账号状态', '正常',       '[{"field":"disabled","op":"EQ","value":false}]',            FALSE, 2, FALSE),
('flt_ur_3', 'lt_demo_user_role',  '账号状态', '已禁用',     '[{"field":"disabled","op":"EQ","value":true}]',             FALSE, 3, FALSE),
('flt_os_1', 'lt_demo_org_stats',  '机构类型', '全部',       '[]',                                                        TRUE,  1, FALSE),
('flt_os_2', 'lt_demo_org_stats',  '机构类型', '研发部门',   '[{"field":"org_type","op":"EQ","value":"研发部门"}]',       FALSE, 2, FALSE),
('flt_os_3', 'lt_demo_org_stats',  '机构类型', '业务部门',   '[{"field":"org_type","op":"EQ","value":"业务部门"}]',       FALSE, 3, FALSE),
('flt_os_4', 'lt_demo_org_stats',  '机构类型', '职能部门',   '[{"field":"org_type","op":"EQ","value":"职能部门"}]',       FALSE, 4, FALSE),
('flt_oa_1', 'lt_demo_oper_audit', '耗时等级', '全部',       '[]',                                                        TRUE,  1, FALSE),
('flt_oa_2', 'lt_demo_oper_audit', '耗时等级', '正常',       '[{"field":"perf_level","op":"EQ","value":"正常"}]',         FALSE, 2, FALSE),
('flt_oa_3', 'lt_demo_oper_audit', '耗时等级', '偏慢',       '[{"field":"perf_level","op":"EQ","value":"偏慢"}]',         FALSE, 3, FALSE),
('flt_oa_4', 'lt_demo_oper_audit', '耗时等级', '极慢',       '[{"field":"perf_level","op":"EQ","value":"极慢"}]',         FALSE, 4, FALSE),
('flt_au_1', 'lt_demo_abnormal',   '异常原因', '全部',       '[]',                                                        TRUE,  1, FALSE),
('flt_au_2', 'lt_demo_abnormal',   '异常原因', '已禁用',     '[{"field":"audit_flag","op":"EQ","value":"已禁用"}]',       FALSE, 2, FALSE),
('flt_au_3', 'lt_demo_abnormal',   '异常原因', '未分配角色', '[{"field":"audit_flag","op":"EQ","value":"未分配角色"}]',   FALSE, 3, FALSE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO slim_admin.cmpt_lstab_action (
    id, lstab_id, action_code, action_name, position, btn_type, icon,
    action_type, action_target, confirm_text, perm_code, sort_no, disabled
) VALUES
('act_ur_1', 'lt_demo_user_role',  'view', '查看详情', 'ROW', 'primary', 'View', 'EMIT', '', '', '', 1, FALSE),
('act_oa_1', 'lt_demo_oper_audit', 'view', '查看详情', 'ROW', 'primary', 'View', 'EMIT', '', '', '', 1, FALSE),
('act_au_1', 'lt_demo_abnormal',   'view', '查看详情', 'ROW', 'primary', 'View', 'EMIT', '', '', '', 1, FALSE)
ON CONFLICT (id) DO NOTHING;

