-- ============================================================================
-- SlimAdmin 瘦身与插件化升级脚本（幂等，可重复执行）
-- 1. 清理已裁剪的 BI 图表模型 / 看板大屏菜单（603* / 604* / 807）及其角色关联
-- 2. 将审批流程菜单（900~907 / 808）归入独立可选菜单模块「flow（审批插件，默认停用）」
--    如需启用审批插件：
--      ① 后端 application.yml 设置 warm-flow.enabled: true
--      ② 前端 .env 设置 VITE_ENABLE_FLOW=true
--      ③ 在「菜单权限」中将审批菜单迁回 admin 模块或启用 flow 模块
-- ============================================================================

SET search_path TO slim_admin;

-- 1. 清理 BI 图表模型与看板大屏菜单及角色关联
DELETE FROM slim_admin.sys_role_menu
WHERE menu_id IN (
    SELECT id FROM slim_admin.sys_menu
    WHERE id IN ('603', '6031', '6032', '6033', '604', '6041', '6042', '6043', '807')
       OR path IN ('/cmpt/chart', '/cmpt/dashboard', '/help/chart')
       OR perm_code LIKE 'cmpt:chart:%'
       OR perm_code LIKE 'cmpt:dashboard:%'
);

DELETE FROM slim_admin.sys_menu
WHERE id IN ('603', '6031', '6032', '6033', '604', '6041', '6042', '6043', '807')
   OR path IN ('/cmpt/chart', '/cmpt/dashboard', '/help/chart')
   OR perm_code LIKE 'cmpt:chart:%'
   OR perm_code LIKE 'cmpt:dashboard:%';

-- 2. 创建独立可选审批插件菜单模块（默认停用），将审批相关菜单从主后台 admin 剥离隔离
INSERT INTO slim_admin.sys_menu_module (id, module_code, module_name, sort_no, disabled, remark)
VALUES ('2', 'flow', '审批流程插件', 20, TRUE, '按需启用的审批工作流菜单模块（默认停用）')
ON CONFLICT (id) DO NOTHING;

UPDATE slim_admin.sys_menu
SET module_code = 'flow'
WHERE id IN ('900', '901', '902', '903', '904', '905', '906', '9061', '9062', '9063', '9064', '907', '9071')
   OR path LIKE '/flow/%';

UPDATE slim_admin.sys_menu
SET module_code = 'flow', parent_id = '900'
WHERE id = '808' OR path = '/help/flow';
