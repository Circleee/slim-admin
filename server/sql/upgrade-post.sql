-- ============================================================================
-- SlimAdmin 岗位管理（sys_post / sys_user_post）与菜单权限增量升级脚本（幂等）
-- ============================================================================

SET search_path TO slim_admin;

CREATE TABLE IF NOT EXISTS slim_admin.sys_post (
    id          VARCHAR(64)  PRIMARY KEY,
    post_code   VARCHAR(64)  NOT NULL,
    post_name   VARCHAR(100) NOT NULL,
    sort_no     INT          NOT NULL DEFAULT 10,
    disabled    BOOLEAN      NOT NULL DEFAULT FALSE,
    remark      VARCHAR(500) NOT NULL DEFAULT '',
    create_by   VARCHAR(64),
    update_by   VARCHAR(64),
    create_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted     SMALLINT     NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_post_code
    ON slim_admin.sys_post (post_code) WHERE deleted = 0;

CREATE TABLE IF NOT EXISTS slim_admin.sys_user_post (
    user_id VARCHAR(64) NOT NULL,
    post_id VARCHAR(64) NOT NULL,
    PRIMARY KEY (user_id, post_id)
);

CREATE INDEX IF NOT EXISTS idx_sys_user_post_post_id
    ON slim_admin.sys_user_post (post_id);

INSERT INTO slim_admin.sys_post (id, post_code, post_name, sort_no, disabled, remark) VALUES
    ('3001', 'CEO',       '总经理',     1, FALSE, '公司最高经营管理岗'),
    ('3002', 'DEPT_MGR',  '部门经理',   2, FALSE, '部门负责人与业务审批岗'),
    ('3003', 'TECH_LEAD', '技术负责人', 3, FALSE, '技术架构与评审负责岗'),
    ('3004', 'STAFF',     '业务专员',   4, FALSE, '标准业务执行岗')
ON CONFLICT (id) DO NOTHING;

INSERT INTO slim_admin.sys_menu (
    id, parent_id, menu_type, menu_name, path, icon, perm_code, sort_no, visible, disabled, module_code
) VALUES
    ('205',  '200', 'C', '岗位管理', '/orgUser/post', 'Suitcase', 'sys:post:list',   5, TRUE, FALSE, 'admin'),
    ('2051', '205', 'F', '岗位新增', '',              '',         'sys:post:add',    1, TRUE, FALSE, 'admin'),
    ('2052', '205', 'F', '岗位编辑', '',              '',         'sys:post:edit',   2, TRUE, FALSE, 'admin'),
    ('2053', '205', 'F', '岗位删除', '',              '',         'sys:post:delete', 3, TRUE, FALSE, 'admin')
ON CONFLICT (id) DO NOTHING;

INSERT INTO slim_admin.sys_role_menu (role_id, menu_id)
SELECT '1', m.id
FROM slim_admin.sys_menu m
WHERE m.id IN ('205', '2051', '2052', '2053')
ON CONFLICT (role_id, menu_id) DO NOTHING;
