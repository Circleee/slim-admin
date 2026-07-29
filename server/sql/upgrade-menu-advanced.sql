-- ============================================================================
-- SlimAdmin 菜单增强能力增量升级脚本（幂等，PostgreSQL 16+）
-- 新增字段：
--   1. frame_src / frame_loading       内嵌 iframe 外站地址与首次加载动画开关
--   2. keep_alive                      单菜单 keep-alive 缓存开关（默认 TRUE）
--   3. hidden_tag / fixed_tag          标签页隐藏与常驻固定开关
--   4. active_path                     隐藏页打开时指定高亮归属菜单路径
--   5. show_parent                     目录仅 1 个子菜单时是否保留父级折叠
--   6. extra_icon / redirect           右侧附加图标或徽标、目录/路由默认重定向
--   7. enter_transition / leave_transition  单页进出场切换动效
-- ============================================================================

SET search_path TO slim_admin;

ALTER TABLE slim_admin.sys_menu
    ADD COLUMN IF NOT EXISTS frame_src        VARCHAR(512) NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS frame_loading    BOOLEAN      NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS keep_alive       BOOLEAN      NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS hidden_tag       BOOLEAN      NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS fixed_tag        BOOLEAN      NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS active_path      VARCHAR(255) NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS show_parent      BOOLEAN      NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS extra_icon       VARCHAR(64)  NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS redirect         VARCHAR(255) NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS enter_transition VARCHAR(64)  NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS leave_transition VARCHAR(64)  NOT NULL DEFAULT '';
