-- ============================================================================
-- SlimAdmin 公共组件扩展升级脚本（幂等，PostgreSQL 16+）
-- 包含：
--   1. 动态表字典：扩展 sys_dict_type 支持引用物理表（多数据源）
--   2. 自定义选择弹窗：新增 cmpt_dialog 表与 3 套预置选择器
--   3. 列表模型数据权限：新增 cmpt_lstab_rule 表与示例规则
--   4. 菜单权限：新增「常用组件 -> 选择弹窗」与「组件帮助 -> 选择弹窗组件 / 上传组件」
-- ============================================================================

SET search_path TO slim_admin;

-- 1. 动态表字典扩展列
ALTER TABLE slim_admin.sys_dict_type ADD COLUMN IF NOT EXISTS source_type    VARCHAR(16)  NOT NULL DEFAULT 'STATIC';
ALTER TABLE slim_admin.sys_dict_type ADD COLUMN IF NOT EXISTS ds_id          VARCHAR(32)  NOT NULL DEFAULT 'DEFAULT';
ALTER TABLE slim_admin.sys_dict_type ADD COLUMN IF NOT EXISTS table_name     VARCHAR(160) DEFAULT '';
ALTER TABLE slim_admin.sys_dict_type ADD COLUMN IF NOT EXISTS value_col      VARCHAR(64)  DEFAULT '';
ALTER TABLE slim_admin.sys_dict_type ADD COLUMN IF NOT EXISTS label_col      VARCHAR(64)  DEFAULT '';
ALTER TABLE slim_admin.sys_dict_type ADD COLUMN IF NOT EXISTS sort_col       VARCHAR(64)  DEFAULT '';
ALTER TABLE slim_admin.sys_dict_type ADD COLUMN IF NOT EXISTS filter_deleted BOOLEAN      NOT NULL DEFAULT TRUE;

