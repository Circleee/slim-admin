-- =============================================================================
-- SlimAdmin 模式 A（单后端多模块）业务应用独立 Schema 建表示范脚本
-- 应用编码：demo（协同办公示例应用）
-- 隔离策略：独立 PostgreSQL Schema（app_demo），与主系统底座 slim_admin 完全隔离
-- 实体映射：在 MyBatis-Plus 实体上显式声明 @TableName("app_demo.demo_notice")
-- =============================================================================

CREATE SCHEMA IF NOT EXISTS app_demo;

CREATE TABLE IF NOT EXISTS app_demo.demo_notice (
    id          VARCHAR(64)  PRIMARY KEY,
    title       VARCHAR(200) NOT NULL,
    category    VARCHAR(64)  NOT NULL DEFAULT '企业公告',
    content     TEXT,
    status      VARCHAR(32)  NOT NULL DEFAULT 'PUBLISHED',
    deleted     SMALLINT     NOT NULL DEFAULT 0,
    create_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON SCHEMA app_demo IS '示例业务应用（slim-app-demo）独立数据空间';
COMMENT ON TABLE app_demo.demo_notice IS '示例公告表';
