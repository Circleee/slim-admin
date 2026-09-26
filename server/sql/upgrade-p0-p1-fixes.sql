-- ============================================================================
-- SlimAdmin P0/P1 安全与一致性升级脚本（PostgreSQL 16+ 幂等执行）
-- 内容：将支持逻辑删除（deleted = 0/1）的核心表全表 UNIQUE 约束
--       升级为部分唯一索引（WHERE deleted = 0），彻底解决逻辑删除后重建同名编码 500 冲突
-- ============================================================================

SET search_path TO slim_admin;

-- 1. sys_menu_module.module_code
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_menu_module_code_active ON sys_menu_module (module_code) WHERE deleted = 0;

-- 2. sys_user.username
ALTER TABLE sys_user DROP CONSTRAINT IF EXISTS sys_user_username_key;
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_user_username_active ON sys_user (username) WHERE deleted = 0;

-- 3. sys_role.role_code
ALTER TABLE sys_role DROP CONSTRAINT IF EXISTS sys_role_role_code_key;
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_role_role_code_active ON sys_role (role_code) WHERE deleted = 0;

-- 4. sys_org.org_code
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_org_org_code_active ON sys_org (org_code) WHERE deleted = 0;

-- 5. sys_dict_type.dict_type
ALTER TABLE sys_dict_type DROP CONSTRAINT IF EXISTS sys_dict_type_dict_type_key;
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_dict_type_code_active ON sys_dict_type (dict_type) WHERE deleted = 0;

-- 6. sys_config.config_key
ALTER TABLE sys_config DROP CONSTRAINT IF EXISTS sys_config_config_key_key;
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_config_key_active ON sys_config (config_key) WHERE deleted = 0;

-- 7. sys_file.object_key
ALTER TABLE sys_file DROP CONSTRAINT IF EXISTS sys_file_object_key_key;
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_file_object_key_active ON sys_file (object_key) WHERE deleted = 0;

-- 8. cmpt_datasource.ds_code
ALTER TABLE cmpt_datasource DROP CONSTRAINT IF EXISTS cmpt_datasource_ds_code_key;
CREATE UNIQUE INDEX IF NOT EXISTS uk_cmpt_datasource_code_active ON cmpt_datasource (ds_code) WHERE deleted = 0;

-- 9. cmpt_resource.res_code
ALTER TABLE cmpt_resource DROP CONSTRAINT IF EXISTS cmpt_resource_res_code_key;
CREATE UNIQUE INDEX IF NOT EXISTS uk_cmpt_resource_code_active ON cmpt_resource (res_code) WHERE deleted = 0;

-- 10. cmpt_lstab.list_code
ALTER TABLE cmpt_lstab DROP CONSTRAINT IF EXISTS cmpt_lstab_list_code_key;
CREATE UNIQUE INDEX IF NOT EXISTS uk_cmpt_lstab_code_active ON cmpt_lstab (list_code) WHERE deleted = 0;

-- 11. cmpt_dialog.dialog_code
ALTER TABLE cmpt_dialog DROP CONSTRAINT IF EXISTS cmpt_dialog_dialog_code_key;
CREATE UNIQUE INDEX IF NOT EXISTS uk_cmpt_dialog_code_active ON cmpt_dialog (dialog_code) WHERE deleted = 0;