-- 2. 自定义选择弹窗配置表
CREATE TABLE IF NOT EXISTS slim_admin.cmpt_dialog (
    id               VARCHAR(32)  PRIMARY KEY,
    dialog_code      VARCHAR(128) NOT NULL UNIQUE,
    dialog_name      VARCHAR(128) NOT NULL,
    res_id           VARCHAR(32)  NOT NULL,
    selection_mode   VARCHAR(16)  NOT NULL DEFAULT 'SINGLE',
    value_field      VARCHAR(64)  NOT NULL DEFAULT 'id',
    label_field      VARCHAR(64)  NOT NULL DEFAULT 'name',
    return_fields    TEXT         DEFAULT '[]',
    display_columns  TEXT         DEFAULT '[]',
    search_fields    TEXT         DEFAULT '[]',
    dialog_width     VARCHAR(32)  NOT NULL DEFAULT '860px',
    page_size        INT          NOT NULL DEFAULT 10,
    disabled         BOOLEAN      NOT NULL DEFAULT FALSE,
    remark           TEXT,
    create_by        VARCHAR(64),
    update_by        VARCHAR(64),
    create_time      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted          SMALLINT     NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_cmpt_dialog_res ON slim_admin.cmpt_dialog (res_id);

-- 3. 列表模型数据权限规则表
CREATE TABLE IF NOT EXISTS slim_admin.cmpt_lstab_rule (
    id               VARCHAR(32)  PRIMARY KEY,
    lstab_id         VARCHAR(32)  NOT NULL,
    rule_name        VARCHAR(128) NOT NULL,
    role_id          VARCHAR(32)  DEFAULT '',
    priority         INT          NOT NULL DEFAULT 10,
    rule_mode        VARCHAR(16)  NOT NULL DEFAULT 'ORG_SCOPE',
    data_scope       VARCHAR(8)   DEFAULT '3',
    org_column       VARCHAR(64)  DEFAULT 'org_id',
    user_column      VARCHAR(64)  DEFAULT 'id',
    custom_org_ids   TEXT         DEFAULT '[]',
    conditions_json  TEXT         DEFAULT '[]',
    disabled         BOOLEAN      NOT NULL DEFAULT FALSE,
    create_by        VARCHAR(64),
    update_by        VARCHAR(64),
    create_time      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted          SMALLINT     NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_cmpt_lstab_rule_tab ON slim_admin.cmpt_lstab_rule (lstab_id, priority DESC);

-- ============================================================================
-- 种子数据：动态表字典示例、预置选择弹窗、列表数据权限示例、菜单权限
-- ============================================================================

-- 动态表字典示例
INSERT INTO slim_admin.sys_dict_type (
    id, dict_name, dict_type, disabled, remark,
    source_type, ds_id, table_name, value_col, label_col, sort_col, filter_deleted
) VALUES
('dt2001', '组织机构字典', 'dyn_org_list',  FALSE, '动态引用组织机构表生成的下拉字典', 'TABLE', 'DEFAULT', 'sys_org',  'id', 'org_name',  'sort_no', TRUE),
('dt2002', '系统角色字典', 'dyn_role_list', FALSE, '动态引用系统角色表生成的下拉字典', 'TABLE', 'DEFAULT', 'sys_role', 'id', 'role_name', 'sort_no', TRUE)
ON CONFLICT (dict_type) DO NOTHING;

-- 预置选择弹窗（人员单选、人员多选、组织机构单选）
INSERT INTO slim_admin.cmpt_dialog (
    id, dialog_code, dialog_name, res_id, selection_mode,
    value_field, label_field, return_fields, display_columns, search_fields,
    dialog_width, page_size, disabled, remark
) VALUES
('dlg_user_single', 'picker:user', '人员选择器（单选）', 'res_demo_user', 'SINGLE',
 'id', 'real_name',
 '["id","username","real_name","employee_no","org_name","phone"]',
 '[{"fieldName":"username","label":"登录账号","width":"130"},{"fieldName":"real_name","label":"姓名","width":"110"},{"fieldName":"employee_no","label":"工号","width":"100"},{"fieldName":"org_name","label":"所属机构","minWidth":"160"},{"fieldName":"phone","label":"手机号","width":"130"},{"fieldName":"gender","label":"性别","width":"80","dictType":"sys_user_gender"}]',
 '[{"fieldName":"username","label":"登录账号","queryOp":"LIKE","controlType":"INPUT","placeholder":"请输入账号"},{"fieldName":"real_name","label":"姓名","queryOp":"LIKE","controlType":"INPUT","placeholder":"请输入姓名"},{"fieldName":"org_name","label":"所属机构","queryOp":"LIKE","controlType":"INPUT","placeholder":"请输入机构"}]',
 '860px', 10, FALSE, '通用单选人员弹窗，返回用户主键、账号、姓名、所属机构与手机号'),

('dlg_user_multi', 'picker:user-multi', '人员选择器（多选）', 'res_demo_user', 'MULTIPLE',
 'id', 'real_name',
 '["id","username","real_name","org_name","phone"]',
 '[{"fieldName":"username","label":"登录账号","width":"130"},{"fieldName":"real_name","label":"姓名","width":"110"},{"fieldName":"org_name","label":"所属机构","minWidth":"160"},{"fieldName":"phone","label":"手机号","width":"130"}]',
 '[{"fieldName":"real_name","label":"姓名","queryOp":"LIKE","controlType":"INPUT","placeholder":"请输入姓名"},{"fieldName":"org_name","label":"所属机构","queryOp":"LIKE","controlType":"INPUT","placeholder":"请输入机构"}]',
 '860px', 10, FALSE, '通用多选人员弹窗，适用于项目成员、审批人、抄送人批量选择'),

('dlg_org_single', 'picker:org', '组织机构选择器', 'res_tbl_org', 'SINGLE',
 'id', 'org_name',
 '["id","org_code","org_name","org_type","area_name"]',
 '[{"fieldName":"org_code","label":"机构编码","width":"145"},{"fieldName":"org_name","label":"机构名称","minWidth":"180"},{"fieldName":"org_type","label":"机构类型","width":"115","dictType":"sys_org_type"},{"fieldName":"area_name","label":"所属区域","width":"130"}]',
 '[{"fieldName":"org_name","label":"机构名称","queryOp":"LIKE","controlType":"INPUT","placeholder":"请输入机构名称"},{"fieldName":"org_type","label":"机构类型","queryOp":"EQ","controlType":"DICT_SELECT","dictType":"sys_org_type","placeholder":"全部类型"}]',
 '820px', 10, FALSE, '通用组织机构选择弹窗，支持按机构名称与机构类型筛选')
ON CONFLICT (dialog_code) DO NOTHING;

-- 列表模型数据权限示例规则（挂在 demo:user:list）
INSERT INTO slim_admin.cmpt_lstab_rule (
    id, lstab_id, rule_name, role_id, priority, rule_mode,
    data_scope, org_column, user_column, custom_org_ids, conditions_json, disabled
) VALUES
('lr_u_ops',  'lt_demo_user', '系统运维员查看全部',       '2', 30, 'ORG_SCOPE', '1', 'org_id', 'id', '[]', '[]', FALSE),
('lr_u_dept', 'lt_demo_user', '部门负责人查看本机构及以下', '4', 20, 'ORG_SCOPE', '4', 'org_id', 'id', '[]', '[]', FALSE),
('lr_u_org',  'lt_demo_user', '机构专员查看本机构',       '5', 15, 'ORG_SCOPE', '3', 'org_id', 'id', '[]', '[]', FALSE),
('lr_u_def',  'lt_demo_user', '默认规则：仅看本人数据',    '',  1, 'ORG_SCOPE', '5', 'org_id', 'id', '[]', '[]', FALSE)
ON CONFLICT (id) DO NOTHING;

-- 新增菜单与按钮权限
INSERT INTO slim_admin.sys_menu (id, parent_id, menu_type, menu_name, path, icon, perm_code, sort_no, visible, disabled) VALUES
('602',  '600', 'C', '选择弹窗',     '/cmpt/dialog', 'Select',       'cmpt:dialog:list',   3, TRUE, FALSE),
('6021', '602', 'F', '选择弹窗新增', '',             '',             'cmpt:dialog:add',    1, TRUE, FALSE),
('6022', '602', 'F', '选择弹窗编辑', '',             '',             'cmpt:dialog:edit',   2, TRUE, FALSE),
('6023', '602', 'F', '选择弹窗删除', '',             '',             'cmpt:dialog:delete', 3, TRUE, FALSE),
('804',  '800', 'C', '选择弹窗组件', '/help/dialog', 'Select',       'cmpt:help:view',     3, TRUE, FALSE),
('805',  '800', 'C', '上传组件',     '/help/upload', 'UploadFilled', 'cmpt:help:view',     4, TRUE, FALSE)
ON CONFLICT (id) DO NOTHING;

UPDATE slim_admin.sys_menu SET sort_no = 5 WHERE id = '803';

-- 超级管理员自动拥有全部菜单；已有组件帮助目录的角色自动授予新增帮助菜单
INSERT INTO slim_admin.sys_role_menu (role_id, menu_id)
SELECT '1', id FROM slim_admin.sys_menu
ON CONFLICT (role_id, menu_id) DO NOTHING;

INSERT INTO slim_admin.sys_role_menu (role_id, menu_id)
SELECT DISTINCT role_id, m.id
FROM slim_admin.sys_role_menu rm
CROSS JOIN (VALUES ('804'), ('805')) AS m(id)
WHERE rm.menu_id = '800'
ON CONFLICT (role_id, menu_id) DO NOTHING;
