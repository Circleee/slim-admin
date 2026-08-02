-- ============================================================================
-- SlimAdmin 清理岗位功能 + 批量生成多机构/多角色种子用户（幂等，PostgreSQL 16+）
-- 1. 移除岗位管理菜单权限及 sys_user_post / sys_post 表
-- 2. 补充多级通用企业组织机构（共 10 个节点，含二级/三级研发与业务部门）
-- 3. 补充覆盖 5 档数据权限范围的典型角色（共 7 个角色）
-- 4. 批量生成 240 条种子用户（u10001 ~ u10240，默认密码统一为 1），分散归属不同机构并绑定不同角色（含多角色组合）
-- ============================================================================

SET search_path TO slim_admin;

-- 1. 彻底清理岗位菜单权限与物理表
DELETE FROM slim_admin.sys_role_menu WHERE menu_id IN ('205', '2051', '2052', '2053');
DELETE FROM slim_admin.sys_menu WHERE id IN ('205', '2051', '2052', '2053');
UPDATE slim_admin.sys_menu SET sort_no = 1 WHERE id = '201';
UPDATE slim_admin.sys_menu SET sort_no = 2 WHERE id = '202';
UPDATE slim_admin.sys_menu SET sort_no = 3 WHERE id = '203';
UPDATE slim_admin.sys_menu SET sort_no = 4 WHERE id = '204';

DROP TABLE IF EXISTS slim_admin.sys_user_post;
DROP TABLE IF EXISTS slim_admin.sys_post;

UPDATE slim_admin.sys_notice
SET content = '平台已完成组织机构、数据字典、系统参数、数据权限、日志审计、文件存储与站内消息等核心基础能力升级，欢迎各业务团队接入使用。'
WHERE id = 'n1001';

-- 2. 补齐通用企业多级组织机构（含二、三级部门与准确 ancestors 路径）
INSERT INTO slim_admin.sys_org (id, org_code, org_name, parent_id, ancestors, area_code, area_name, org_type, short_name, independent, formal, disabled, sort_no) VALUES
('100001', 'ORG-HQ-001',  '集团总部',       '0',      '0',               '440300', '广东省深圳市', '总部',     '总部',     FALSE, TRUE,  FALSE, 1),
('100002', 'ORG-SZ-FT01', '华南研发中心',   '100001', '0,100001',        '440304', '福田区',       '研发部门', '华南研发', FALSE, TRUE,  FALSE, 2),
('100003', 'ORG-SZ-NS01', '产品与设计部',   '100001', '0,100001',        '440305', '南山区',       '职能部门', '产品设计', FALSE, TRUE,  FALSE, 3),
('100004', 'ORG-SZ-BA01', '运营服务中心',   '100001', '0,100001',        '440306', '宝安区',       '业务部门', '运营服务', FALSE, TRUE,  FALSE, 4),
('100005', 'ORG-SZ-LH01', '创新业务试点组', '100001', '0,100001',        '440303', '罗湖区',       '项目组',   '试点组',   FALSE, FALSE, TRUE,  5),
('100006', 'ORG-SZ-ARCH', '平台架构部',     '100002', '0,100001,100002', '440304', '福田区',       '研发部门', '平台架构', FALSE, TRUE,  FALSE, 6),
('100007', 'ORG-SZ-FE01', '前端工程部',     '100002', '0,100001,100002', '440304', '福田区',       '研发部门', '前端工程', FALSE, TRUE,  FALSE, 7),
('100008', 'ORG-SZ-QA01', '质量保障部',     '100002', '0,100001,100002', '440304', '福田区',       '研发部门', '质量保障', FALSE, TRUE,  FALSE, 8),
('100009', 'ORG-SZ-CS01', '客户成功部',     '100004', '0,100001,100004', '440306', '宝安区',       '业务部门', '客户成功', FALSE, TRUE,  FALSE, 9),
('100010', 'ORG-HQ-FIN1', '财务行政部',     '100001', '0,100001',        '440300', '广东省深圳市', '职能部门', '财务行政', FALSE, TRUE,  FALSE, 10)
ON CONFLICT (id) DO NOTHING;

UPDATE slim_admin.sys_org SET deleted = 0, disabled = FALSE, ancestors = '0,100001' WHERE id = '100004';

