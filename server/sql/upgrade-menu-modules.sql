-- ============================================================================
-- SlimAdmin 多菜单模块升级 & 彻底移除旧应用管理模块迁移脚本（幂等，PostgreSQL 16+）
-- 内容：
--   1. 创建菜单模块表 sys_menu_module 并初始化内置「管理后台 (admin)」模块
--   2. 扩展 sys_menu：新增 module_code / component / open_mode 字段与模块索引
--   3. 清理旧应用管理物理表（sys_app / sys_app_role / sys_app_menu / sys_app_menu_role）
--   4. 清理旧应用菜单（300/3001/3002/3003）与旧组件帮助菜单（806）及角色授权关联
--   5. 清理低代码资源表中指向旧应用表的种子数据，移除临时 app_code 列
-- ============================================================================

SET search_path TO slim_admin;

-- 1. 创建菜单模块表（支持同一套后台下划分管理后台与多个独立前台应用的菜单树）
CREATE TABLE IF NOT EXISTS slim_admin.sys_menu_module (
    id              VARCHAR(32)  PRIMARY KEY,
    module_code     VARCHAR(64)  NOT NULL,
    module_name     VARCHAR(128) NOT NULL,
    sort_no         INT          NOT NULL DEFAULT 0,
    disabled        BOOLEAN      NOT NULL DEFAULT FALSE,
    remark          TEXT,
    create_by       VARCHAR(64),
    update_by       VARCHAR(64),
    create_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT     NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_menu_module_code_active
    ON slim_admin.sys_menu_module (module_code) WHERE deleted = 0;

INSERT INTO slim_admin.sys_menu_module (id, module_code, module_name, sort_no, disabled, remark) VALUES
('1', 'admin', '管理后台', 1, FALSE, '默认主后台管理菜单模块')
ON CONFLICT (id) DO NOTHING;

-- 2. 扩展 sys_menu 字段
ALTER TABLE slim_admin.sys_menu ADD COLUMN IF NOT EXISTS module_code VARCHAR(64) NOT NULL DEFAULT 'admin';
ALTER TABLE slim_admin.sys_menu ADD COLUMN IF NOT EXISTS component   VARCHAR(255) DEFAULT '';
ALTER TABLE slim_admin.sys_menu ADD COLUMN IF NOT EXISTS open_mode   VARCHAR(16)  NOT NULL DEFAULT 'INTERNAL';

UPDATE slim_admin.sys_menu SET module_code = 'admin' WHERE module_code IS NULL OR module_code = '';
CREATE INDEX IF NOT EXISTS idx_sys_menu_module ON slim_admin.sys_menu (module_code, parent_id, sort_no);

-- 3. 彻底删除旧应用管理表
DROP TABLE IF EXISTS slim_admin.sys_app_menu_role CASCADE;
DROP TABLE IF EXISTS slim_admin.sys_app_menu CASCADE;
DROP TABLE IF EXISTS slim_admin.sys_app_role CASCADE;
DROP TABLE IF EXISTS slim_admin.sys_app CASCADE;

-- 4. 彻底删除旧「应用管理」菜单(300/3001/3002/3003)与「应用外壳组件」帮助菜单(806)及其授权记录
DELETE FROM slim_admin.sys_role_menu WHERE menu_id IN ('300', '3001', '3002', '3003', '806');
DELETE FROM slim_admin.sys_menu WHERE id IN ('300', '3001', '3002', '3003', '806')
   OR path IN ('/sys/sysApp', '/help/appshell')
   OR perm_code LIKE 'sys:app:%';

UPDATE slim_admin.sys_role
SET remark = '可查看首页、机构与用户信息，不含角色与菜单修改权限'
WHERE id = '2' AND remark LIKE '%维护应用%';

-- 5. 清理数据表管理 / SQL 脚本中指向已删除旧应用表的种子资源与字段元数据
DELETE FROM slim_admin.cmpt_resource_field
WHERE res_id IN ('res_tbl_app', 'res_tbl_app_menu', 'res_tbl_app_role', 'res_sql_app_roles');
DELETE FROM slim_admin.cmpt_resource
WHERE id IN ('res_tbl_app', 'res_tbl_app_menu', 'res_tbl_app_role', 'res_sql_app_roles')
   OR table_name IN ('sys_app', 'sys_app_menu', 'sys_app_role', 'sys_app_menu_role');

-- 6. 清理之前尝试应用隔离时增加的临时 app_code 索引与列（如已执行过）
DROP INDEX IF EXISTS slim_admin.idx_cmpt_datasource_app_code;
DROP INDEX IF EXISTS slim_admin.idx_cmpt_resource_app_code;
DROP INDEX IF EXISTS slim_admin.idx_cmpt_lstab_app_code;
DROP INDEX IF EXISTS slim_admin.idx_cmpt_dialog_app_code;
DROP INDEX IF EXISTS slim_admin.idx_cmpt_chart_app_code;
DROP INDEX IF EXISTS slim_admin.idx_cmpt_dashboard_app_code;
DROP INDEX IF EXISTS slim_admin.idx_sys_dict_type_app_code;
DROP INDEX IF EXISTS slim_admin.idx_sys_config_app_code;

ALTER TABLE slim_admin.cmpt_datasource DROP COLUMN IF EXISTS app_code;
ALTER TABLE slim_admin.cmpt_resource   DROP COLUMN IF EXISTS app_code;
ALTER TABLE slim_admin.cmpt_lstab      DROP COLUMN IF EXISTS app_code;
ALTER TABLE slim_admin.cmpt_dialog     DROP COLUMN IF EXISTS app_code;
ALTER TABLE slim_admin.cmpt_chart      DROP COLUMN IF EXISTS app_code;
ALTER TABLE slim_admin.cmpt_dashboard  DROP COLUMN IF EXISTS app_code;
ALTER TABLE slim_admin.sys_dict_type   DROP COLUMN IF EXISTS app_code;
ALTER TABLE slim_admin.sys_config      DROP COLUMN IF EXISTS app_code;
