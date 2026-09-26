-- ============================================================================
-- SlimAdmin 完整企业底座能力升级脚本（幂等，PostgreSQL 16+）
-- 包含：
--   1. BaseEntity 审计人字段 (create_by / update_by)
--   2. 数据字典 (sys_dict_type / sys_dict_data) 与 系统参数配置 (sys_config)
--   3. 数据权限 (sys_org.ancestors / sys_role.data_scope / sys_role_org)
--   4. 操作日志 (sys_oper_log) 与 登录日志 (sys_login_log)
--   5. 文件存储 (sys_file) 与 用户头像 (sys_user.avatar)
--   6. 通知公告与站内信 (sys_notice / sys_notice_read)
--   7. 新增菜单与超管角色授权种子数据
-- ============================================================================

SET search_path TO slim_admin;

-- 1. 现有核心表补齐审计人字段及扩展列
ALTER TABLE slim_admin.sys_menu_module ADD COLUMN IF NOT EXISTS create_by VARCHAR(64);
ALTER TABLE slim_admin.sys_menu_module ADD COLUMN IF NOT EXISTS update_by VARCHAR(64);
ALTER TABLE slim_admin.sys_area     ADD COLUMN IF NOT EXISTS create_by VARCHAR(64);
ALTER TABLE slim_admin.sys_area     ADD COLUMN IF NOT EXISTS update_by VARCHAR(64);
ALTER TABLE slim_admin.sys_org      ADD COLUMN IF NOT EXISTS create_by VARCHAR(64);
ALTER TABLE slim_admin.sys_org      ADD COLUMN IF NOT EXISTS update_by VARCHAR(64);
ALTER TABLE slim_admin.sys_org      ADD COLUMN IF NOT EXISTS ancestors VARCHAR(512) NOT NULL DEFAULT '0';
ALTER TABLE slim_admin.sys_user     ADD COLUMN IF NOT EXISTS create_by VARCHAR(64);
ALTER TABLE slim_admin.sys_user     ADD COLUMN IF NOT EXISTS update_by VARCHAR(64);
ALTER TABLE slim_admin.sys_user     ADD COLUMN IF NOT EXISTS avatar    VARCHAR(512) DEFAULT '';
ALTER TABLE slim_admin.sys_role     ADD COLUMN IF NOT EXISTS create_by VARCHAR(64);
ALTER TABLE slim_admin.sys_role     ADD COLUMN IF NOT EXISTS update_by VARCHAR(64);
ALTER TABLE slim_admin.sys_role     ADD COLUMN IF NOT EXISTS data_scope VARCHAR(8) NOT NULL DEFAULT '1';
ALTER TABLE slim_admin.sys_menu     ADD COLUMN IF NOT EXISTS create_by VARCHAR(64);
ALTER TABLE slim_admin.sys_menu     ADD COLUMN IF NOT EXISTS update_by VARCHAR(64);

-- 回填已有组织机构祖级路径
UPDATE slim_admin.sys_org SET ancestors = '0' WHERE parent_id = '0' OR parent_id IS NULL;
UPDATE slim_admin.sys_org SET ancestors = '0,' || parent_id WHERE parent_id IS NOT NULL AND parent_id <> '0' AND (ancestors IS NULL OR ancestors = '0');