-- 3. 补齐覆盖 5 档数据权限的角色体系
INSERT INTO slim_admin.sys_role (id, role_code, role_name, data_scope, sort_no, disabled, remark) VALUES
('1', 'ROLE_ADMIN',     '超级管理员',   '1', 1, FALSE, '拥有平台全部菜单、按钮与全部数据权限'),
('2', 'ROLE_OPS',       '系统运维员',   '1', 2, FALSE, '可查看首页、机构、用户及维护应用，具备全部数据权限'),
('3', 'ROLE_USER',      '普通用户',     '5', 3, FALSE, '仅具备基础查看能力，数据范围仅限本人'),
('4', 'ROLE_DEPT_MGR',  '部门负责人',   '4', 4, FALSE, '可查看与管理本机构及下属子机构成员'),
('5', 'ROLE_ORG_STAFF', '机构专员',     '3', 5, FALSE, '仅可查看本机构内部成员与组织信息'),
('6', 'ROLE_CROSS_MGR', '跨部门协管员', '2', 6, FALSE, '自定义数据范围，可查看指定协作机构数据'),
('7', 'ROLE_AUDITOR',   '审计专员',     '1', 7, FALSE, '可查看全局操作日志、登录日志与用户清单')
ON CONFLICT (id) DO NOTHING;

UPDATE slim_admin.sys_role SET data_scope = '5' WHERE id = '3' AND role_code = 'ROLE_USER';

-- 自定义机构角色（跨部门协管员 -> 华南研发中心 + 产品与设计部）
INSERT INTO slim_admin.sys_role_org (role_id, org_id) VALUES
('6', '100002'),
('6', '100003')
ON CONFLICT (role_id, org_id) DO NOTHING;

-- 为新增角色配置菜单权限
INSERT INTO slim_admin.sys_role_menu (role_id, menu_id) VALUES
-- 部门负责人：首页 + 组织权限（机构查看 + 用户管理）
('4', '100'), ('4', '200'), ('4', '201'), ('4', '202'), ('4', '2021'), ('4', '2022'),
-- 机构专员：首页 + 机构查看 + 用户查看
('5', '100'), ('5', '200'), ('5', '201'), ('5', '202'),
-- 跨部门协管员：首页 + 机构查看 + 用户查看
('6', '100'), ('6', '200'), ('6', '201'), ('6', '202'),
-- 审计专员：首页 + 用户查看 + 操作日志 + 登录日志
('7', '100'), ('7', '200'), ('7', '202'), ('7', '400'), ('7', '401'), ('7', '402')
ON CONFLICT (role_id, menu_id) DO NOTHING;

-- 4. 批量生成 240 条种子用户（u10001 ~ u10240，默认密码统一为 1），分散关联不同机构与角色
DO $$
DECLARE
    surnames TEXT[] := ARRAY[
        '陈','林','黄','张','李','王','吴','刘','蔡','杨',
        '许','郑','谢','郭','洪','曾','邱','廖','赖','周',
        '徐','苏','叶','庄','吕','江','何','萧','罗','高'
    ];
    given_names TEXT[] := ARRAY[
        '明远','嘉豪','思琪','宇航','雨桐','子轩','梓萱','俊杰',
        '欣怡','浩然','诗涵','晨曦','文博','可馨','泽宇','雅静',
        '景行','婉清','瑞霖','语嫣','承泽','芷若','修远','清雅',
        '启明','梦瑶','致远','佳宁','鸿飞','舒然','彦博','安琪'
    ];
    org_ids TEXT[] := ARRAY[
        '100001','100002','100003','100004','100006',
        '100007','100008','100009','100010'
    ];
    org_codes TEXT[] := ARRAY[
        'ORG-HQ-001','ORG-SZ-FT01','ORG-SZ-NS01','ORG-SZ-BA01','ORG-SZ-ARCH',
        'ORG-SZ-FE01','ORG-SZ-QA01','ORG-SZ-CS01','ORG-HQ-FIN1'
    ];
    org_names TEXT[] := ARRAY[
        '集团总部','华南研发中心','产品与设计部','运营服务中心','平台架构部',
        '前端工程部','质量保障部','客户成功部','财务行政部'
    ];
    phone_prefixes TEXT[] := ARRAY['138','139','158','159','186','188','136','137'];
    pwd_hash CONSTANT TEXT := '$2a$10$R01N/1eQPWwnutsoy031F.ZvpObCnAuyuAFRpBjXZf4t21il9lkKK';
    i INT;
    v_uid TEXT;
    v_uname TEXT;
    v_real TEXT;
    v_emp TEXT;
    v_phone TEXT;
    v_email TEXT;
    v_org_idx INT;
    v_gender TEXT;
    v_disabled BOOLEAN;
    v_remark TEXT;
    v_role1 TEXT;
    v_role2 TEXT;
    v_ctime TIMESTAMP;
