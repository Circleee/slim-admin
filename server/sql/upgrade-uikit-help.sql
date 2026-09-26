-- ============================================================================
-- SlimAdmin 工具栏与函数式弹窗帮助菜单增量升级脚本（幂等，可重复执行）
-- 在「组件帮助 (800)」下新增菜单「工具栏与弹窗 (/help/uikit)」(id = 810)
-- ============================================================================

SET search_path TO slim_admin;

INSERT INTO slim_admin.sys_menu (
    id, parent_id, menu_type, menu_name, path, icon, perm_code, sort_no, visible, disabled, module_code
) VALUES (
    '810', '800', 'C', '工具栏与弹窗', '/help/uikit', 'SetUp', 'cmpt:help:view', 7, TRUE, FALSE, 'admin'
)
ON CONFLICT (id) DO NOTHING;

UPDATE slim_admin.sys_menu SET sort_no = 8 WHERE id = '803';

INSERT INTO slim_admin.sys_role_menu (role_id, menu_id)
SELECT '1', '810'
WHERE EXISTS (SELECT 1 FROM slim_admin.sys_menu WHERE id = '810')
ON CONFLICT (role_id, menu_id) DO NOTHING;

INSERT INTO slim_admin.sys_role_menu (role_id, menu_id)
SELECT DISTINCT rm.role_id, '810'
FROM slim_admin.sys_role_menu rm
WHERE rm.menu_id = '800'
ON CONFLICT (role_id, menu_id) DO NOTHING;
