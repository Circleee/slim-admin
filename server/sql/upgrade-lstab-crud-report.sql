-- ============================================================================
-- SlimAdmin 低代码列表（FaLsTab）增量升级脚本（幂等，可重复执行）
-- 新增能力：
--   1. cmpt_lstab: allow_write（单表增删改开关）、show_summary（表尾合计行开关）
--   2. cmpt_lstab_field: summary_type（汇总方式）、detail_visible（详情可见）、
--      form_visible（表单可见）、form_required（表单必填）、form_readonly（编辑只读）、
--      form_control_type（表单控件类型）
-- ============================================================================

SET search_path TO slim_admin;

ALTER TABLE slim_admin.cmpt_lstab
    ADD COLUMN IF NOT EXISTS allow_write  BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS show_summary BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE slim_admin.cmpt_lstab_field
    ADD COLUMN IF NOT EXISTS summary_type      VARCHAR(16) NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS detail_visible    BOOLEAN     NOT NULL DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS form_visible      BOOLEAN     NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS form_required     BOOLEAN     NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS form_readonly     BOOLEAN     NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS form_control_type VARCHAR(32) NOT NULL DEFAULT 'INPUT';