BEGIN
    FOR i IN 1..240 LOOP
        v_uid := (20000 + i)::TEXT;
        v_uname := 'u' || (10000 + i)::TEXT;
        v_real := surnames[((i - 1) % array_length(surnames, 1)) + 1]
                  || given_names[(((i - 1) * 7 + (i / 3)) % array_length(given_names, 1)) + 1];
        v_emp := 'E' || LPAD((1000 + i)::TEXT, 4, '0');
        v_phone := phone_prefixes[((i - 1) % array_length(phone_prefixes, 1)) + 1]
                   || LPAD((10234500 + i * 73)::TEXT, 8, '0');
        v_email := v_uname || '@slimadmin.local';
        v_org_idx := ((i - 1) % array_length(org_ids, 1)) + 1;
        v_gender := CASE WHEN (i % 5) IN (0, 2) THEN '2' ELSE '1' END;
        v_disabled := (i % 19 = 0);
        v_ctime := CURRENT_TIMESTAMP - ((241 - i) || ' hours')::INTERVAL;

        -- 角色分布：覆盖 部门负责人(4) / 机构专员(5) / 跨部门协管员(6) / 审计专员(7) / 系统运维员(2) / 普通用户(3)
        CASE (i % 10)
            WHEN 0 THEN v_role1 := '4'; v_role2 := '7'; v_remark := '部门负责人兼审计协管';
            WHEN 1 THEN v_role1 := '5'; v_role2 := NULL; v_remark := '机构日常业务专员';
            WHEN 2 THEN v_role1 := '3'; v_role2 := NULL; v_remark := '常规业务成员';
            WHEN 3 THEN v_role1 := '4'; v_role2 := NULL; v_remark := '部门团队负责人';
            WHEN 4 THEN v_role1 := '5'; v_role2 := '3'; v_remark := '机构专员（基础权限）';
            WHEN 5 THEN v_role1 := '6'; v_role2 := NULL; v_remark := '跨部门协同专员';
            WHEN 6 THEN v_role1 := '3'; v_role2 := NULL; v_remark := '常规业务成员';
            WHEN 7 THEN v_role1 := '7'; v_role2 := NULL; v_remark := '合规与日志审计专员';
            WHEN 8 THEN v_role1 := '2'; v_role2 := '6'; v_remark := '平台运维与跨部门协管';
            ELSE        v_role1 := '3'; v_role2 := '5'; v_remark := '业务骨干成员';
        END CASE;

        INSERT INTO slim_admin.sys_user (
            id, username, real_name, employee_no, phone, email,
            password_hash, org_id, org_code, org_name, gender,
            disabled, remark, create_by, create_time
        ) VALUES (
            v_uid, v_uname, v_real, v_emp, v_phone, v_email,
            pwd_hash, org_ids[v_org_idx], org_codes[v_org_idx], org_names[v_org_idx], v_gender,
            v_disabled, v_remark, 'admin', v_ctime
        ) ON CONFLICT (username) DO NOTHING;

        INSERT INTO slim_admin.sys_user_role (user_id, role_id)
        VALUES (v_uid, v_role1)
        ON CONFLICT (user_id, role_id) DO NOTHING;

        IF v_role2 IS NOT NULL THEN
            INSERT INTO slim_admin.sys_user_role (user_id, role_id)
            VALUES (v_uid, v_role2)
            ON CONFLICT (user_id, role_id) DO NOTHING;
        END IF;
    END LOOP;
END $$;
