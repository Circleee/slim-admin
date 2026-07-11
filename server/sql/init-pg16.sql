-- ============================================================================
-- SlimAdmin 主系统 PostgreSQL 初始化建表与种子脚本（含 RBAC 权限与用户管理）
-- 目标库：PostgreSQL 16+ / Schema: slim_admin
-- ============================================================================

CREATE SCHEMA IF NOT EXISTS slim_admin;
SET search_path TO slim_admin;

-- 菜单模块表（支持同一套后台权限体系下按模块划分管理后台与多个独立前台应用的菜单树）
CREATE TABLE IF NOT EXISTS sys_menu_module (
    id              VARCHAR(32)  PRIMARY KEY,
    module_code     VARCHAR(64)  NOT NULL,
    module_name     VARCHAR(128) NOT NULL,
    sort_no         INT          NOT NULL DEFAULT 0,
    disabled        BOOLEAN      NOT NULL DEFAULT FALSE,
    remark          TEXT,
    create_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT     NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_menu_module_code_active ON sys_menu_module (module_code) WHERE deleted = 0;

CREATE TABLE IF NOT EXISTS sys_area (
    id              VARCHAR(32)  PRIMARY KEY,
    area_code       VARCHAR(32)  NOT NULL,
    area_name       VARCHAR(128) NOT NULL,
    area_type       VARCHAR(32)  DEFAULT 'DISTRICT',
    parent_id       VARCHAR(32)  DEFAULT '0',
    short_name      VARCHAR(64),
    pinyin          VARCHAR(128),
    sort_no         INT          NOT NULL DEFAULT 0,
    disabled        BOOLEAN      NOT NULL DEFAULT FALSE,
    create_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT     NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_sys_area_code ON sys_area (area_code);

CREATE TABLE IF NOT EXISTS sys_org (
    id              VARCHAR(32)  PRIMARY KEY,
    org_code        VARCHAR(32)  NOT NULL,
    org_name        VARCHAR(160) NOT NULL,
    parent_id       VARCHAR(32)  DEFAULT '0',
    area_code       VARCHAR(32),
    area_name       VARCHAR(128),
    org_type        VARCHAR(64),
    short_name      VARCHAR(64),
    independent     BOOLEAN      NOT NULL DEFAULT FALSE,
    formal          BOOLEAN      NOT NULL DEFAULT TRUE,
    disabled        BOOLEAN      NOT NULL DEFAULT FALSE,
    sort_no         INT          NOT NULL DEFAULT 0,
    address         VARCHAR(255),
    create_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT     NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_sys_org_area ON sys_org (area_code);
CREATE INDEX IF NOT EXISTS idx_sys_org_code ON sys_org (org_code);

CREATE TABLE IF NOT EXISTS sys_user (
    id              VARCHAR(32)  PRIMARY KEY,
    username        VARCHAR(64)  NOT NULL UNIQUE,
    real_name       VARCHAR(64)  NOT NULL,
    employee_no     VARCHAR(32),
    id_card         VARCHAR(32),
    phone           VARCHAR(32),
    email           VARCHAR(128),
    password_hash   VARCHAR(128) NOT NULL,
    org_id          VARCHAR(32),
    org_code        VARCHAR(32),
    org_name        VARCHAR(160),
    gender          VARCHAR(8)   DEFAULT '1',
    external        BOOLEAN      NOT NULL DEFAULT FALSE,
    disabled        BOOLEAN      NOT NULL DEFAULT FALSE,
    remark          TEXT,
    expire_time     TIMESTAMP,
    create_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT     NOT NULL DEFAULT 0
);

-- RBAC 角色表
CREATE TABLE IF NOT EXISTS sys_role (
    id              VARCHAR(32)  PRIMARY KEY,
    role_code       VARCHAR(64)  NOT NULL UNIQUE,
    role_name       VARCHAR(128) NOT NULL,
    sort_no         INT          NOT NULL DEFAULT 0,
    disabled        BOOLEAN      NOT NULL DEFAULT FALSE,
    remark          TEXT,
    create_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT     NOT NULL DEFAULT 0
);

-- RBAC 菜单与按钮权限表（menu_type: M=目录, C=菜单, F=按钮权限）
CREATE TABLE IF NOT EXISTS sys_menu (
    id              VARCHAR(32)  PRIMARY KEY,
    module_code     VARCHAR(64)  NOT NULL DEFAULT 'admin',
    parent_id       VARCHAR(32)  NOT NULL DEFAULT '0',
    menu_type       VARCHAR(8)   NOT NULL DEFAULT 'C',
    menu_name       VARCHAR(128) NOT NULL,
    path            VARCHAR(200) DEFAULT '',
    component       VARCHAR(255) DEFAULT '',
    icon            VARCHAR(64)  DEFAULT '',
    open_mode       VARCHAR(16)  NOT NULL DEFAULT 'INTERNAL',
    perm_code       VARCHAR(128) DEFAULT '',
    sort_no         INT          NOT NULL DEFAULT 0,
    visible         BOOLEAN      NOT NULL DEFAULT TRUE,
    disabled        BOOLEAN      NOT NULL DEFAULT FALSE,
    create_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT     NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_sys_menu_parent ON sys_menu (parent_id, sort_no);
CREATE INDEX IF NOT EXISTS idx_sys_menu_module ON sys_menu (module_code, parent_id, sort_no);

-- 用户-角色关联表
CREATE TABLE IF NOT EXISTS sys_user_role (
    user_id         VARCHAR(32)  NOT NULL,
    role_id         VARCHAR(32)  NOT NULL,
    PRIMARY KEY (user_id, role_id)
);

-- 角色-菜单关联表
CREATE TABLE IF NOT EXISTS sys_role_menu (
    role_id         VARCHAR(32)  NOT NULL,
    menu_id         VARCHAR(32)  NOT NULL,
    PRIMARY KEY (role_id, menu_id)
);

CREATE TABLE IF NOT EXISTS sys_cache_init (
    cache_key       VARCHAR(64)  PRIMARY KEY,
    cache_name      VARCHAR(128) NOT NULL,
    initialized     BOOLEAN      NOT NULL DEFAULT FALSE,
    update_time     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 种子数据：内置菜单模块（admin = 默认管理后台）
INSERT INTO sys_menu_module (id, module_code, module_name, sort_no, disabled, remark) VALUES
('1', 'admin', '管理后台', 1, FALSE, '默认主后台管理菜单模块')
ON CONFLICT (id) DO NOTHING;

-- 种子数据：行政区划
INSERT INTO sys_area (id, area_code, area_name, area_type, parent_id, short_name, sort_no) VALUES
('440300', '440300', '广东省深圳市', 'CITY',     '0',      '深圳', 1),
('440304', '440304', '福田区',       'DISTRICT', '440300', '福田', 2),
('440305', '440305', '南山区',       'DISTRICT', '440300', '南山', 3),
('440303', '440303', '罗湖区',       'DISTRICT', '440300', '罗湖', 4),
('440306', '440306', '宝安区',       'DISTRICT', '440300', '宝安', 5)
ON CONFLICT (id) DO NOTHING;

-- 种子数据：组织机构
INSERT INTO sys_org (id, org_code, org_name, parent_id, area_code, area_name, org_type, short_name, independent, formal, disabled, sort_no) VALUES
('100001', 'ORG-HQ-001',  '集团总部',       '0',      '440300', '广东省深圳市', '总部',     '总部',     FALSE, TRUE,  FALSE, 1),
('100002', 'ORG-SZ-FT01', '华南研发中心',   '100001', '440304', '福田区',       '研发部门', '华南研发', FALSE, TRUE,  FALSE, 2),
('100003', 'ORG-SZ-NS01', '产品与设计部',   '100001', '440305', '南山区',       '职能部门', '产品设计', FALSE, TRUE,  FALSE, 3),
('100004', 'ORG-SZ-BA01', '运营服务中心',   '100001', '440306', '宝安区',       '业务部门', '运营服务', FALSE, TRUE,  FALSE, 4),
('100005', 'ORG-SZ-LH01', '创新业务试点组', '100001', '440303', '罗湖区',       '项目组',   '试点组',   FALSE, FALSE, TRUE,  5)
ON CONFLICT (id) DO NOTHING;

INSERT INTO sys_cache_init (cache_key, cache_name, initialized) VALUES
('dic',   '数据字典缓存', TRUE),
('area',  '行政区域缓存', FALSE),
('org',   '组织机构缓存', FALSE),
('user',  '用户与角色缓存', TRUE),
('param', '系统参数缓存', FALSE)
ON CONFLICT (cache_key) DO NOTHING;

-- 种子数据：默认账号（BCrypt 随机加盐加密存储，默认密码均为 1）
-- admin / 1 (超级管理员)  |  admin_sz / 1 (系统运维员)
INSERT INTO sys_user (id, username, real_name, employee_no, phone, email, password_hash, org_id, org_code, org_name, gender, disabled, remark) VALUES
('10001', 'admin',    '系统管理员', 'E0001', '13800138000', 'admin@slimadmin.local',  '$2a$10$R01N/1eQPWwnutsoy031F.ZvpObCnAuyuAFRpBjXZf4t21il9lkKK', '100001', 'ORG-HQ-001',  '集团总部',     '1', FALSE, '内置超级管理员'),
('10002', 'admin_sz', '陈志远',     'E0002', '13800138001', 'chenzy@slimadmin.local', '$2a$10$u7UEDXLncxhoqV1fl6r9beg4lrmrfHXoKK8/qGnX0NGt5lIE67hFO', '100002', 'ORG-SZ-FT01', '华南研发中心', '1', FALSE, '系统运维与业务管理员')
ON CONFLICT (username) DO UPDATE SET phone = EXCLUDED.phone, email = EXCLUDED.email, remark = EXCLUDED.remark;

-- 种子数据：角色
INSERT INTO sys_role (id, role_code, role_name, sort_no, disabled, remark) VALUES
('1', 'ROLE_ADMIN', '超级管理员', 1, FALSE, '拥有主系统全部菜单与按钮权限'),
('2', 'ROLE_OPS',   '系统运维员', 2, FALSE, '可查看首页、机构与用户信息，不含角色与菜单修改权限'),
('3', 'ROLE_USER',  '普通用户',   3, FALSE, '仅具备系统首页与基础查看权限')
ON CONFLICT (id) DO NOTHING;

-- 种子数据：菜单与按钮权限树
INSERT INTO sys_menu (id, parent_id, menu_type, menu_name, path, icon, perm_code, sort_no, visible, disabled) VALUES
('100',  '0',   'C', '系统首页',   '/home',                  'Odometer',       'sys:home:view',      1, TRUE, FALSE),
('200',  '0',   'M', '组织权限',   '/perm',                  'Avatar',         '',                   2, TRUE, FALSE),
('201',  '200', 'C', '机构管理',   '/orgUser/organizational','OfficeBuilding', 'sys:org:list',       1, TRUE, FALSE),
('2011', '201', 'F', '机构新增',   '',                       '',               'sys:org:add',        1, TRUE, FALSE),
('2012', '201', 'F', '机构编辑',   '',                       '',               'sys:org:edit',       2, TRUE, FALSE),
('2013', '201', 'F', '机构删除',   '',                       '',               'sys:org:delete',     3, TRUE, FALSE),
('202',  '200', 'C', '用户管理',   '/orgUser/user',          'User',           'sys:user:list',      2, TRUE, FALSE),
('2021', '202', 'F', '用户新增',   '',                       '',               'sys:user:add',       1, TRUE, FALSE),
('2022', '202', 'F', '用户编辑',   '',                       '',               'sys:user:edit',      2, TRUE, FALSE),
('2023', '202', 'F', '用户删除',   '',                       '',               'sys:user:delete',    3, TRUE, FALSE),
('2024', '202', 'F', '重置密码',   '',                       '',               'sys:user:resetPwd',  4, TRUE, FALSE),
('2025', '202', 'F', '分配角色',   '',                       '',               'sys:user:assignRole',5, TRUE, FALSE),
('203',  '200', 'C', '角色管理',   '/perm/role',             'UserFilled',     'sys:role:list',      3, TRUE, FALSE),
('2031', '203', 'F', '角色新增',   '',                       '',               'sys:role:add',       1, TRUE, FALSE),
('2032', '203', 'F', '角色编辑',   '',                       '',               'sys:role:edit',      2, TRUE, FALSE),
('2033', '203', 'F', '角色删除',   '',                       '',               'sys:role:delete',    3, TRUE, FALSE),
('2034', '203', 'F', '菜单授权',   '',                       '',               'sys:role:assignMenu',4, TRUE, FALSE),
('204',  '200', 'C', '菜单权限',   '/perm/menu',             'Menu',           'sys:menu:list',      4, TRUE, FALSE),
('2041', '204', 'F', '菜单新增',   '',                       '',               'sys:menu:add',       1, TRUE, FALSE),
('2042', '204', 'F', '菜单编辑',   '',                       '',               'sys:menu:edit',      2, TRUE, FALSE),
('2043', '204', 'F', '菜单删除',   '',                       '',               'sys:menu:delete',    3, TRUE, FALSE)
ON CONFLICT (id) DO NOTHING;

-- 种子数据：用户-角色绑定
INSERT INTO sys_user_role (user_id, role_id) VALUES
('10001', '1'),
('10002', '2')
ON CONFLICT (user_id, role_id) DO NOTHING;

-- 种子数据：角色-菜单绑定（超级管理员全量；运维员含首页+机构查看+用户查看；普通用户仅首页）
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT '1', id FROM sys_menu
ON CONFLICT (role_id, menu_id) DO NOTHING;

INSERT INTO sys_role_menu (role_id, menu_id) VALUES
('2', '100'), ('2', '200'), ('2', '201'), ('2', '202'),
('3', '100')
ON CONFLICT (role_id, menu_id) DO NOTHING;