-- 2. 数据字典类型表 & 数据字典项表
CREATE TABLE IF NOT EXISTS slim_admin.sys_dict_type (
    id              VARCHAR(32)  PRIMARY KEY,
    dict_name       VARCHAR(128) NOT NULL,
    dict_type       VARCHAR(128) NOT NULL UNIQUE,
    disabled        BOOLEAN      NOT NULL DEFAULT FALSE,
    remark          TEXT,
    create_by       VARCHAR(64),
    update_by       VARCHAR(64),
    create_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT     NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS slim_admin.sys_dict_data (
    id              VARCHAR(32)  PRIMARY KEY,
    dict_type       VARCHAR(128) NOT NULL,
    dict_label      VARCHAR(128) NOT NULL,
    dict_value      VARCHAR(128) NOT NULL,
    tag_type        VARCHAR(32)  DEFAULT '',
    sort_no         INT          NOT NULL DEFAULT 0,
    is_default      BOOLEAN      NOT NULL DEFAULT FALSE,
    disabled        BOOLEAN      NOT NULL DEFAULT FALSE,
    remark          TEXT,
    create_by       VARCHAR(64),
    update_by       VARCHAR(64),
    create_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT     NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_sys_dict_data_type ON slim_admin.sys_dict_data (dict_type, sort_no);

-- 3. 系统参数配置表
CREATE TABLE IF NOT EXISTS slim_admin.sys_config (
    id              VARCHAR(32)  PRIMARY KEY,
    config_name     VARCHAR(128) NOT NULL,
    config_key      VARCHAR(128) NOT NULL UNIQUE,
    config_value    TEXT         NOT NULL DEFAULT '',
    is_builtin      BOOLEAN      NOT NULL DEFAULT FALSE,
    remark          TEXT,
    create_by       VARCHAR(64),
    update_by       VARCHAR(64),
    create_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT     NOT NULL DEFAULT 0
);

-- 4. 角色-自定义数据权限机构关联表
CREATE TABLE IF NOT EXISTS slim_admin.sys_role_org (
    role_id         VARCHAR(32)  NOT NULL,
    org_id          VARCHAR(32)  NOT NULL,
    PRIMARY KEY (role_id, org_id)
);

-- 6. 操作日志表 & 登录日志表
CREATE TABLE IF NOT EXISTS slim_admin.sys_oper_log (
    id               VARCHAR(32)  PRIMARY KEY,
    module           VARCHAR(128) DEFAULT '',
    action           VARCHAR(128) DEFAULT '',
    method           VARCHAR(256) DEFAULT '',
    http_method      VARCHAR(16)  DEFAULT '',
    request_url      VARCHAR(512) DEFAULT '',
    oper_user_id     VARCHAR(32)  DEFAULT '',
    oper_username    VARCHAR(64)  DEFAULT '',
    oper_real_name   VARCHAR(64)  DEFAULT '',
    oper_org_name    VARCHAR(160) DEFAULT '',
    oper_ip          VARCHAR(64)  DEFAULT '',
    request_params   TEXT,
    response_summary TEXT,
    status           SMALLINT     NOT NULL DEFAULT 1,
    error_msg        TEXT,
    cost_ms          BIGINT       NOT NULL DEFAULT 0,
    oper_time        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_sys_oper_log_time ON slim_admin.sys_oper_log (oper_time DESC);

CREATE TABLE IF NOT EXISTS slim_admin.sys_login_log (
    id               VARCHAR(32)  PRIMARY KEY,
    username         VARCHAR(64)  DEFAULT '',
    real_name        VARCHAR(64)  DEFAULT '',
    ip_addr          VARCHAR(64)  DEFAULT '',
    user_agent       VARCHAR(512) DEFAULT '',
    browser          VARCHAR(64)  DEFAULT '',
    os               VARCHAR(64)  DEFAULT '',
    status           SMALLINT     NOT NULL DEFAULT 1,
    message          VARCHAR(256) DEFAULT '',
    login_time       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_sys_login_log_time ON slim_admin.sys_login_log (login_time DESC);

-- 7. 文件上传与通用存储表
CREATE TABLE IF NOT EXISTS slim_admin.sys_file (
    id               VARCHAR(32)  PRIMARY KEY,
    original_name    VARCHAR(256) NOT NULL,
    object_key       VARCHAR(512) NOT NULL UNIQUE,
    storage_type     VARCHAR(16)  NOT NULL DEFAULT 'LOCAL',
    content_type     VARCHAR(128) DEFAULT '',
    file_size        BIGINT       NOT NULL DEFAULT 0,
    file_url         VARCHAR(512) NOT NULL,
    category         VARCHAR(64)  DEFAULT 'general',
    create_by        VARCHAR(64),
    update_by        VARCHAR(64),
    create_time      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted          SMALLINT     NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_sys_file_cat ON slim_admin.sys_file (category, create_time DESC);

-- 8. 通知公告与站内信表
CREATE TABLE IF NOT EXISTS slim_admin.sys_notice (
    id               VARCHAR(32)  PRIMARY KEY,
    title            VARCHAR(256) NOT NULL,
    notice_type      VARCHAR(16)  NOT NULL DEFAULT '1',
    content          TEXT         NOT NULL DEFAULT '',
    status           VARCHAR(16)  NOT NULL DEFAULT 'DRAFT',
    target_scope     VARCHAR(16)  NOT NULL DEFAULT 'ALL',
    target_ids       TEXT         DEFAULT '',
    publish_time     TIMESTAMP,
    create_by        VARCHAR(64),
    update_by        VARCHAR(64),
    create_time      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted          SMALLINT     NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_sys_notice_status ON slim_admin.sys_notice (status, publish_time DESC);

CREATE TABLE IF NOT EXISTS slim_admin.sys_notice_read (
    notice_id        VARCHAR(32)  NOT NULL,
    user_id          VARCHAR(32)  NOT NULL,
    read_time        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (notice_id, user_id)
);

-- ============================================================================
-- 种子数据：数据字典、系统参数、公告、菜单权限
-- ============================================================================

INSERT INTO slim_admin.sys_dict_type (id, dict_name, dict_type, disabled, remark) VALUES
('dt1001', '用户性别', 'sys_user_gender',   FALSE, '系统用户性别选项'),
('dt1002', '通用状态', 'sys_common_status', FALSE, '启用/停用通用状态'),
('dt1003', '通知类型', 'sys_notice_type',   FALSE, '站内通知与公告分类'),
('dt1004', '数据范围', 'sys_data_scope',    FALSE, '角色数据权限范围枚举'),
('dt1005', '机构类型', 'sys_org_type',      FALSE, '组织机构层级与职能类型')
ON CONFLICT (dict_type) DO NOTHING;

INSERT INTO slim_admin.sys_dict_data (id, dict_type, dict_label, dict_value, tag_type, sort_no, is_default) VALUES
('dd1001', 'sys_user_gender',   '男',           '1', 'primary', 1, TRUE),
('dd1002', 'sys_user_gender',   '女',           '2', 'danger',  2, FALSE),
('dd1003', 'sys_common_status', '正常',         '0', 'success', 1, TRUE),
('dd1004', 'sys_common_status', '停用',         '1', 'danger',  2, FALSE),
('dd1005', 'sys_notice_type',   '系统通知',     '1', 'primary', 1, TRUE),
('dd1006', 'sys_notice_type',   '平台公告',     '2', 'warning', 2, FALSE),
('dd1007', 'sys_data_scope',    '全部数据',     '1', 'success', 1, TRUE),
('dd1008', 'sys_data_scope',    '自定义机构',   '2', 'warning', 2, FALSE),
('dd1009', 'sys_data_scope',    '本机构数据',   '3', 'primary', 3, FALSE),
('dd1010', 'sys_data_scope',    '本机构及以下', '4', 'primary', 4, FALSE),
('dd1011', 'sys_data_scope',    '仅本人数据',   '5', 'info',    5, FALSE),
('dd1012', 'sys_org_type',      '总部',         '总部',     'primary', 1, FALSE),
('dd1013', 'sys_org_type',      '分公司',       '分公司',   'success', 2, FALSE),
('dd1014', 'sys_org_type',      '研发部门',     '研发部门', 'primary', 3, TRUE),
('dd1015', 'sys_org_type',      '职能部门',     '职能部门', 'info',    4, FALSE),
('dd1016', 'sys_org_type',      '业务部门',     '业务部门', 'warning', 5, FALSE),
('dd1017', 'sys_org_type',      '项目组',       '项目组',   '',        6, FALSE)
ON CONFLICT (id) DO NOTHING;

INSERT INTO slim_admin.sys_config (id, config_name, config_key, config_value, is_builtin, remark) VALUES
('cfg1001', '平台名称',         'sys.site.name',         'SlimAdmin 通用管理平台', TRUE, '展示在系统标题与欢迎页的平台名称'),
('cfg1002', '新用户默认密码',   'sys.user.initPassword', '1',                       TRUE, '新增用户未填写密码与重置密码时的默认密码'),
('cfg1003', '单文件大小上限MB', 'sys.file.maxSizeMb',    '10',                      TRUE, '文件上传允许的最大单文件体积（MB）'),
('cfg1004', '启用首页公告栏',   'sys.notice.enabled',    'true',                    TRUE, '控制首页是否展示最新通知公告模块')
ON CONFLICT (config_key) DO NOTHING;

INSERT INTO slim_admin.sys_notice (id, title, notice_type, content, status, target_scope, publish_time, create_by) VALUES
('n1001', '欢迎使用 SlimAdmin 通用管理平台', '2', '平台已完成组织机构、数据字典、系统参数、数据权限、日志审计、文件存储与站内消息等核心基础能力升级，欢迎各业务团队接入使用。', 'PUBLISHED', 'ALL', CURRENT_TIMESTAMP, 'admin'),
('n1002', '关于加强账号密码与权限管理的通知', '1', '请各部门管理员定期核查所属机构用户角色与数据权限范围，新入职成员请及时在个人中心修改初始密码。', 'PUBLISHED', 'ALL', CURRENT_TIMESTAMP, 'admin')
ON CONFLICT (id) DO NOTHING;

-- 新增菜单与按钮权限（组织权限、系统配置、常用组件分目录分组）
INSERT INTO slim_admin.sys_menu (id, parent_id, menu_type, menu_name, path, icon, perm_code, sort_no, visible, disabled) VALUES
('500',  '0',   'M', '系统配置',   '/sys',           'Setting',      '',                    3, TRUE, FALSE),
('600',  '0',   'M', '常用组件',   '/cmpt',          'Box',          '',                    4, TRUE, FALSE),
('206',  '600', 'C', '字典管理',   '/sys/dict',      'Collection',   'sys:dict:list',       1, TRUE, FALSE),
('2061', '206', 'F', '字典新增',   '',               '',             'sys:dict:add',        1, TRUE, FALSE),
('2062', '206', 'F', '字典编辑',   '',               '',             'sys:dict:edit',       2, TRUE, FALSE),
('2063', '206', 'F', '字典删除',   '',               '',             'sys:dict:delete',     3, TRUE, FALSE),
('207',  '500', 'C', '参数配置',   '/sys/config',    'Operation',    'sys:config:list',     1, TRUE, FALSE),
('2071', '207', 'F', '参数新增',   '',               '',             'sys:config:add',      1, TRUE, FALSE),
('2072', '207', 'F', '参数编辑',   '',               '',             'sys:config:edit',     2, TRUE, FALSE),
('2073', '207', 'F', '参数删除',   '',               '',             'sys:config:delete',   3, TRUE, FALSE),
('208',  '500', 'C', '通知公告',   '/sys/notice',    'Bell',         'sys:notice:list',     2, TRUE, FALSE),
('2081', '208', 'F', '公告新增',   '',               '',             'sys:notice:add',      1, TRUE, FALSE),
('2082', '208', 'F', '公告编辑',   '',               '',             'sys:notice:edit',     2, TRUE, FALSE),
('2083', '208', 'F', '公告发布',   '',               '',             'sys:notice:publish',  3, TRUE, FALSE),
('2084', '208', 'F', '公告删除',   '',               '',             'sys:notice:delete',   4, TRUE, FALSE),
('209',  '500', 'C', '文件管理',   '/sys/file',      'FolderOpened', 'sys:file:list',       3, TRUE, FALSE),
('2091', '209', 'F', '文件上传',   '',               '',             'sys:file:upload',     1, TRUE, FALSE),
('2092', '209', 'F', '文件删除',   '',               '',             'sys:file:delete',     2, TRUE, FALSE),
('400',  '0',   'M', '日志审计',   '/log',           'Tickets',      '',                    6, TRUE, FALSE),
('401',  '400', 'C', '操作日志',   '/log/oper',      'Document',     'sys:operlog:list',    1, TRUE, FALSE),
('4011', '401', 'F', '操作日志删除','',              '',             'sys:operlog:delete',  1, TRUE, FALSE),
('402',  '400', 'C', '登录日志',   '/log/login',     'Key',          'sys:loginlog:list',   2, TRUE, FALSE),
('4021', '402', 'F', '登录日志删除','',              '',             'sys:loginlog:delete', 1, TRUE, FALSE)
ON CONFLICT (id) DO NOTHING;

-- 存量库幂等重排：组织权限 (200) / 系统配置 (500) / 常用组件 (600)
UPDATE slim_admin.sys_menu SET menu_name = '组织权限', icon = 'Avatar', sort_no = 2 WHERE id = '200';
UPDATE slim_admin.sys_menu SET parent_id = '200', sort_no = 1 WHERE id = '201';
UPDATE slim_admin.sys_menu SET parent_id = '200', sort_no = 2 WHERE id = '202';
UPDATE slim_admin.sys_menu SET parent_id = '200', sort_no = 3 WHERE id = '203';
UPDATE slim_admin.sys_menu SET parent_id = '200', sort_no = 4 WHERE id = '204';
UPDATE slim_admin.sys_menu SET parent_id = '600', sort_no = 1 WHERE id = '206';
UPDATE slim_admin.sys_menu SET parent_id = '500', sort_no = 1 WHERE id = '207';
UPDATE slim_admin.sys_menu SET parent_id = '500', sort_no = 2 WHERE id = '208';
UPDATE slim_admin.sys_menu SET parent_id = '500', sort_no = 3 WHERE id = '209';
UPDATE slim_admin.sys_menu SET sort_no = 5 WHERE id = '400';

-- 超级管理员自动拥有全部菜单权限；已有子菜单权限的角色自动补齐对应父目录权限
INSERT INTO slim_admin.sys_role_menu (role_id, menu_id)
SELECT '1', id FROM slim_admin.sys_menu
ON CONFLICT (role_id, menu_id) DO NOTHING;

INSERT INTO slim_admin.sys_role_menu (role_id, menu_id)
SELECT DISTINCT role_id, '500'
FROM slim_admin.sys_role_menu
WHERE menu_id IN ('207', '208', '209')
ON CONFLICT (role_id, menu_id) DO NOTHING;

INSERT INTO slim_admin.sys_role_menu (role_id, menu_id)
SELECT DISTINCT role_id, '600'
FROM slim_admin.sys_role_menu
WHERE menu_id IN ('206')
ON CONFLICT (role_id, menu_id) DO NOTHING;
