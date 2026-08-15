-- ============================================================================
-- SlimAdmin 内置指令帮助菜单增量升级脚本（幂等，可重复执行）
-- 内容：
--   1. 在「组件帮助 (800)」下新增菜单「指令帮助 (/help/directive)」(id = 809)
--      统一汇总 v-copy / v-debounce / v-throttle / v-perm 全部内置指令文档
--   2. 自动授权给超级管理员（role_id = 1）及所有已拥有「组件帮助」权限的角色
-- ============================================================================

SET search_path TO slim_admin;

INSERT INTO slim_admin.sys_menu (
    id, parent_id, menu_type, menu_name, path, icon, perm_code, sort_no, visible, disabled, module_code
) VALUES (
    '809', '800', 'C', '指令帮助', '/help/directive', 'MagicStick', 'cmpt:help:view', 6, TRUE, FALSE, 'admin'
)
ON CONFLICT (id) DO NOTHING;

UPDATE slim_admin.sys_menu SET sort_no = 7 WHERE id = '803';

INSERT INTO slim_admin.sys_role_menu (role_id, menu_id)
SELECT '1', '809'
WHERE EXISTS (SELECT 1 FROM slim_admin.sys_menu WHERE id = '809')
ON CONFLICT (role_id, menu_id) DO NOTHING;

INSERT INTO slim_admin.sys_role_menu (role_id, menu_id)
SELECT DISTINCT rm.role_id, '809'
FROM slim_admin.sys_role_menu rm
WHERE rm.menu_id = '800'
ON CONFLICT (role_id, menu_id) DO NOTHING;
