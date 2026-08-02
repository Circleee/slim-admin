package com.slimadmin.system.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 岗位管理表（sys_post / sys_user_post）与菜单权限幂等自迁移
 */
@Slf4j
@Component
@Order(5)
@RequiredArgsConstructor
public class SysPostSchemaMigrationRunner implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        try {
            jdbcTemplate.execute("""
                    CREATE TABLE IF NOT EXISTS sys_post (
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
                    )
                    """);
            jdbcTemplate.execute("""
                    CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_post_code
                        ON sys_post (post_code) WHERE deleted = 0
                    """);
            jdbcTemplate.execute("""
                    CREATE TABLE IF NOT EXISTS sys_user_post (
                        user_id VARCHAR(64) NOT NULL,
                        post_id VARCHAR(64) NOT NULL,
                        PRIMARY KEY (user_id, post_id)
                    )
                    """);
            jdbcTemplate.execute("""
                    CREATE INDEX IF NOT EXISTS idx_sys_user_post_post_id
                        ON sys_user_post (post_id)
                    """);

            // 预置通用企业岗位种子（仅当表为空时补齐，避免重复或覆盖客户自定义数据）
            Integer existingCount = jdbcTemplate.queryForObject(
                    "SELECT COUNT(1) FROM sys_post WHERE deleted = 0", Integer.class
            );
            if (existingCount == null || existingCount == 0) {
                jdbcTemplate.execute("""
                        INSERT INTO sys_post (id, post_code, post_name, sort_no, disabled, remark) VALUES
                            ('3001', 'CEO',      '总经理',     1, FALSE, '公司最高经营管理岗'),
                            ('3002', 'DEPT_MGR', '部门经理',   2, FALSE, '部门负责人与业务审批岗'),
                            ('3003', 'TECH_LEAD','技术负责人', 3, FALSE, '技术架构与评审负责岗'),
                            ('3004', 'STAFF',    '业务专员',   4, FALSE, '标准业务执行岗')
                        ON CONFLICT (id) DO NOTHING
                        """);
            }

            // 幂等补齐组织权限（200）下的岗位管理菜单（205）与按钮权限（2051~2053）
            jdbcTemplate.execute("""
                    INSERT INTO sys_menu (
                        id, parent_id, menu_type, menu_name, path, icon, perm_code, sort_no, visible, disabled, module_code
                    ) VALUES
                        ('205',  '200', 'C', '岗位管理', '/orgUser/post', 'Suitcase', 'sys:post:list',   5, TRUE, FALSE, 'admin'),
                        ('2051', '205', 'F', '岗位新增', '',              '',         'sys:post:add',    1, TRUE, FALSE, 'admin'),
                        ('2052', '205', 'F', '岗位编辑', '',              '',         'sys:post:edit',   2, TRUE, FALSE, 'admin'),
                        ('2053', '205', 'F', '岗位删除', '',              '',         'sys:post:delete', 3, TRUE, FALSE, 'admin')
                    ON CONFLICT (id) DO NOTHING
                    """);

            jdbcTemplate.execute("""
                    INSERT INTO sys_role_menu (role_id, menu_id)
                    SELECT '1', m.id
                    FROM sys_menu m
                    WHERE m.id IN ('205', '2051', '2052', '2053')
                    ON CONFLICT (role_id, menu_id) DO NOTHING
                    """);
        } catch (Exception e) {
            log.warn("sys_post 表与菜单自迁移跳过：{}", e.getMessage());
        }
    }
}
