-- ============================================================================
-- SlimAdmin 树形字典 & 在线用户管理升级脚本（幂等，PostgreSQL 16+）
-- 包含：
--   1. sys_dict_type 扩展 is_tree（是否树形字典）与 parent_col（动态表上级列）
--   2. sys_dict_data 扩展 parent_id（父节点 ID，'0' 表示顶级节点）
--   3. 预置静态树形字典「业务事项分类 (biz_issue_category)」，并将动态表字典 dyn_org_list 升级为树形
--   4. 新增「日志审计 -> 在线用户」菜单与「强制下线」按钮权限
-- ============================================================================

SET search_path TO slim_admin;

-- 1. 字典类型与字典项表扩展树形字段
ALTER TABLE slim_admin.sys_dict_type ADD COLUMN IF NOT EXISTS is_tree    BOOLEAN     NOT NULL DEFAULT FALSE;
ALTER TABLE slim_admin.sys_dict_type ADD COLUMN IF NOT EXISTS parent_col VARCHAR(64) DEFAULT '';
ALTER TABLE slim_admin.sys_dict_data ADD COLUMN IF NOT EXISTS parent_id  VARCHAR(32) NOT NULL DEFAULT '0';
CREATE INDEX IF NOT EXISTS idx_sys_dict_data_parent ON slim_admin.sys_dict_data (dict_type, parent_id, sort_no);

-- 2. 将动态表字典「组织机构字典 (dyn_org_list)」升级为树形结构（自动按 sys_org.parent_id 组装树）
UPDATE slim_admin.sys_dict_type
SET is_tree = TRUE, parent_col = 'parent_id'
WHERE dict_type = 'dyn_org_list';

-- 3. 预置静态树形字典示例：「业务事项分类 (biz_issue_category)」
INSERT INTO slim_admin.sys_dict_type (
    id, dict_name, dict_type, source_type, is_tree, disabled, remark
) VALUES (
    'dt2003', '业务事项分类', 'biz_issue_category', 'STATIC', TRUE, FALSE, '多级树形字典示例，支持级联下拉选择与表格标签翻译'
) ON CONFLICT (id) DO NOTHING;

INSERT INTO slim_admin.sys_dict_data (
    id, dict_type, parent_id, dict_label, dict_value, tag_type, sort_no, is_default, disabled, remark
) VALUES
('dd_cat_1',   'biz_issue_category', '0',        '技术支持',   'tech',           'primary', 10, FALSE, FALSE, 'IT 与研发支持类事项'),
('dd_cat_1_1', 'biz_issue_category', 'dd_cat_1', '网络故障',   'tech_network',   'danger',  11, FALSE, FALSE, '局域网/专线/VPN 连接异常'),
('dd_cat_1_2', 'biz_issue_category', 'dd_cat_1', '系统异常',   'tech_system',    'warning', 12, FALSE, FALSE, '业务系统报错或性能问题'),
('dd_cat_1_3', 'biz_issue_category', 'dd_cat_1', '账号与权限', 'tech_auth',      'primary', 13, FALSE, FALSE, '开通账号、角色变更、权限申请'),
('dd_cat_2',   'biz_issue_category', '0',        '行政服务',   'admin',          'success', 20, FALSE, FALSE, '日常行政与办公保障'),
('dd_cat_2_1', 'biz_issue_category', 'dd_cat_2', '资产领用',   'admin_asset',    'success', 21, FALSE, FALSE, '办公电脑与外设申领'),
('dd_cat_2_2', 'biz_issue_category', 'dd_cat_2', '会议室预订', 'admin_meeting',  'info',    22, FALSE, FALSE, '大型会议室与设备保障'),
('dd_cat_3',   'biz_issue_category', '0',        '财务核算',   'finance',        'warning', 30, FALSE, FALSE, '费用报销与合同付款'),
('dd_cat_3_1', 'biz_issue_category', 'dd_cat_3', '差旅报销',   'finance_travel', 'warning', 31, FALSE, FALSE, '出差机酒与补贴报销'),
('dd_cat_3_2', 'biz_issue_category', 'dd_cat_3', '合同审批',   'finance_contract','primary',32, FALSE, FALSE, '采购及销售合同财务复核')
ON CONFLICT (id) DO NOTHING;

-- 4. 新增「日志审计 -> 在线用户」菜单与按钮权限
INSERT INTO slim_admin.sys_menu (id, parent_id, menu_type, menu_name, path, icon, perm_code, sort_no, visible, disabled) VALUES
('403',  '400', 'C', '在线用户', '/log/online', 'Monitor', 'sys:online:list',        3, TRUE, FALSE),
('4031', '403', 'F', '强制下线', '',            '',        'sys:online:forceLogout', 1, TRUE, FALSE)
ON CONFLICT (id) DO NOTHING;

-- 超级管理员自动拥有全部菜单权限
INSERT INTO slim_admin.sys_role_menu (role_id, menu_id)
SELECT '1', id FROM slim_admin.sys_menu WHERE id IN ('403', '4031')
ON CONFLICT (role_id, menu_id) DO NOTHING;
