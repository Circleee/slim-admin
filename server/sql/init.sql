-- ============================================================================
-- SlimAdmin 数据库全量初始化脚本（PostgreSQL 16+，幂等可执行）
-- 说明：
--   1. 包含 slim_admin（52 张业务底座表）与 app_demo（1 张示例应用表）的全部表结构与索引；
--   2. 包含系统启动与运行所需的最小必要基础数据（超管 admin / 密码 1、基础菜单与字典参数等）；
--   3. 全新部署仅需导入本文件即可启动运行；如需演示/测试数据，请再增量导入 demo.sql。
-- ============================================================================

CREATE SCHEMA IF NOT EXISTS slim_admin;
SET search_path TO slim_admin;

-- ============================================================================
-- 第一部分：核心表结构与索引 (Schema: slim_admin)
-- ============================================================================

CREATE TABLE IF NOT EXISTS slim_admin.sys_menu_module (
    id character varying(32) NOT NULL,
    module_code character varying(64) NOT NULL,
    module_name character varying(128) NOT NULL,
    sort_no integer NOT NULL DEFAULT 0,
    disabled boolean NOT NULL DEFAULT false,
    remark text,
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    create_by character varying(64),
    update_by character varying(64),
    CONSTRAINT sys_menu_module_pkey PRIMARY KEY (id)
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_menu_module_code_active ON slim_admin.sys_menu_module USING btree (module_code) WHERE (deleted = 0);

CREATE TABLE IF NOT EXISTS slim_admin.sys_area (
    id character varying(32) NOT NULL,
    area_code character varying(32) NOT NULL,
    area_name character varying(128) NOT NULL,
    area_type character varying(32) DEFAULT 'DISTRICT'::character varying,
    parent_id character varying(32) DEFAULT '0'::character varying,
    short_name character varying(64),
    pinyin character varying(128),
    sort_no integer NOT NULL DEFAULT 0,
    disabled boolean NOT NULL DEFAULT false,
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    create_by character varying(64),
    update_by character varying(64),
    CONSTRAINT sys_area_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_sys_area_code ON slim_admin.sys_area USING btree (area_code);

CREATE TABLE IF NOT EXISTS slim_admin.sys_org (
    id character varying(32) NOT NULL,
    org_code character varying(32) NOT NULL,
    org_name character varying(160) NOT NULL,
    parent_id character varying(32) DEFAULT '0'::character varying,
    area_code character varying(32),
    area_name character varying(128),
    org_type character varying(64),
    short_name character varying(64),
    independent boolean NOT NULL DEFAULT false,
    formal boolean NOT NULL DEFAULT true,
    disabled boolean NOT NULL DEFAULT false,
    sort_no integer NOT NULL DEFAULT 0,
    address character varying(255),
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    create_by character varying(64),
    update_by character varying(64),
    ancestors character varying(512) NOT NULL DEFAULT '0'::character varying,
    CONSTRAINT sys_org_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_sys_org_area ON slim_admin.sys_org USING btree (area_code);
CREATE INDEX IF NOT EXISTS idx_sys_org_code ON slim_admin.sys_org USING btree (org_code);
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_org_org_code_active ON slim_admin.sys_org USING btree (org_code) WHERE (deleted = 0);

CREATE TABLE IF NOT EXISTS slim_admin.sys_post (
    id character varying(64) NOT NULL,
    post_code character varying(64) NOT NULL,
    post_name character varying(100) NOT NULL,
    sort_no integer NOT NULL DEFAULT 10,
    disabled boolean NOT NULL DEFAULT false,
    remark character varying(500) NOT NULL DEFAULT ''::character varying,
    create_by character varying(64),
    update_by character varying(64),
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    CONSTRAINT sys_post_pkey PRIMARY KEY (id)
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_post_code ON slim_admin.sys_post USING btree (post_code) WHERE (deleted = 0);

CREATE TABLE IF NOT EXISTS slim_admin.sys_user (
    id character varying(32) NOT NULL,
    username character varying(64) NOT NULL,
    real_name character varying(64) NOT NULL,
    employee_no character varying(32),
    id_card character varying(32),
    phone character varying(32),
    email character varying(128),
    password_hash character varying(128) NOT NULL,
    org_id character varying(32),
    org_code character varying(32),
    org_name character varying(160),
    gender character varying(8) DEFAULT '1'::character varying,
    external boolean NOT NULL DEFAULT false,
    disabled boolean NOT NULL DEFAULT false,
    remark text,
    expire_time timestamp without time zone,
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    create_by character varying(64),
    update_by character varying(64),
    avatar character varying(512) DEFAULT ''::character varying,
    CONSTRAINT sys_user_pkey PRIMARY KEY (id)
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_user_username_active ON slim_admin.sys_user USING btree (username) WHERE (deleted = 0);

CREATE TABLE IF NOT EXISTS slim_admin.sys_user_post (
    user_id character varying(64) NOT NULL,
    post_id character varying(64) NOT NULL,
    CONSTRAINT sys_user_post_pkey PRIMARY KEY (user_id, post_id)
);
CREATE INDEX IF NOT EXISTS idx_sys_user_post_post_id ON slim_admin.sys_user_post USING btree (post_id);

CREATE TABLE IF NOT EXISTS slim_admin.sys_role (
    id character varying(32) NOT NULL,
    role_code character varying(64) NOT NULL,
    role_name character varying(128) NOT NULL,
    sort_no integer NOT NULL DEFAULT 0,
    disabled boolean NOT NULL DEFAULT false,
    remark text,
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    create_by character varying(64),
    update_by character varying(64),
    data_scope character varying(8) NOT NULL DEFAULT '1'::character varying,
    CONSTRAINT sys_role_pkey PRIMARY KEY (id)
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_role_role_code_active ON slim_admin.sys_role USING btree (role_code) WHERE (deleted = 0);

CREATE TABLE IF NOT EXISTS slim_admin.sys_user_role (
    user_id character varying(32) NOT NULL,
    role_id character varying(32) NOT NULL,
    CONSTRAINT sys_user_role_pkey PRIMARY KEY (user_id, role_id)
);

CREATE TABLE IF NOT EXISTS slim_admin.sys_menu (
    id character varying(32) NOT NULL,
    module_code character varying(64) NOT NULL DEFAULT 'admin'::character varying,
    parent_id character varying(32) NOT NULL DEFAULT '0'::character varying,
    menu_type character varying(8) NOT NULL DEFAULT 'C'::character varying,
    menu_name character varying(128) NOT NULL,
    path character varying(200) DEFAULT ''::character varying,
    component character varying(255) DEFAULT ''::character varying,
    icon character varying(64) DEFAULT ''::character varying,
    open_mode character varying(16) NOT NULL DEFAULT 'INTERNAL'::character varying,
    perm_code character varying(128) DEFAULT ''::character varying,
    sort_no integer NOT NULL DEFAULT 0,
    visible boolean NOT NULL DEFAULT true,
    disabled boolean NOT NULL DEFAULT false,
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    frame_src character varying(512) NOT NULL DEFAULT ''::character varying,
    frame_loading boolean NOT NULL DEFAULT true,
    keep_alive boolean NOT NULL DEFAULT true,
    hidden_tag boolean NOT NULL DEFAULT false,
    fixed_tag boolean NOT NULL DEFAULT false,
    active_path character varying(255) NOT NULL DEFAULT ''::character varying,
    show_parent boolean NOT NULL DEFAULT true,
    extra_icon character varying(64) NOT NULL DEFAULT ''::character varying,
    redirect character varying(255) NOT NULL DEFAULT ''::character varying,
    enter_transition character varying(64) NOT NULL DEFAULT ''::character varying,
    leave_transition character varying(64) NOT NULL DEFAULT ''::character varying,
    create_by character varying(64),
    update_by character varying(64),
    CONSTRAINT sys_menu_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_sys_menu_module ON slim_admin.sys_menu USING btree (module_code, parent_id, sort_no);
CREATE INDEX IF NOT EXISTS idx_sys_menu_parent ON slim_admin.sys_menu USING btree (parent_id, sort_no);

CREATE TABLE IF NOT EXISTS slim_admin.sys_role_menu (
    role_id character varying(32) NOT NULL,
    menu_id character varying(32) NOT NULL,
    CONSTRAINT sys_role_menu_pkey PRIMARY KEY (role_id, menu_id)
);

CREATE TABLE IF NOT EXISTS slim_admin.sys_role_org (
    role_id character varying(32) NOT NULL,
    org_id character varying(32) NOT NULL,
    CONSTRAINT sys_role_org_pkey PRIMARY KEY (role_id, org_id)
);

CREATE TABLE IF NOT EXISTS slim_admin.sys_dict_type (
    id character varying(32) NOT NULL,
    dict_name character varying(128) NOT NULL,
    dict_type character varying(128) NOT NULL,
    disabled boolean NOT NULL DEFAULT false,
    remark text,
    create_by character varying(64),
    update_by character varying(64),
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    source_type character varying(16) NOT NULL DEFAULT 'STATIC'::character varying,
    ds_id character varying(32) NOT NULL DEFAULT 'DEFAULT'::character varying,
    table_name character varying(160) DEFAULT ''::character varying,
    value_col character varying(64) DEFAULT ''::character varying,
    label_col character varying(64) DEFAULT ''::character varying,
    sort_col character varying(64) DEFAULT ''::character varying,
    filter_deleted boolean NOT NULL DEFAULT true,
    is_tree boolean NOT NULL DEFAULT false,
    parent_col character varying(64) DEFAULT ''::character varying,
    CONSTRAINT sys_dict_type_pkey PRIMARY KEY (id)
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_dict_type_code_active ON slim_admin.sys_dict_type USING btree (dict_type) WHERE (deleted = 0);

CREATE TABLE IF NOT EXISTS slim_admin.sys_dict_data (
    id character varying(32) NOT NULL,
    dict_type character varying(128) NOT NULL,
    dict_label character varying(128) NOT NULL,
    dict_value character varying(128) NOT NULL,
    tag_type character varying(32) DEFAULT ''::character varying,
    sort_no integer NOT NULL DEFAULT 0,
    is_default boolean NOT NULL DEFAULT false,
    disabled boolean NOT NULL DEFAULT false,
    remark text,
    create_by character varying(64),
    update_by character varying(64),
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    parent_id character varying(32) NOT NULL DEFAULT '0'::character varying,
    CONSTRAINT sys_dict_data_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_sys_dict_data_parent ON slim_admin.sys_dict_data USING btree (dict_type, parent_id, sort_no);
CREATE INDEX IF NOT EXISTS idx_sys_dict_data_type ON slim_admin.sys_dict_data USING btree (dict_type, sort_no);

CREATE TABLE IF NOT EXISTS slim_admin.sys_config (
    id character varying(32) NOT NULL,
    config_name character varying(128) NOT NULL,
    config_key character varying(128) NOT NULL,
    config_value text NOT NULL DEFAULT ''::text,
    is_builtin boolean NOT NULL DEFAULT false,
    remark text,
    create_by character varying(64),
    update_by character varying(64),
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    CONSTRAINT sys_config_pkey PRIMARY KEY (id)
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_config_key_active ON slim_admin.sys_config USING btree (config_key) WHERE (deleted = 0);

CREATE TABLE IF NOT EXISTS slim_admin.sys_oper_log (
    id character varying(32) NOT NULL,
    module character varying(128) DEFAULT ''::character varying,
    action character varying(128) DEFAULT ''::character varying,
    method character varying(256) DEFAULT ''::character varying,
    http_method character varying(16) DEFAULT ''::character varying,
    request_url character varying(512) DEFAULT ''::character varying,
    oper_user_id character varying(32) DEFAULT ''::character varying,
    oper_username character varying(64) DEFAULT ''::character varying,
    oper_real_name character varying(64) DEFAULT ''::character varying,
    oper_org_name character varying(160) DEFAULT ''::character varying,
    oper_ip character varying(64) DEFAULT ''::character varying,
    request_params text,
    response_summary text,
    status smallint NOT NULL DEFAULT 1,
    error_msg text,
    cost_ms bigint NOT NULL DEFAULT 0,
    oper_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT sys_oper_log_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_sys_oper_log_time ON slim_admin.sys_oper_log USING btree (oper_time DESC);

CREATE TABLE IF NOT EXISTS slim_admin.sys_login_log (
    id character varying(32) NOT NULL,
    username character varying(64) DEFAULT ''::character varying,
    real_name character varying(64) DEFAULT ''::character varying,
    ip_addr character varying(64) DEFAULT ''::character varying,
    user_agent character varying(512) DEFAULT ''::character varying,
    browser character varying(64) DEFAULT ''::character varying,
    os character varying(64) DEFAULT ''::character varying,
    status smallint NOT NULL DEFAULT 1,
    message character varying(256) DEFAULT ''::character varying,
    login_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT sys_login_log_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_sys_login_log_time ON slim_admin.sys_login_log USING btree (login_time DESC);

CREATE TABLE IF NOT EXISTS slim_admin.sys_file (
    id character varying(32) NOT NULL,
    original_name character varying(256) NOT NULL,
    object_key character varying(512) NOT NULL,
    storage_type character varying(16) NOT NULL DEFAULT 'LOCAL'::character varying,
    content_type character varying(128) DEFAULT ''::character varying,
    file_size bigint NOT NULL DEFAULT 0,
    file_url character varying(512) NOT NULL,
    category character varying(64) DEFAULT 'general'::character varying,
    create_by character varying(64),
    update_by character varying(64),
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    CONSTRAINT sys_file_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_sys_file_cat ON slim_admin.sys_file USING btree (category, create_time DESC);
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_file_object_key_active ON slim_admin.sys_file USING btree (object_key) WHERE (deleted = 0);

CREATE TABLE IF NOT EXISTS slim_admin.sys_notice (
    id character varying(32) NOT NULL,
    title character varying(256) NOT NULL,
    notice_type character varying(16) NOT NULL DEFAULT '1'::character varying,
    content text NOT NULL DEFAULT ''::text,
    status character varying(16) NOT NULL DEFAULT 'DRAFT'::character varying,
    target_scope character varying(16) NOT NULL DEFAULT 'ALL'::character varying,
    target_ids text DEFAULT ''::text,
    publish_time timestamp without time zone,
    create_by character varying(64),
    update_by character varying(64),
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    CONSTRAINT sys_notice_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_sys_notice_status ON slim_admin.sys_notice USING btree (status, publish_time DESC);

CREATE TABLE IF NOT EXISTS slim_admin.sys_notice_read (
    notice_id character varying(32) NOT NULL,
    user_id character varying(32) NOT NULL,
    read_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT sys_notice_read_pkey PRIMARY KEY (notice_id, user_id)
);

CREATE TABLE IF NOT EXISTS slim_admin.sys_notify_channel (
    id character varying(32) NOT NULL,
    channel_code character varying(64) NOT NULL,
    channel_name character varying(128) NOT NULL,
    channel_type character varying(32) NOT NULL DEFAULT 'IN_APP'::character varying,
    config_json text DEFAULT '{}'::text,
    enabled boolean NOT NULL DEFAULT true,
    is_default boolean NOT NULL DEFAULT false,
    builtin boolean NOT NULL DEFAULT false,
    remark character varying(500) DEFAULT ''::character varying,
    create_by character varying(64),
    update_by character varying(64),
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    CONSTRAINT sys_notify_channel_pkey PRIMARY KEY (id)
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_sys_notify_channel_code_active ON slim_admin.sys_notify_channel USING btree (channel_code) WHERE (deleted = 0);

CREATE TABLE IF NOT EXISTS slim_admin.sys_user_message (
    id character varying(32) NOT NULL,
    user_id character varying(32) NOT NULL,
    category character varying(32) NOT NULL DEFAULT 'SYSTEM'::character varying,
    level character varying(16) NOT NULL DEFAULT 'INFO'::character varying,
    title character varying(256) NOT NULL,
    content text DEFAULT ''::text,
    biz_type character varying(64) DEFAULT ''::character varying,
    biz_id character varying(64) DEFAULT ''::character varying,
    target_route character varying(255) DEFAULT ''::character varying,
    sender_name character varying(64) DEFAULT '系统消息'::character varying,
    is_read boolean NOT NULL DEFAULT false,
    read_time timestamp without time zone,
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    CONSTRAINT sys_user_message_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_sys_user_message_user_cat ON slim_admin.sys_user_message USING btree (user_id, category, create_time DESC) WHERE (deleted = 0);
CREATE INDEX IF NOT EXISTS idx_sys_user_message_user_read ON slim_admin.sys_user_message USING btree (user_id, is_read, create_time DESC) WHERE (deleted = 0);

CREATE TABLE IF NOT EXISTS slim_admin.sys_notify_log (
    id character varying(32) NOT NULL,
    channel_code character varying(64) NOT NULL,
    channel_name character varying(128) NOT NULL,
    channel_type character varying(32) NOT NULL DEFAULT 'IN_APP'::character varying,
    category character varying(32) NOT NULL DEFAULT 'SYSTEM'::character varying,
    title character varying(256) NOT NULL,
    recipient_count integer NOT NULL DEFAULT 0,
    recipient_summary character varying(500) DEFAULT ''::character varying,
    biz_type character varying(64) DEFAULT ''::character varying,
    biz_id character varying(64) DEFAULT ''::character varying,
    status character varying(16) NOT NULL DEFAULT 'SUCCESS'::character varying,
    error_msg character varying(500) DEFAULT ''::character varying,
    cost_ms bigint NOT NULL DEFAULT 0,
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT sys_notify_log_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_sys_notify_log_channel_status ON slim_admin.sys_notify_log USING btree (channel_code, status, create_time DESC);
CREATE INDEX IF NOT EXISTS idx_sys_notify_log_time ON slim_admin.sys_notify_log USING btree (create_time DESC);

CREATE TABLE IF NOT EXISTS slim_admin.sys_job (
    id character varying(32) NOT NULL,
    job_name character varying(128) NOT NULL,
    job_group character varying(64) NOT NULL DEFAULT 'DEFAULT'::character varying,
    handler_code character varying(128) NOT NULL,
    cron_expression character varying(64) NOT NULL,
    job_param text DEFAULT ''::text,
    concurrent boolean NOT NULL DEFAULT false,
    enabled boolean NOT NULL DEFAULT false,
    last_run_time timestamp without time zone,
    last_run_status smallint,
    remark character varying(500) DEFAULT ''::character varying,
    create_by character varying(64),
    update_by character varying(64),
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    CONSTRAINT sys_job_pkey PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS slim_admin.sys_job_log (
    id character varying(32) NOT NULL,
    job_id character varying(32) NOT NULL,
    job_name character varying(128) NOT NULL,
    handler_code character varying(128) NOT NULL,
    job_param text DEFAULT ''::text,
    trigger_type character varying(16) NOT NULL DEFAULT 'AUTO'::character varying,
    status smallint NOT NULL DEFAULT 1,
    cost_ms bigint NOT NULL DEFAULT 0,
    message character varying(512) DEFAULT ''::character varying,
    error_detail text DEFAULT ''::text,
    start_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    end_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT sys_job_log_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_sys_job_log_job ON slim_admin.sys_job_log USING btree (job_id, start_time DESC);

CREATE TABLE IF NOT EXISTS slim_admin.cmpt_datasource (
    id character varying(32) NOT NULL,
    ds_code character varying(64) NOT NULL,
    ds_name character varying(128) NOT NULL,
    db_type character varying(32) NOT NULL DEFAULT 'POSTGRESQL'::character varying,
    jdbc_url character varying(512) NOT NULL DEFAULT ''::character varying,
    schema_name character varying(128) DEFAULT ''::character varying,
    username character varying(128) DEFAULT ''::character varying,
    password character varying(256) DEFAULT ''::character varying,
    is_default boolean NOT NULL DEFAULT false,
    disabled boolean NOT NULL DEFAULT false,
    remark text,
    create_by character varying(64),
    update_by character varying(64),
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    CONSTRAINT cmpt_datasource_pkey PRIMARY KEY (id)
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_cmpt_datasource_code_active ON slim_admin.cmpt_datasource USING btree (ds_code) WHERE (deleted = 0);

CREATE TABLE IF NOT EXISTS slim_admin.cmpt_resource (
    id character varying(32) NOT NULL,
    res_code character varying(128) NOT NULL,
    res_name character varying(128) NOT NULL,
    res_type character varying(16) NOT NULL DEFAULT 'TABLE'::character varying,
    ds_id character varying(32) NOT NULL DEFAULT 'DEFAULT'::character varying,
    table_name character varying(160) DEFAULT ''::character varying,
    is_view boolean NOT NULL DEFAULT false,
    sql_text text DEFAULT ''::text,
    pk_field character varying(64) DEFAULT 'id'::character varying,
    remark text,
    create_by character varying(64),
    update_by character varying(64),
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    CONSTRAINT cmpt_resource_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_cmpt_res_type ON slim_admin.cmpt_resource USING btree (res_type, ds_id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_cmpt_resource_code_active ON slim_admin.cmpt_resource USING btree (res_code) WHERE (deleted = 0);

CREATE TABLE IF NOT EXISTS slim_admin.cmpt_resource_field (
    id character varying(32) NOT NULL,
    res_id character varying(32) NOT NULL,
    field_name character varying(128) NOT NULL,
    field_label character varying(128) NOT NULL DEFAULT ''::character varying,
    data_type character varying(32) NOT NULL DEFAULT 'STRING'::character varying,
    jdbc_type character varying(64) DEFAULT ''::character varying,
    field_length integer DEFAULT 0,
    is_pk boolean NOT NULL DEFAULT false,
    default_op character varying(32) DEFAULT 'EQ'::character varying,
    sort_no integer NOT NULL DEFAULT 0,
    create_by character varying(64),
    update_by character varying(64),
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    CONSTRAINT cmpt_resource_field_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_cmpt_res_field_res ON slim_admin.cmpt_resource_field USING btree (res_id, sort_no);

CREATE TABLE IF NOT EXISTS slim_admin.cmpt_dialog (
    id character varying(32) NOT NULL,
    dialog_code character varying(128) NOT NULL,
    dialog_name character varying(128) NOT NULL,
    res_id character varying(32) NOT NULL,
    selection_mode character varying(16) NOT NULL DEFAULT 'SINGLE'::character varying,
    value_field character varying(64) NOT NULL DEFAULT 'id'::character varying,
    label_field character varying(64) NOT NULL DEFAULT 'name'::character varying,
    return_fields text DEFAULT '[]'::text,
    display_columns text DEFAULT '[]'::text,
    search_fields text DEFAULT '[]'::text,
    dialog_width character varying(32) NOT NULL DEFAULT '860px'::character varying,
    page_size integer NOT NULL DEFAULT 10,
    disabled boolean NOT NULL DEFAULT false,
    remark text,
    create_by character varying(64),
    update_by character varying(64),
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    CONSTRAINT cmpt_dialog_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_cmpt_dialog_res ON slim_admin.cmpt_dialog USING btree (res_id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_cmpt_dialog_code_active ON slim_admin.cmpt_dialog USING btree (dialog_code) WHERE (deleted = 0);

CREATE TABLE IF NOT EXISTS slim_admin.cmpt_lstab (
    id character varying(32) NOT NULL,
    list_code character varying(128) NOT NULL,
    list_name character varying(128) NOT NULL,
    res_id character varying(32) NOT NULL,
    row_key character varying(64) NOT NULL DEFAULT 'id'::character varying,
    show_search boolean NOT NULL DEFAULT true,
    query_cols integer NOT NULL DEFAULT 4,
    show_index boolean NOT NULL DEFAULT true,
    show_selection boolean NOT NULL DEFAULT false,
    show_pager boolean NOT NULL DEFAULT true,
    page_size integer NOT NULL DEFAULT 20,
    page_sizes character varying(64) NOT NULL DEFAULT '10,20,50,100'::character varying,
    default_sort_field character varying(64) DEFAULT ''::character varying,
    default_sort_order character varying(16) DEFAULT 'DESC'::character varying,
    enable_export boolean NOT NULL DEFAULT true,
    oper_col_width integer NOT NULL DEFAULT 160,
    fixed_oper boolean NOT NULL DEFAULT true,
    disabled boolean NOT NULL DEFAULT false,
    remark text,
    create_by character varying(64),
    update_by character varying(64),
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    allow_write boolean NOT NULL DEFAULT false,
    show_summary boolean NOT NULL DEFAULT false,
    builtin boolean NOT NULL DEFAULT false,
    CONSTRAINT cmpt_lstab_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_cmpt_lstab_res ON slim_admin.cmpt_lstab USING btree (res_id);
CREATE UNIQUE INDEX IF NOT EXISTS uk_cmpt_lstab_code_active ON slim_admin.cmpt_lstab USING btree (list_code) WHERE (deleted = 0);

CREATE TABLE IF NOT EXISTS slim_admin.cmpt_lstab_field (
    id character varying(32) NOT NULL,
    lstab_id character varying(32) NOT NULL,
    field_usage character varying(16) NOT NULL DEFAULT 'COLUMN'::character varying,
    field_name character varying(128) NOT NULL,
    label character varying(128) NOT NULL DEFAULT ''::character varying,
    visible boolean NOT NULL DEFAULT true,
    sort_no integer NOT NULL DEFAULT 0,
    width character varying(32) DEFAULT ''::character varying,
    min_width character varying(32) DEFAULT ''::character varying,
    align character varying(16) DEFAULT 'left'::character varying,
    fixed character varying(16) DEFAULT ''::character varying,
    sortable boolean NOT NULL DEFAULT false,
    exportable boolean NOT NULL DEFAULT true,
    render_type character varying(32) NOT NULL DEFAULT 'TEXT'::character varying,
    dict_type character varying(128) DEFAULT ''::character varying,
    static_options text DEFAULT ''::text,
    format_expr character varying(64) DEFAULT ''::character varying,
    query_op character varying(32) DEFAULT 'LIKE'::character varying,
    control_type character varying(32) DEFAULT 'INPUT'::character varying,
    default_value character varying(128) DEFAULT ''::character varying,
    placeholder character varying(128) DEFAULT ''::character varying,
    extra_props text DEFAULT ''::text,
    create_by character varying(64),
    update_by character varying(64),
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    summary_type character varying(16) NOT NULL DEFAULT ''::character varying,
    detail_visible boolean NOT NULL DEFAULT true,
    form_visible boolean NOT NULL DEFAULT false,
    form_required boolean NOT NULL DEFAULT false,
    form_readonly boolean NOT NULL DEFAULT false,
    form_control_type character varying(32) NOT NULL DEFAULT 'INPUT'::character varying,
    CONSTRAINT cmpt_lstab_field_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_cmpt_lstab_field_tab ON slim_admin.cmpt_lstab_field USING btree (lstab_id, field_usage, sort_no);

CREATE TABLE IF NOT EXISTS slim_admin.cmpt_lstab_filter (
    id character varying(32) NOT NULL,
    lstab_id character varying(32) NOT NULL,
    group_name character varying(64) NOT NULL DEFAULT '状态筛选'::character varying,
    label character varying(64) NOT NULL,
    conditions_json text NOT NULL DEFAULT '[]'::text,
    is_default boolean NOT NULL DEFAULT false,
    sort_no integer NOT NULL DEFAULT 0,
    disabled boolean NOT NULL DEFAULT false,
    create_by character varying(64),
    update_by character varying(64),
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    CONSTRAINT cmpt_lstab_filter_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_cmpt_lstab_filter_tab ON slim_admin.cmpt_lstab_filter USING btree (lstab_id, sort_no);

CREATE TABLE IF NOT EXISTS slim_admin.cmpt_lstab_action (
    id character varying(32) NOT NULL,
    lstab_id character varying(32) NOT NULL,
    action_code character varying(64) NOT NULL,
    action_name character varying(64) NOT NULL,
    position character varying(16) NOT NULL DEFAULT 'TOOLBAR'::character varying,
    btn_type character varying(16) NOT NULL DEFAULT 'primary'::character varying,
    icon character varying(64) DEFAULT ''::character varying,
    action_type character varying(24) NOT NULL DEFAULT 'EMIT'::character varying,
    action_target character varying(512) DEFAULT ''::character varying,
    confirm_text character varying(256) DEFAULT ''::character varying,
    perm_code character varying(128) DEFAULT ''::character varying,
    sort_no integer NOT NULL DEFAULT 0,
    disabled boolean NOT NULL DEFAULT false,
    create_by character varying(64),
    update_by character varying(64),
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    CONSTRAINT cmpt_lstab_action_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_cmpt_lstab_action_tab ON slim_admin.cmpt_lstab_action USING btree (lstab_id, "position", sort_no);

CREATE TABLE IF NOT EXISTS slim_admin.cmpt_lstab_rule (
    id character varying(32) NOT NULL,
    lstab_id character varying(32) NOT NULL,
    rule_name character varying(128) NOT NULL,
    role_id character varying(32) DEFAULT ''::character varying,
    priority integer NOT NULL DEFAULT 10,
    rule_mode character varying(16) NOT NULL DEFAULT 'ORG_SCOPE'::character varying,
    data_scope character varying(8) DEFAULT '3'::character varying,
    org_column character varying(64) DEFAULT 'org_id'::character varying,
    user_column character varying(64) DEFAULT 'id'::character varying,
    custom_org_ids text DEFAULT '[]'::text,
    conditions_json text DEFAULT '[]'::text,
    disabled boolean NOT NULL DEFAULT false,
    create_by character varying(64),
    update_by character varying(64),
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    CONSTRAINT cmpt_lstab_rule_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_cmpt_lstab_rule_tab ON slim_admin.cmpt_lstab_rule USING btree (lstab_id, priority DESC);

CREATE TABLE IF NOT EXISTS slim_admin.flow_definition (
    id bigint NOT NULL,
    flow_code character varying(40) NOT NULL,
    flow_name character varying(100) NOT NULL,
    model_value character varying(40) NOT NULL DEFAULT 'CLASSICS'::character varying,
    category character varying(100),
    version character varying(20) NOT NULL,
    is_publish smallint NOT NULL DEFAULT 0,
    form_custom character(1) DEFAULT 'N'::bpchar,
    form_path character varying(100),
    activity_status smallint NOT NULL DEFAULT 1,
    listener_type character varying(100),
    listener_path character varying(400),
    ext character varying(500),
    create_time timestamp without time zone,
    create_by character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone,
    update_by character varying(64) DEFAULT ''::character varying,
    del_flag character(1) DEFAULT '0'::bpchar,
    tenant_id character varying(40),
    CONSTRAINT flow_definition_pkey PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS slim_admin.flow_node (
    id bigint NOT NULL,
    node_type smallint NOT NULL,
    definition_id bigint NOT NULL,
    node_code character varying(100) NOT NULL,
    node_name character varying(100),
    permission_flag character varying(200),
    node_ratio character varying(200),
    coordinate character varying(100),
    any_node_skip character varying(100),
    listener_type character varying(100),
    listener_path character varying(400),
    form_custom character(1) DEFAULT 'N'::bpchar,
    form_path character varying(100),
    version character varying(20) NOT NULL,
    create_time timestamp without time zone,
    create_by character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone,
    update_by character varying(64) DEFAULT ''::character varying,
    ext text,
    del_flag character(1) DEFAULT '0'::bpchar,
    tenant_id character varying(40),
    CONSTRAINT flow_node_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_wf_node_def ON slim_admin.flow_node USING btree (definition_id);

CREATE TABLE IF NOT EXISTS slim_admin.flow_skip (
    id bigint NOT NULL,
    definition_id bigint NOT NULL,
    now_node_code character varying(100) NOT NULL,
    now_node_type smallint,
    next_node_code character varying(100) NOT NULL,
    next_node_type smallint,
    skip_name character varying(100),
    skip_type character varying(40),
    skip_condition character varying(200),
    coordinate character varying(100),
    create_time timestamp without time zone,
    create_by character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone,
    update_by character varying(64) DEFAULT ''::character varying,
    del_flag character(1) DEFAULT '0'::bpchar,
    tenant_id character varying(40),
    CONSTRAINT flow_skip_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_wf_skip_def ON slim_admin.flow_skip USING btree (definition_id);

CREATE TABLE IF NOT EXISTS slim_admin.flow_form (
    id bigint NOT NULL,
    form_code character varying(40) NOT NULL,
    form_name character varying(100) NOT NULL,
    version character varying(20) NOT NULL,
    is_publish smallint NOT NULL DEFAULT 0,
    form_type smallint DEFAULT 0,
    form_path character varying(100),
    form_content text,
    ext text,
    create_time timestamp without time zone,
    create_by character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone,
    update_by character varying(64) DEFAULT ''::character varying,
    del_flag character(1) DEFAULT '0'::bpchar,
    tenant_id character varying(40),
    CONSTRAINT flow_form_pkey PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS slim_admin.flow_instance (
    id bigint NOT NULL,
    definition_id bigint NOT NULL,
    business_id character varying(64) NOT NULL,
    node_type smallint NOT NULL,
    node_code character varying(100) NOT NULL,
    node_name character varying(100),
    variable text,
    flow_status character varying(20) NOT NULL,
    activity_status smallint NOT NULL DEFAULT 1,
    def_json text,
    create_time timestamp without time zone,
    create_by character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone,
    update_by character varying(64) DEFAULT ''::character varying,
    ext character varying(500),
    del_flag character(1) DEFAULT '0'::bpchar,
    tenant_id character varying(40),
    CONSTRAINT flow_instance_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_wf_ins_biz ON slim_admin.flow_instance USING btree (business_id);
CREATE INDEX IF NOT EXISTS idx_wf_ins_def ON slim_admin.flow_instance USING btree (definition_id);

CREATE TABLE IF NOT EXISTS slim_admin.flow_task (
    id bigint NOT NULL,
    node_code character varying(100) NOT NULL,
    node_name character varying(100),
    node_type smallint NOT NULL,
    definition_id bigint NOT NULL,
    instance_id bigint NOT NULL,
    flow_status character varying(20) NOT NULL,
    form_custom character(1) DEFAULT 'N'::bpchar,
    form_path character varying(100),
    create_time timestamp without time zone,
    create_by character varying(64) DEFAULT ''::character varying,
    update_time timestamp without time zone,
    update_by character varying(64) DEFAULT ''::character varying,
    del_flag character(1) DEFAULT '0'::bpchar,
    tenant_id character varying(40),
    CONSTRAINT flow_task_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_wf_task_ins ON slim_admin.flow_task USING btree (instance_id);

CREATE TABLE IF NOT EXISTS slim_admin.flow_his_task (
    id bigint NOT NULL,
    node_code character varying(100),
    node_name character varying(100),
    node_type smallint,
    target_node_code character varying(200),
    target_node_name character varying(200),
    approver character varying(64),
    cooperate_type smallint NOT NULL DEFAULT 0,
    collaborator character varying(500),
    skip_type character varying(10),
    flow_status character varying(20) NOT NULL,
    form_custom character(1) DEFAULT 'N'::bpchar,
    form_path character varying(100),
    message character varying(500),
    variable text,
    ext text,
    create_time timestamp without time zone,
    update_time timestamp without time zone,
    del_flag character(1) DEFAULT '0'::bpchar,
    tenant_id character varying(40),
    definition_id bigint NOT NULL,
    instance_id bigint NOT NULL,
    task_id bigint NOT NULL,
    CONSTRAINT flow_his_task_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_wf_his_approver ON slim_admin.flow_his_task USING btree (approver);
CREATE INDEX IF NOT EXISTS idx_wf_his_ins ON slim_admin.flow_his_task USING btree (instance_id);

CREATE TABLE IF NOT EXISTS slim_admin.flow_user (
    id bigint NOT NULL,
    type character(1) NOT NULL,
    processed_by character varying(80),
    associated bigint NOT NULL,
    create_time timestamp without time zone,
    create_by character varying(80),
    update_time timestamp without time zone,
    update_by character varying(80),
    del_flag character(1) DEFAULT '0'::bpchar,
    tenant_id character varying(40),
    CONSTRAINT flow_user_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_wf_user_assoc ON slim_admin.flow_user USING btree (associated);
CREATE INDEX IF NOT EXISTS idx_wf_user_proc ON slim_admin.flow_user USING btree (processed_by);

CREATE TABLE IF NOT EXISTS slim_admin.slim_flow_category (
    id character varying(32) NOT NULL,
    cat_code character varying(64) NOT NULL,
    cat_name character varying(64) NOT NULL,
    icon character varying(64) NOT NULL DEFAULT 'Folder'::character varying,
    sort_no integer NOT NULL DEFAULT 10,
    disabled boolean NOT NULL DEFAULT false,
    create_by character varying(64) DEFAULT ''::character varying,
    update_by character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    CONSTRAINT slim_flow_category_pkey PRIMARY KEY (id),
    CONSTRAINT slim_flow_category_cat_code_key UNIQUE (cat_code)
);

CREATE TABLE IF NOT EXISTS slim_admin.slim_flow_def_ext (
    id character varying(32) NOT NULL,
    def_id bigint NOT NULL,
    flow_code character varying(64) NOT NULL,
    flow_name character varying(128) NOT NULL,
    cat_id character varying(32) DEFAULT ''::character varying,
    app_id character varying(32) DEFAULT ''::character varying,
    icon character varying(64) DEFAULT 'Stamp'::character varying,
    theme_color character varying(32) DEFAULT '#165DFF'::character varying,
    title_tmpl character varying(256) DEFAULT '{starterName}发起的{flowName}'::character varying,
    biz_type character varying(32) NOT NULL DEFAULT 'SUMMARY'::character varying,
    biz_ref character varying(256) DEFAULT ''::character varying,
    var_schema_json text DEFAULT '[]'::text,
    ui_json text DEFAULT '{}'::text,
    node_ext_json text DEFAULT '{}'::text,
    edge_cond_json text DEFAULT '{}'::text,
    starter_scope_json text DEFAULT '{"type":"ALL"}'::text,
    remark character varying(500) DEFAULT ''::character varying,
    create_by character varying(64) DEFAULT ''::character varying,
    update_by character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    CONSTRAINT slim_flow_def_ext_pkey PRIMARY KEY (id),
    CONSTRAINT slim_flow_def_ext_def_id_key UNIQUE (def_id)
);
CREATE INDEX IF NOT EXISTS idx_slim_def_ext_code ON slim_admin.slim_flow_def_ext USING btree (flow_code);

CREATE TABLE IF NOT EXISTS slim_admin.slim_flow_instance_ext (
    id character varying(32) NOT NULL,
    instance_id bigint NOT NULL,
    instance_no character varying(64) NOT NULL,
    def_id bigint NOT NULL,
    flow_code character varying(64) NOT NULL,
    flow_name character varying(128) NOT NULL,
    title character varying(256) NOT NULL,
    biz_type character varying(32) NOT NULL DEFAULT 'SUMMARY'::character varying,
    biz_key character varying(64) NOT NULL,
    biz_ref character varying(256) DEFAULT ''::character varying,
    biz_summary text DEFAULT '{}'::text,
    attachments_json text DEFAULT '[]'::text,
    starter_id character varying(32) NOT NULL,
    starter_name character varying(64) DEFAULT ''::character varying,
    starter_org_id character varying(32) DEFAULT ''::character varying,
    starter_org_name character varying(128) DEFAULT ''::character varying,
    biz_status character varying(32) NOT NULL DEFAULT 'RUNNING'::character varying,
    start_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    end_time timestamp without time zone,
    create_by character varying(64) DEFAULT ''::character varying,
    update_by character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    CONSTRAINT slim_flow_instance_ext_pkey PRIMARY KEY (id),
    CONSTRAINT slim_flow_instance_ext_instance_id_key UNIQUE (instance_id)
);
CREATE INDEX IF NOT EXISTS idx_slim_ins_ext_biz ON slim_admin.slim_flow_instance_ext USING btree (biz_type, biz_key);
CREATE INDEX IF NOT EXISTS idx_slim_ins_ext_starter ON slim_admin.slim_flow_instance_ext USING btree (starter_id);

CREATE TABLE IF NOT EXISTS slim_admin.slim_flow_cc (
    id character varying(32) NOT NULL,
    instance_id bigint NOT NULL,
    node_code character varying(64) DEFAULT ''::character varying,
    node_name character varying(128) DEFAULT ''::character varying,
    user_id character varying(32) NOT NULL,
    user_name character varying(64) DEFAULT ''::character varying,
    is_read boolean NOT NULL DEFAULT false,
    read_time timestamp without time zone,
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    CONSTRAINT slim_flow_cc_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_slim_cc_ins ON slim_admin.slim_flow_cc USING btree (instance_id);
CREATE INDEX IF NOT EXISTS idx_slim_cc_user ON slim_admin.slim_flow_cc USING btree (user_id, is_read);

CREATE TABLE IF NOT EXISTS slim_admin.sup_cdc_source (
    id character varying(32) NOT NULL,
    source_code character varying(64) NOT NULL,
    source_name character varying(128) NOT NULL,
    ds_id character varying(64) NOT NULL DEFAULT 'DEFAULT'::character varying,
    db_type character varying(32) NOT NULL DEFAULT 'POSTGRESQL'::character varying,
    schema_name character varying(128) DEFAULT 'slim_admin'::character varying,
    table_name character varying(128) NOT NULL,
    pk_column character varying(64) NOT NULL DEFAULT 'id'::character varying,
    capture_mode character varying(32) NOT NULL DEFAULT 'PG_TRIGGER'::character varying,
    poll_interval_sec integer NOT NULL DEFAULT 5,
    webhook_secret character varying(128) DEFAULT ''::character varying,
    enabled boolean NOT NULL DEFAULT false,
    run_status character varying(32) NOT NULL DEFAULT 'STOPPED'::character varying,
    last_error text DEFAULT ''::text,
    last_event_time timestamp without time zone,
    total_events bigint NOT NULL DEFAULT 0,
    remark character varying(500) DEFAULT ''::character varying,
    create_by character varying(64),
    update_by character varying(64),
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    CONSTRAINT sup_cdc_source_pkey PRIMARY KEY (id)
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_sup_cdc_source_code_active ON slim_admin.sup_cdc_source USING btree (source_code) WHERE (deleted = 0);

CREATE TABLE IF NOT EXISTS slim_admin.sup_cdc_trigger_queue (
    seq_id BIGSERIAL,
    source_id character varying(32) NOT NULL,
    schema_name character varying(128) DEFAULT ''::character varying,
    table_name character varying(128) NOT NULL,
    op_type character varying(16) NOT NULL,
    before_json text,
    after_json text,
    event_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT sup_cdc_trigger_queue_pkey PRIMARY KEY (seq_id)
);

CREATE TABLE IF NOT EXISTS slim_admin.sup_cdc_event (
    id character varying(32) NOT NULL,
    source_id character varying(32) NOT NULL,
    source_code character varying(64) NOT NULL,
    table_name character varying(128) NOT NULL,
    capture_mode character varying(32) NOT NULL,
    op_type character varying(16) NOT NULL,
    pk_value character varying(128) DEFAULT ''::character varying,
    before_json text DEFAULT '{}'::text,
    after_json text DEFAULT '{}'::text,
    changed_fields text DEFAULT '[]'::text,
    diff_json text DEFAULT '[]'::text,
    matched_rule_count integer NOT NULL DEFAULT 0,
    event_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT sup_cdc_event_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_sup_cdc_event_src_time ON slim_admin.sup_cdc_event USING btree (source_id, event_time DESC);
CREATE INDEX IF NOT EXISTS idx_sup_cdc_event_time ON slim_admin.sup_cdc_event USING btree (event_time DESC);

CREATE TABLE IF NOT EXISTS slim_admin.sup_alert_level (
    id character varying(32) NOT NULL,
    level_code character varying(32) NOT NULL,
    level_name character varying(64) NOT NULL,
    color_hex character varying(16) NOT NULL DEFAULT '#2563eb'::character varying,
    tag_type character varying(16) NOT NULL DEFAULT 'primary'::character varying,
    sort_no integer NOT NULL DEFAULT 1,
    default_silence_minutes integer NOT NULL DEFAULT 5,
    sla_minutes integer NOT NULL DEFAULT 240,
    notify_in_app boolean NOT NULL DEFAULT true,
    notify_webhook_url character varying(500) DEFAULT ''::character varying,
    handler_role_ids text DEFAULT '[]'::text,
    handler_user_ids text DEFAULT '[]'::text,
    route_path character varying(128) DEFAULT ''::character varying,
    description character varying(500) DEFAULT ''::character varying,
    builtin boolean NOT NULL DEFAULT false,
    enabled boolean NOT NULL DEFAULT true,
    create_by character varying(64),
    update_by character varying(64),
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    CONSTRAINT sup_alert_level_pkey PRIMARY KEY (id)
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_sup_alert_level_code_active ON slim_admin.sup_alert_level USING btree (level_code) WHERE (deleted = 0);

CREATE TABLE IF NOT EXISTS slim_admin.sup_rule (
    id character varying(32) NOT NULL,
    rule_code character varying(64) NOT NULL,
    rule_name character varying(128) NOT NULL,
    rule_type character varying(32) NOT NULL DEFAULT 'CDC_CONDITION'::character varying,
    source_id character varying(32) DEFAULT ''::character varying,
    ds_id character varying(64) DEFAULT 'DEFAULT'::character varying,
    op_types character varying(64) DEFAULT 'INSERT,UPDATE,DELETE'::character varying,
    config_json text NOT NULL DEFAULT '{}'::text,
    severity character varying(16) NOT NULL DEFAULT 'ORANGE'::character varying,
    silence_minutes integer NOT NULL DEFAULT 5,
    message_template character varying(500) DEFAULT ''::character varying,
    notify_in_app boolean NOT NULL DEFAULT true,
    notify_webhook_url character varying(500) DEFAULT ''::character varying,
    cron_expression character varying(64) DEFAULT ''::character varying,
    auto_resolve boolean NOT NULL DEFAULT false,
    resolve_expr text DEFAULT ''::text,
    enabled boolean NOT NULL DEFAULT true,
    last_trigger_time timestamp without time zone,
    trigger_count bigint NOT NULL DEFAULT 0,
    remark character varying(500) DEFAULT ''::character varying,
    create_by character varying(64),
    update_by character varying(64),
    create_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone DEFAULT CURRENT_TIMESTAMP,
    deleted smallint NOT NULL DEFAULT 0,
    CONSTRAINT sup_rule_pkey PRIMARY KEY (id)
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_sup_rule_code_active ON slim_admin.sup_rule USING btree (rule_code) WHERE (deleted = 0);

CREATE TABLE IF NOT EXISTS slim_admin.sup_alert (
    id character varying(32) NOT NULL,
    rule_id character varying(32) NOT NULL,
    rule_code character varying(64) NOT NULL,
    rule_name character varying(128) NOT NULL,
    source_code character varying(64) DEFAULT ''::character varying,
    table_name character varying(128) DEFAULT ''::character varying,
    event_id character varying(32) DEFAULT ''::character varying,
    op_type character varying(16) DEFAULT ''::character varying,
    pk_value character varying(128) DEFAULT ''::character varying,
    severity character varying(16) NOT NULL DEFAULT 'ORANGE'::character varying,
    title character varying(256) NOT NULL,
    summary character varying(1000) DEFAULT ''::character varying,
    before_json text DEFAULT '{}'::text,
    after_json text DEFAULT '{}'::text,
    diff_json text DEFAULT '[]'::text,
    hit_trace_json text DEFAULT '[]'::text,
    status character varying(16) NOT NULL DEFAULT 'OPEN'::character varying,
    handler_user_id character varying(32) DEFAULT ''::character varying,
    handler_name character varying(64) DEFAULT ''::character varying,
    handle_note character varying(500) DEFAULT ''::character varying,
    handle_time timestamp without time zone,
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT sup_alert_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_sup_alert_rule_time ON slim_admin.sup_alert USING btree (rule_id, create_time DESC);
CREATE INDEX IF NOT EXISTS idx_sup_alert_status_time ON slim_admin.sup_alert USING btree (status, create_time DESC);

CREATE TABLE IF NOT EXISTS slim_admin.sup_whitelist (
    id character varying(32) NOT NULL,
    rule_id character varying(32) NOT NULL,
    pk_value character varying(128) NOT NULL,
    reason character varying(300) DEFAULT ''::character varying,
    expire_time timestamp without time zone,
    create_by character varying(64) DEFAULT ''::character varying,
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT sup_whitelist_pkey PRIMARY KEY (id)
);
CREATE INDEX IF NOT EXISTS idx_sup_whitelist_rule_pk ON slim_admin.sup_whitelist USING btree (rule_id, pk_value);

-- ============================================================================
-- 第二部分：多应用独立 Schema 示例表 (Schema: app_demo)
-- ============================================================================

CREATE SCHEMA IF NOT EXISTS app_demo;

CREATE TABLE IF NOT EXISTS app_demo.demo_notice (
    id character varying(64) NOT NULL,
    title character varying(200) NOT NULL,
    category character varying(64) NOT NULL DEFAULT '企业公告'::character varying,
    content text,
    status character varying(32) NOT NULL DEFAULT 'PUBLISHED'::character varying,
    deleted smallint NOT NULL DEFAULT 0,
    create_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time timestamp without time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT demo_notice_pkey PRIMARY KEY (id)
);

-- ============================================================================
-- 第三部分：系统最小必要基础数据
-- ============================================================================

-- slim_admin.sys_menu_module (1 条)
INSERT INTO slim_admin.sys_menu_module (id, module_code, module_name, sort_no, disabled, remark, create_time, update_time, deleted, create_by, update_by) VALUES
('1', 'admin', '管理后台', 1, FALSE, '默认主后台管理菜单模块', '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, NULL, NULL)
ON CONFLICT DO NOTHING;

-- slim_admin.sys_menu (109 条)
INSERT INTO slim_admin.sys_menu (id, module_code, parent_id, menu_type, menu_name, path, component, icon, open_mode, perm_code, sort_no, visible, disabled, create_time, update_time, deleted, frame_src, frame_loading, keep_alive, hidden_tag, fixed_tag, active_path, show_parent, extra_icon, redirect, enter_transition, leave_transition, create_by, update_by) VALUES
('100', 'admin', '0', 'C', '系统首页', '/home', '', 'Odometer', 'INTERNAL', 'sys:home:view', 1, TRUE, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('1101', 'admin', '1100', 'C', '预警台账', '/sup/center', '', 'Bell', 'INTERNAL', 'sup:alert:list', 1, TRUE, FALSE, '2026-12-16 11:12:42.381985', '2026-12-16 11:12:42.381985', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('11011', 'admin', '1101', 'F', '预警处置', '', '', '', 'INTERNAL', 'sup:alert:handle', 1, TRUE, FALSE, '2026-12-16 11:12:42.381985', '2026-12-16 11:12:42.381985', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('11021', 'admin', '1102', 'F', '规则管理', '', '', '', 'INTERNAL', 'sup:rule:edit', 1, TRUE, FALSE, '2026-12-16 11:12:42.381985', '2026-12-16 11:12:42.381985', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('11031', 'admin', '1103', 'F', '采集源管理', '', '', '', 'INTERNAL', 'sup:cdc:edit', 1, TRUE, FALSE, '2026-12-16 11:12:42.381985', '2026-12-16 11:12:42.381985', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('11081', 'admin', '1108', 'F', '等级管理', '', '', '', 'INTERNAL', 'sup:level:edit', 1, TRUE, FALSE, '2026-12-16 11:12:42.381985', '2026-12-16 11:12:42.381985', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('201', 'admin', '200', 'C', '机构管理', '/perm/org', '', 'OfficeBuilding', 'INTERNAL', 'sys:org:list', 1, TRUE, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2011', 'admin', '201', 'F', '机构新增', '', '', '', 'INTERNAL', 'sys:org:add', 1, TRUE, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2021', 'admin', '202', 'F', '用户新增', '', '', '', 'INTERNAL', 'sys:user:add', 1, TRUE, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2031', 'admin', '203', 'F', '角色新增', '', '', '', 'INTERNAL', 'sys:role:add', 1, TRUE, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2041', 'admin', '204', 'F', '菜单新增', '', '', '', 'INTERNAL', 'sys:menu:add', 1, TRUE, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2051', 'admin', '205', 'F', '岗位新增', '', '', '', 'INTERNAL', 'sys:post:add', 1, TRUE, FALSE, '2026-12-16 11:12:40.027141', '2026-12-16 11:12:40.027141', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('206', 'admin', '600', 'C', '字典管理', '/cmpt/dict', '', 'Collection', 'INTERNAL', 'sys:dict:list', 1, TRUE, FALSE, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2061', 'admin', '206', 'F', '字典新增', '', '', '', 'INTERNAL', 'sys:dict:add', 1, TRUE, FALSE, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('207', 'admin', '500', 'C', '参数配置', '/sys/config', '', 'Operation', 'INTERNAL', 'sys:config:list', 1, TRUE, FALSE, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2071', 'admin', '207', 'F', '参数新增', '', '', '', 'INTERNAL', 'sys:config:add', 1, TRUE, FALSE, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2081', 'admin', '208', 'F', '公告新增', '', '', '', 'INTERNAL', 'sys:notice:add', 1, TRUE, FALSE, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2091', 'admin', '209', 'F', '文件上传', '', '', '', 'INTERNAL', 'sys:file:upload', 1, TRUE, FALSE, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2101', 'admin', '210', 'F', '任务新增', '', '', '', 'INTERNAL', 'sys:job:add', 1, TRUE, FALSE, '2026-12-16 11:12:41.731134', '2026-12-16 11:12:41.731134', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2121', 'admin', '212', 'F', '新增通道', '', '', '', 'INTERNAL', 'sys:notify:channel:add', 1, TRUE, FALSE, '2026-12-16 11:12:41.508463', '2026-12-16 11:12:41.508463', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2131', 'admin', '213', 'F', '删除日志', '', '', '', 'INTERNAL', 'sys:notify:log:delete', 1, TRUE, FALSE, '2026-12-16 11:12:41.508463', '2026-12-16 11:12:41.508463', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('401', 'admin', '400', 'C', '操作日志', '/log/oper', '', 'Document', 'INTERNAL', 'sys:operlog:list', 1, TRUE, FALSE, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('4011', 'admin', '401', 'F', '操作日志删除', '', '', '', 'INTERNAL', 'sys:operlog:delete', 1, TRUE, FALSE, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('4021', 'admin', '402', 'F', '登录日志删除', '', '', '', 'INTERNAL', 'sys:loginlog:delete', 1, TRUE, FALSE, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('4031', 'admin', '403', 'F', '强制下线', '', '', '', 'INTERNAL', 'sys:online:forceLogout', 1, TRUE, FALSE, '2026-12-16 11:12:40.815899', '2026-12-16 11:12:40.815899', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('6011', 'admin', '601', 'F', '列表模型新增', '', '', '', 'INTERNAL', 'cmpt:lstab:add', 1, TRUE, FALSE, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('6021', 'admin', '602', 'F', '选择弹窗新增', '', '', '', 'INTERNAL', 'cmpt:dialog:add', 1, TRUE, FALSE, '2026-12-16 11:12:40.666631', '2026-12-16 11:12:40.666631', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('701', 'admin', '700', 'C', '数据源管理', '/res/datasource', '', 'Connection', 'INTERNAL', 'cmpt:ds:list', 1, TRUE, FALSE, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('7011', 'admin', '701', 'F', '数据源新增', '', '', '', 'INTERNAL', 'cmpt:ds:add', 1, TRUE, FALSE, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('7021', 'admin', '702', 'F', '资源新增', '', '', '', 'INTERNAL', 'cmpt:res:add', 1, TRUE, FALSE, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('801', 'admin', '800', 'C', '字典组件', '/help/dict', '', 'Collection', 'INTERNAL', 'cmpt:help:view', 1, TRUE, FALSE, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('9061', 'admin', '906', 'F', '新增流程', '', '', '', 'INTERNAL', 'flow:def:add', 1, TRUE, FALSE, '2026-12-16 11:12:41.836902', '2026-12-16 11:12:41.836902', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('9071', 'admin', '907', 'F', '运维干预', '', '', '', 'INTERNAL', 'flow:admin:operate', 1, TRUE, FALSE, '2026-12-16 11:12:41.836902', '2026-12-16 11:12:41.836902', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('1108', 'admin', '1100', 'C', '报警等级', '/sup/level', '', 'Flag', 'INTERNAL', 'sup:level:list', 2, TRUE, FALSE, '2026-12-16 11:12:42.381985', '2026-12-16 11:12:42.381985', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('200', 'admin', '0', 'M', '组织权限', '/perm', '', 'Avatar', 'INTERNAL', '', 2, TRUE, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2012', 'admin', '201', 'F', '机构编辑', '', '', '', 'INTERNAL', 'sys:org:edit', 2, TRUE, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('202', 'admin', '200', 'C', '用户管理', '/perm/user', '', 'User', 'INTERNAL', 'sys:user:list', 2, TRUE, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2022', 'admin', '202', 'F', '用户编辑', '', '', '', 'INTERNAL', 'sys:user:edit', 2, TRUE, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2032', 'admin', '203', 'F', '角色编辑', '', '', '', 'INTERNAL', 'sys:role:edit', 2, TRUE, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2042', 'admin', '204', 'F', '菜单编辑', '', '', '', 'INTERNAL', 'sys:menu:edit', 2, TRUE, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2052', 'admin', '205', 'F', '岗位编辑', '', '', '', 'INTERNAL', 'sys:post:edit', 2, TRUE, FALSE, '2026-12-16 11:12:40.027141', '2026-12-16 11:12:40.027141', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2062', 'admin', '206', 'F', '字典编辑', '', '', '', 'INTERNAL', 'sys:dict:edit', 2, TRUE, FALSE, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2072', 'admin', '207', 'F', '参数编辑', '', '', '', 'INTERNAL', 'sys:config:edit', 2, TRUE, FALSE, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('208', 'admin', '500', 'C', '通知公告', '/sys/notice', '', 'Bell', 'INTERNAL', 'sys:notice:list', 2, TRUE, FALSE, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2082', 'admin', '208', 'F', '公告编辑', '', '', '', 'INTERNAL', 'sys:notice:edit', 2, TRUE, FALSE, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2092', 'admin', '209', 'F', '文件删除', '', '', '', 'INTERNAL', 'sys:file:delete', 2, TRUE, FALSE, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2102', 'admin', '210', 'F', '任务编辑', '', '', '', 'INTERNAL', 'sys:job:edit', 2, TRUE, FALSE, '2026-12-16 11:12:41.731134', '2026-12-16 11:12:41.731134', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2122', 'admin', '212', 'F', '编辑通道', '', '', '', 'INTERNAL', 'sys:notify:channel:edit', 2, TRUE, FALSE, '2026-12-16 11:12:41.508463', '2026-12-16 11:12:41.508463', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('402', 'admin', '400', 'C', '登录日志', '/log/login', '', 'Key', 'INTERNAL', 'sys:loginlog:list', 2, TRUE, FALSE, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('601', 'admin', '600', 'C', '列表模型', '/cmpt/lstab', '', 'List', 'INTERNAL', 'cmpt:lstab:list', 2, TRUE, FALSE, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('6012', 'admin', '601', 'F', '列表模型编辑', '', '', '', 'INTERNAL', 'cmpt:lstab:edit', 2, TRUE, FALSE, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('6022', 'admin', '602', 'F', '选择弹窗编辑', '', '', '', 'INTERNAL', 'cmpt:dialog:edit', 2, TRUE, FALSE, '2026-12-16 11:12:40.666631', '2026-12-16 11:12:40.666631', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('7012', 'admin', '701', 'F', '数据源编辑', '', '', '', 'INTERNAL', 'cmpt:ds:edit', 2, TRUE, FALSE, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('702', 'admin', '700', 'C', '数据表管理', '/res/table', '', 'Files', 'INTERNAL', 'cmpt:res:list', 2, TRUE, FALSE, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('7022', 'admin', '702', 'F', '资源编辑', '', '', '', 'INTERNAL', 'cmpt:res:edit', 2, TRUE, FALSE, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('802', 'admin', '800', 'C', '列表组件', '/help/lstab', '', 'List', 'INTERNAL', 'cmpt:help:view', 2, TRUE, FALSE, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('9062', 'admin', '906', 'F', '编辑设计', '', '', '', 'INTERNAL', 'flow:def:edit', 2, TRUE, FALSE, '2026-12-16 11:12:41.836902', '2026-12-16 11:12:41.836902', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('1102', 'admin', '1100', 'C', '监督规则', '/sup/rule', '', 'SetUp', 'INTERNAL', 'sup:rule:list', 3, TRUE, FALSE, '2026-12-16 11:12:42.381985', '2026-12-16 11:12:42.381985', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2013', 'admin', '201', 'F', '机构删除', '', '', '', 'INTERNAL', 'sys:org:delete', 3, TRUE, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2023', 'admin', '202', 'F', '用户删除', '', '', '', 'INTERNAL', 'sys:user:delete', 3, TRUE, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('203', 'admin', '200', 'C', '角色管理', '/perm/role', '', 'UserFilled', 'INTERNAL', 'sys:role:list', 3, TRUE, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2033', 'admin', '203', 'F', '角色删除', '', '', '', 'INTERNAL', 'sys:role:delete', 3, TRUE, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2043', 'admin', '204', 'F', '菜单删除', '', '', '', 'INTERNAL', 'sys:menu:delete', 3, TRUE, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2053', 'admin', '205', 'F', '岗位删除', '', '', '', 'INTERNAL', 'sys:post:delete', 3, TRUE, FALSE, '2026-12-16 11:12:40.027141', '2026-12-16 11:12:40.027141', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2063', 'admin', '206', 'F', '字典删除', '', '', '', 'INTERNAL', 'sys:dict:delete', 3, TRUE, FALSE, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2073', 'admin', '207', 'F', '参数删除', '', '', '', 'INTERNAL', 'sys:config:delete', 3, TRUE, FALSE, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2083', 'admin', '208', 'F', '公告发布', '', '', '', 'INTERNAL', 'sys:notice:publish', 3, TRUE, FALSE, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('209', 'admin', '500', 'C', '文件管理', '/sys/file', '', 'FolderOpened', 'INTERNAL', 'sys:file:list', 3, TRUE, FALSE, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2103', 'admin', '210', 'F', '任务删除', '', '', '', 'INTERNAL', 'sys:job:delete', 3, TRUE, FALSE, '2026-12-16 11:12:41.731134', '2026-12-16 11:12:41.731134', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2123', 'admin', '212', 'F', '删除通道', '', '', '', 'INTERNAL', 'sys:notify:channel:delete', 3, TRUE, FALSE, '2026-12-16 11:12:41.508463', '2026-12-16 11:12:41.508463', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('403', 'admin', '400', 'C', '在线用户', '/log/online', '', 'Monitor', 'INTERNAL', 'sys:online:list', 3, TRUE, FALSE, '2026-12-16 11:12:40.815899', '2026-12-16 11:12:40.815899', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('500', 'admin', '0', 'M', '系统配置', '/sys', '', 'Setting', 'INTERNAL', '', 3, TRUE, FALSE, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('6013', 'admin', '601', 'F', '列表模型删除', '', '', '', 'INTERNAL', 'cmpt:lstab:delete', 3, TRUE, FALSE, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('602', 'admin', '600', 'C', '选择弹窗', '/cmpt/dialog', '', 'Select', 'INTERNAL', 'cmpt:dialog:list', 3, TRUE, FALSE, '2026-12-16 11:12:40.666631', '2026-12-16 11:12:40.666631', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('6023', 'admin', '602', 'F', '选择弹窗删除', '', '', '', 'INTERNAL', 'cmpt:dialog:delete', 3, TRUE, FALSE, '2026-12-16 11:12:40.666631', '2026-12-16 11:12:40.666631', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('7013', 'admin', '701', 'F', '数据源删除', '', '', '', 'INTERNAL', 'cmpt:ds:delete', 3, TRUE, FALSE, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('7023', 'admin', '702', 'F', '资源删除', '', '', '', 'INTERNAL', 'cmpt:res:delete', 3, TRUE, FALSE, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('703', 'admin', '700', 'C', 'SQL脚本管理', '/res/script', '', 'Notebook', 'INTERNAL', 'cmpt:res:list', 3, TRUE, FALSE, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('804', 'admin', '800', 'C', '选择弹窗组件', '/help/dialog', '', 'Select', 'INTERNAL', 'cmpt:help:view', 3, TRUE, FALSE, '2026-12-16 11:12:40.666631', '2026-12-16 11:12:40.666631', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('9063', 'admin', '906', 'F', '发布版本', '', '', '', 'INTERNAL', 'flow:def:publish', 3, TRUE, FALSE, '2026-12-16 11:12:41.836902', '2026-12-16 11:12:41.836902', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('1103', 'admin', '1100', 'C', 'CDC 采集源', '/sup/cdc', '', 'Connection', 'INTERNAL', 'sup:cdc:list', 4, TRUE, FALSE, '2026-12-16 11:12:42.381985', '2026-12-16 11:12:42.381985', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2024', 'admin', '202', 'F', '重置密码', '', '', '', 'INTERNAL', 'sys:user:resetPwd', 4, TRUE, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2034', 'admin', '203', 'F', '菜单授权', '', '', '', 'INTERNAL', 'sys:role:assignMenu', 4, TRUE, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('204', 'admin', '200', 'C', '菜单权限', '/perm/menu', '', 'Menu', 'INTERNAL', 'sys:menu:list', 4, TRUE, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2084', 'admin', '208', 'F', '公告删除', '', '', '', 'INTERNAL', 'sys:notice:delete', 4, TRUE, FALSE, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('210', 'admin', '500', 'C', '定时任务', '/sys/job', '', 'Timer', 'INTERNAL', 'sys:job:list', 4, TRUE, FALSE, '2026-12-16 11:12:41.731134', '2026-12-16 11:12:41.731134', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2104', 'admin', '210', 'F', '立即执行', '', '', '', 'INTERNAL', 'sys:job:run', 4, TRUE, FALSE, '2026-12-16 11:12:41.731134', '2026-12-16 11:12:41.731134', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2124', 'admin', '212', 'F', '通道测试', '', '', '', 'INTERNAL', 'sys:notify:channel:test', 4, TRUE, FALSE, '2026-12-16 11:12:41.508463', '2026-12-16 11:12:41.508463', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('404', 'admin', '400', 'C', '服务监控', '/log/monitor', '', 'Cpu', 'INTERNAL', 'sys:monitor:view', 4, TRUE, FALSE, '2026-12-16 11:12:41.731134', '2026-12-16 11:12:41.731134', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('700', 'admin', '0', 'M', '资源管理', '/res', '', 'Coin', 'INTERNAL', '', 4, TRUE, FALSE, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('805', 'admin', '800', 'C', '上传组件', '/help/upload', '', 'UploadFilled', 'INTERNAL', 'cmpt:help:view', 4, TRUE, FALSE, '2026-12-16 11:12:40.666631', '2026-12-16 11:12:40.666631', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('811', 'admin', '800', 'C', '菜单组件', '/help/menu', '', 'Menu', 'INTERNAL', 'cmpt:help:view', 5, TRUE, FALSE, '2026-12-17 10:42:00.000000', '2026-12-17 10:42:00.000000', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('9064', 'admin', '906', 'F', '删除流程', '', '', '', 'INTERNAL', 'flow:def:delete', 4, TRUE, FALSE, '2026-12-16 11:12:41.836902', '2026-12-16 11:12:41.836902', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('2025', 'admin', '202', 'F', '分配角色', '', '', '', 'INTERNAL', 'sys:user:assignRole', 5, TRUE, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('205', 'admin', '200', 'C', '岗位管理', '/perm/post', '', 'Suitcase', 'INTERNAL', 'sys:post:list', 5, TRUE, FALSE, '2026-12-16 11:12:40.027141', '2026-12-16 11:12:40.027141', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('211', 'admin', '500', 'C', '我的消息', '/sys/message', '', 'Message', 'INTERNAL', 'sys:message:view', 5, TRUE, FALSE, '2026-12-16 11:12:41.508463', '2026-12-16 11:12:41.508463', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('600', 'admin', '0', 'M', '常用组件', '/cmpt', '', 'Box', 'INTERNAL', '', 5, TRUE, FALSE, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('1100', 'admin', '0', 'M', '数据监督', '/sup', '', 'Aim', 'INTERNAL', '', 7, TRUE, FALSE, '2026-12-16 11:12:42.381985', '2026-12-16 11:12:42.381985', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('212', 'admin', '500', 'C', '通知通道', '/sys/notify/channel', '', 'Promotion', 'INTERNAL', 'sys:notify:channel:list', 6, TRUE, FALSE, '2026-12-16 11:12:41.508463', '2026-12-16 11:12:41.508463', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('400', 'admin', '0', 'M', '日志审计', '/log', '', 'Tickets', 'INTERNAL', '', 9, TRUE, FALSE, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('809', 'admin', '800', 'C', '指令帮助', '/help/directive', '', 'MagicStick', 'INTERNAL', 'cmpt:help:view', 6, TRUE, FALSE, '2026-12-16 11:12:41.665832', '2026-12-16 11:12:41.665832', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('906', 'admin', '900', 'C', '流程模型', '/flow/manage/def', '', 'Share', 'INTERNAL', 'flow:def:list', 1, TRUE, FALSE, '2026-12-16 11:12:41.836902', '2026-12-16 11:12:41.836902', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('213', 'admin', '500', 'C', '发送日志', '/sys/notify/log', '', 'Tickets', 'INTERNAL', 'sys:notify:log:list', 7, TRUE, FALSE, '2026-12-16 11:12:41.508463', '2026-12-16 11:12:41.508463', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('808', 'admin', '800', 'C', '审批组件', '/help/flow', '', 'Stamp', 'INTERNAL', 'cmpt:help:view', 7, TRUE, FALSE, '2026-12-16 11:12:41.836902', '2026-12-16 11:12:41.836902', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('810', 'admin', '800', 'C', '工具栏与弹窗', '/help/uikit', '', 'SetUp', 'INTERNAL', 'cmpt:help:view', 8, TRUE, FALSE, '2026-12-16 11:12:42.214986', '2026-12-16 11:12:42.214986', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('907', 'admin', '900', 'C', '流程监控', '/flow/manage/instance', '', 'Odometer', 'INTERNAL', 'flow:admin:list', 2, TRUE, FALSE, '2026-12-16 11:12:41.836902', '2026-12-16 11:12:41.836902', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('800', 'admin', '0', 'M', '组件帮助', '/help', '', 'Reading', 'INTERNAL', '', 8, TRUE, FALSE, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('803', 'admin', '800', 'C', '权限帮助', '/help/perm', '', 'Lock', 'INTERNAL', 'cmpt:help:view', 9, TRUE, FALSE, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL),
('900', 'admin', '0', 'M', '流程管理', '/flow', '', 'Stamp', 'INTERNAL', '', 6, TRUE, FALSE, '2026-12-16 11:12:41.836902', '2026-12-16 11:12:41.836902', 0, '', TRUE, TRUE, FALSE, FALSE, '', TRUE, '', '', '', '', NULL, NULL)
ON CONFLICT DO NOTHING;

-- slim_admin.sys_area (5 条)
INSERT INTO slim_admin.sys_area (id, area_code, area_name, area_type, parent_id, short_name, pinyin, sort_no, disabled, create_time, update_time, deleted, create_by, update_by) VALUES
('440300', '440300', '广东省深圳市', 'CITY', '0', '深圳', NULL, 1, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, NULL, NULL),
('440304', '440304', '福田区', 'DISTRICT', '440300', '福田', NULL, 2, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, NULL, NULL),
('440305', '440305', '南山区', 'DISTRICT', '440300', '南山', NULL, 3, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, NULL, NULL),
('440303', '440303', '罗湖区', 'DISTRICT', '440300', '罗湖', NULL, 4, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, NULL, NULL),
('440306', '440306', '宝安区', 'DISTRICT', '440300', '宝安', NULL, 5, FALSE, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, NULL, NULL)
ON CONFLICT DO NOTHING;

-- slim_admin.sys_org (1 条)
INSERT INTO slim_admin.sys_org (id, org_code, org_name, parent_id, area_code, area_name, org_type, short_name, independent, formal, disabled, sort_no, address, create_time, update_time, deleted, create_by, update_by, ancestors) VALUES
('100001', 'ORG-HQ-001', '集团总部', '0', '440300', '广东省深圳市', '总部', '总部', FALSE, TRUE, FALSE, 1, NULL, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, NULL, NULL, '0')
ON CONFLICT DO NOTHING;

-- slim_admin.sys_post (4 条)
INSERT INTO slim_admin.sys_post (id, post_code, post_name, sort_no, disabled, remark, create_by, update_by, create_time, update_time, deleted) VALUES
('3001', 'CEO', '总经理', 1, FALSE, '公司最高经营管理岗', NULL, NULL, '2026-12-16 11:12:40.027141', '2026-12-16 11:12:40.027141', 0),
('3002', 'DEPT_MGR', '部门经理', 2, FALSE, '部门负责人与业务审批岗', NULL, NULL, '2026-12-16 11:12:40.027141', '2026-12-16 11:12:40.027141', 0),
('3003', 'TECH_LEAD', '技术负责人', 3, FALSE, '技术架构与评审负责岗', NULL, NULL, '2026-12-16 11:12:40.027141', '2026-12-16 11:12:40.027141', 0),
('3004', 'STAFF', '业务专员', 4, FALSE, '标准业务执行岗', NULL, NULL, '2026-12-16 11:12:40.027141', '2026-12-16 11:12:40.027141', 0)
ON CONFLICT DO NOTHING;

-- slim_admin.sys_role (2 条)
INSERT INTO slim_admin.sys_role (id, role_code, role_name, sort_no, disabled, remark, create_time, update_time, deleted, create_by, update_by, data_scope) VALUES
('1', 'ROLE_ADMIN', '超级管理员', 1, FALSE, '拥有主系统全部菜单与按钮权限', '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, NULL, NULL, '1'),
('3', 'ROLE_USER', '普通用户', 3, FALSE, '仅具备系统首页与基础查看权限', '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, NULL, NULL, '5')
ON CONFLICT DO NOTHING;

-- slim_admin.sys_user (1 条)
INSERT INTO slim_admin.sys_user (id, username, real_name, employee_no, id_card, phone, email, password_hash, org_id, org_code, org_name, gender, external, disabled, remark, expire_time, create_time, update_time, deleted, create_by, update_by, avatar) VALUES
('10001', 'admin', '系统管理员', 'E0001', NULL, '13800138000', 'admin@slimadmin.local', '$2a$10$R01N/1eQPWwnutsoy031F.ZvpObCnAuyuAFRpBjXZf4t21il9lkKK', '100001', 'ORG-HQ-001', '集团总部', '1', FALSE, FALSE, '内置超级管理员', NULL, '2026-12-16 11:12:39.377391', '2026-12-16 11:12:39.377391', 0, NULL, NULL, '')
ON CONFLICT DO NOTHING;

-- slim_admin.sys_user_role (1 条)
INSERT INTO slim_admin.sys_user_role (user_id, role_id) VALUES
('10001', '1')
ON CONFLICT DO NOTHING;

-- slim_admin.sys_role_menu (119 条)
INSERT INTO slim_admin.sys_role_menu (role_id, menu_id) VALUES
('1', '100'),
('1', '1100'),
('1', '1101'),
('1', '11011'),
('1', '1102'),
('1', '11021'),
('1', '1103'),
('1', '11031'),
('1', '1108'),
('1', '11081'),
('1', '200'),
('1', '201'),
('1', '2011'),
('1', '2012'),
('1', '2013'),
('1', '202'),
('1', '2021'),
('1', '2022'),
('1', '2023'),
('1', '2024'),
('1', '2025'),
('1', '203'),
('1', '2031'),
('1', '2032'),
('1', '2033'),
('1', '2034'),
('1', '204'),
('1', '2041'),
('1', '2042'),
('1', '2043'),
('1', '205'),
('1', '2051'),
('1', '2052'),
('1', '2053'),
('1', '206'),
('1', '2061'),
('1', '2062'),
('1', '2063'),
('1', '207'),
('1', '2071'),
('1', '2072'),
('1', '2073'),
('1', '208'),
('1', '2081'),
('1', '2082'),
('1', '2083'),
('1', '2084'),
('1', '209'),
('1', '2091'),
('1', '2092'),
('1', '210'),
('1', '2101'),
('1', '2102'),
('1', '2103'),
('1', '2104'),
('1', '211'),
('1', '212'),
('1', '2121'),
('1', '2122'),
('1', '2123'),
('1', '2124'),
('1', '213'),
('1', '2131'),
('1', '400'),
('1', '401'),
('1', '4011'),
('1', '402'),
('1', '4021'),
('1', '403'),
('1', '4031'),
('1', '404'),
('1', '500'),
('1', '600'),
('1', '601'),
('1', '6011'),
('1', '6012'),
('1', '6013'),
('1', '602'),
('1', '6021'),
('1', '6022'),
('1', '6023'),
('1', '700'),
('1', '701'),
('1', '7011'),
('1', '7012'),
('1', '7013'),
('1', '702'),
('1', '7021'),
('1', '7022'),
('1', '7023'),
('1', '703'),
('1', '800'),
('1', '801'),
('1', '802'),
('1', '803'),
('1', '804'),
('1', '805'),
('1', '808'),
('1', '809'),
('1', '810'),
('1', '811'),
('1', '900'),
('1', '906'),
('1', '9061'),
('1', '9062'),
('1', '9063'),
('1', '9064'),
('1', '907'),
('1', '9071'),
('3', '100'),
('3', '800'),
('3', '801'),
('3', '802'),
('3', '803'),
('3', '804'),
('3', '805'),
('3', '809'),
('3', '810'),
('3', '811')
ON CONFLICT DO NOTHING;

-- slim_admin.sys_dict_type (7 条)
INSERT INTO slim_admin.sys_dict_type (id, dict_name, dict_type, disabled, remark, create_by, update_by, create_time, update_time, deleted, source_type, ds_id, table_name, value_col, label_col, sort_col, filter_deleted, is_tree, parent_col) VALUES
('dt1001', '用户性别', 'sys_user_gender', FALSE, '系统用户性别选项', NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, 'STATIC', 'DEFAULT', '', '', '', '', TRUE, FALSE, ''),
('dt1002', '通用状态', 'sys_common_status', FALSE, '启用/停用通用状态', NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, 'STATIC', 'DEFAULT', '', '', '', '', TRUE, FALSE, ''),
('dt1003', '通知类型', 'sys_notice_type', FALSE, '站内通知与公告分类', NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, 'STATIC', 'DEFAULT', '', '', '', '', TRUE, FALSE, ''),
('dt1004', '数据范围', 'sys_data_scope', FALSE, '角色数据权限范围枚举', NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, 'STATIC', 'DEFAULT', '', '', '', '', TRUE, FALSE, ''),
('dt1005', '机构类型', 'sys_org_type', FALSE, '组织机构层级与职能类型', NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, 'STATIC', 'DEFAULT', '', '', '', '', TRUE, FALSE, ''),
('dt2001', '组织机构字典', 'dyn_org_list', FALSE, '动态引用组织机构表生成的下拉字典', NULL, NULL, '2026-12-16 11:12:40.666631', '2026-12-16 11:12:40.666631', 0, 'TABLE', 'DEFAULT', 'sys_org', 'id', 'org_name', 'sort_no', TRUE, TRUE, 'parent_id'),
('dt2002', '系统角色字典', 'dyn_role_list', FALSE, '动态引用系统角色表生成的下拉字典', NULL, NULL, '2026-12-16 11:12:40.666631', '2026-12-16 11:12:40.666631', 0, 'TABLE', 'DEFAULT', 'sys_role', 'id', 'role_name', 'sort_no', TRUE, FALSE, '')
ON CONFLICT DO NOTHING;

-- slim_admin.sys_dict_data (17 条)
INSERT INTO slim_admin.sys_dict_data (id, dict_type, dict_label, dict_value, tag_type, sort_no, is_default, disabled, remark, create_by, update_by, create_time, update_time, deleted, parent_id) VALUES
('dd1003', 'sys_common_status', '正常', '0', 'success', 1, TRUE, FALSE, NULL, NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '0'),
('dd1004', 'sys_common_status', '停用', '1', 'danger', 2, FALSE, FALSE, NULL, NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '0'),
('dd1007', 'sys_data_scope', '全部数据', '1', 'success', 1, TRUE, FALSE, NULL, NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '0'),
('dd1008', 'sys_data_scope', '自定义机构', '2', 'warning', 2, FALSE, FALSE, NULL, NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '0'),
('dd1009', 'sys_data_scope', '本机构数据', '3', 'primary', 3, FALSE, FALSE, NULL, NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '0'),
('dd1010', 'sys_data_scope', '本机构及以下', '4', 'primary', 4, FALSE, FALSE, NULL, NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '0'),
('dd1011', 'sys_data_scope', '仅本人数据', '5', 'info', 5, FALSE, FALSE, NULL, NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '0'),
('dd1005', 'sys_notice_type', '系统通知', '1', 'primary', 1, TRUE, FALSE, NULL, NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '0'),
('dd1006', 'sys_notice_type', '平台公告', '2', 'warning', 2, FALSE, FALSE, NULL, NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '0'),
('dd1012', 'sys_org_type', '总部', '总部', 'primary', 1, FALSE, FALSE, NULL, NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '0'),
('dd1013', 'sys_org_type', '分公司', '分公司', 'success', 2, FALSE, FALSE, NULL, NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '0'),
('dd1014', 'sys_org_type', '研发部门', '研发部门', 'primary', 3, TRUE, FALSE, NULL, NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '0'),
('dd1015', 'sys_org_type', '职能部门', '职能部门', 'info', 4, FALSE, FALSE, NULL, NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '0'),
('dd1016', 'sys_org_type', '业务部门', '业务部门', 'warning', 5, FALSE, FALSE, NULL, NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '0'),
('dd1017', 'sys_org_type', '项目组', '项目组', '', 6, FALSE, FALSE, NULL, NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '0'),
('dd1001', 'sys_user_gender', '男', '1', 'primary', 1, TRUE, FALSE, NULL, NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '0'),
('dd1002', 'sys_user_gender', '女', '2', 'danger', 2, FALSE, FALSE, NULL, NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0, '0')
ON CONFLICT DO NOTHING;

-- slim_admin.sys_config (4 条)
INSERT INTO slim_admin.sys_config (id, config_name, config_key, config_value, is_builtin, remark, create_by, update_by, create_time, update_time, deleted) VALUES
('cfg1001', '平台名称', 'sys.site.name', 'SlimAdmin 通用管理平台', TRUE, '展示在系统标题与欢迎页的平台名称', NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0),
('cfg1002', '新用户默认密码', 'sys.user.initPassword', '1', TRUE, '新增用户未填写密码与重置密码时的默认密码', NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0),
('cfg1003', '单文件大小上限MB', 'sys.file.maxSizeMb', '10', TRUE, '文件上传允许的最大单文件体积（MB）', NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0),
('cfg1004', '启用首页公告栏', 'sys.notice.enabled', 'true', TRUE, '控制首页是否展示最新通知公告模块', NULL, NULL, '2026-12-16 11:12:39.657456', '2026-12-16 11:12:39.657456', 0)
ON CONFLICT DO NOTHING;

-- slim_admin.sys_notify_channel (1 条)
INSERT INTO slim_admin.sys_notify_channel (id, channel_code, channel_name, channel_type, config_json, enabled, is_default, builtin, remark, create_by, update_by, create_time, update_time, deleted) VALUES
('ch_in_app_default', 'in_app_default', '系统站内信', 'IN_APP', '{}', TRUE, TRUE, TRUE, '默认启用的站内消息通道，承接审批待办、预警提醒与系统公告推送', 'admin', NULL, '2026-12-16 11:12:41.508463', '2026-12-16 11:12:41.508463', 0)
ON CONFLICT DO NOTHING;

-- slim_admin.sys_job (3 条)
INSERT INTO slim_admin.sys_job (id, job_name, job_group, handler_code, cron_expression, job_param, concurrent, enabled, last_run_time, last_run_status, remark, create_by, update_by, create_time, update_time, deleted) VALUES
('job1001', '定时清理过期操作日志', 'SYSTEM', 'cleanOperLogJob', '0 0 2 * * ?', '{"retainDays": 90}', FALSE, FALSE, NULL, NULL, '每日凌晨 2 点自动清理 90 天前的操作审计日志', 'admin', NULL, '2026-12-16 11:12:41.731134', '2026-12-16 11:12:41.731134', 0),
('job1002', '定时清理过期登录日志', 'SYSTEM', 'cleanLoginLogJob', '0 15 2 * * ?', '{"retainDays": 90}', FALSE, FALSE, NULL, NULL, '每日凌晨 2:15 自动清理 90 天前的登录审计日志', 'admin', NULL, '2026-12-16 11:12:41.731134', '2026-12-16 11:12:41.731134', 0),
('job1003', '定时清理过期临时文件', 'SYSTEM', 'cleanOrphanFileJob', '0 30 3 * * ?', '{"category": "temp", "retainDays": 7}', FALSE, FALSE, NULL, NULL, '每日凌晨 3:30 清理 temp 分类下超过 7 天的临时附件', 'admin', NULL, '2026-12-16 11:12:41.731134', '2026-12-16 11:12:41.731134', 0)
ON CONFLICT DO NOTHING;

-- slim_admin.sup_alert_level (4 条)
INSERT INTO slim_admin.sup_alert_level (id, level_code, level_name, color_hex, tag_type, sort_no, default_silence_minutes, sla_minutes, notify_in_app, notify_webhook_url, handler_role_ids, handler_user_ids, route_path, description, builtin, enabled, create_by, update_by, create_time, update_time, deleted) VALUES
('sup_lvl_red', 'RED', '红色预警', '#dc2626', 'danger', 1, 3, 60, TRUE, '', '[]', '[]', '/sup/alerts/RED', '特大/严重风险，需最高优先级紧急响应与闭环处置', TRUE, TRUE, 'admin', NULL, '2026-12-16 11:12:42.381985', '2026-12-16 11:12:42.381985', 0),
('sup_lvl_orange', 'ORANGE', '橙色预警', '#ea580c', 'warning', 2, 5, 240, TRUE, '', '[]', '[]', '/sup/alerts/ORANGE', '高风险异常变动，需当日快速核查并反馈整改结果', TRUE, TRUE, 'admin', NULL, '2026-12-16 11:12:42.381985', '2026-12-16 11:12:42.381985', 0),
('sup_lvl_yellow', 'YELLOW', '黄色预警', '#ca8a04', 'warning', 3, 15, 1440, TRUE, '', '[]', '[]', '/sup/alerts/YELLOW', '中风险常规预警，需在 24 小时内完成核验与处置', TRUE, TRUE, 'admin', NULL, '2026-12-16 11:12:42.381985', '2026-12-16 11:12:42.381985', 0),
('sup_lvl_blue', 'BLUE', '蓝色预警', '#2563eb', 'primary', 4, 30, 4320, FALSE, '', '[]', '[]', '/sup/alerts/BLUE', '低风险提示关注，可按周期批量复核归档', TRUE, TRUE, 'admin', NULL, '2026-12-16 11:12:42.381985', '2026-12-16 11:12:42.381985', 0)
ON CONFLICT DO NOTHING;

-- slim_admin.slim_flow_category (3 条)
INSERT INTO slim_admin.slim_flow_category (id, cat_code, cat_name, icon, sort_no, disabled, create_by, update_by, create_time, update_time, deleted) VALUES
('fc_hr', 'hr', '人事行政', 'User', 10, FALSE, '', '', '2026-12-16 11:12:41.836902', '2026-12-16 11:12:41.836902', 0),
('fc_finance', 'finance', '财务审批', 'Wallet', 20, FALSE, '', '', '2026-12-16 11:12:41.836902', '2026-12-16 11:12:41.836902', 0),
('fc_ops', 'ops', '运营协作', 'Document', 30, FALSE, '', '', '2026-12-16 11:12:41.836902', '2026-12-16 11:12:41.836902', 0)
ON CONFLICT DO NOTHING;

-- slim_admin.cmpt_datasource (1 条)
INSERT INTO slim_admin.cmpt_datasource (id, ds_code, ds_name, db_type, jdbc_url, schema_name, username, password, is_default, disabled, remark, create_by, update_by, create_time, update_time, deleted) VALUES
('DEFAULT', 'default', '主系统数据源（内置）', 'POSTGRESQL', 'builtin://primary', 'slim_admin', '', '', TRUE, FALSE, '复用当前平台默认主数据库连接，不可删除', NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0)
ON CONFLICT DO NOTHING;

-- slim_admin.cmpt_resource (5 条)
INSERT INTO slim_admin.cmpt_resource (id, res_code, res_name, res_type, ds_id, table_name, is_view, sql_text, pk_field, remark, create_by, update_by, create_time, update_time, deleted) VALUES
('res_demo_user', 'table:sys_user', '系统用户表（示例）', 'TABLE', 'DEFAULT', 'sys_user', FALSE, '', 'id', '引用物理表 sys_user 的低代码列表资源示例', NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('res_tbl_org', 'table:sys_org', '组织机构表', 'TABLE', 'DEFAULT', 'sys_org', FALSE, '', 'id', '企业多级组织机构树与祖级路径主表', NULL, NULL, '2026-12-15 13:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('res_tbl_login_log', 'table:sys_login_log', '系统登录日志表', 'TABLE', 'DEFAULT', 'sys_login_log', FALSE, '', 'id', '用户登录登出地址、浏览器与终端审计表', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_oper_log', 'table:sys_oper_log', '系统操作日志表', 'TABLE', 'DEFAULT', 'sys_oper_log', FALSE, '', 'id', '后台接口请求参数、耗时与执行状态审计表', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_notify_log', 'table:sys_notify_log', '消息发送日志表', 'TABLE', 'DEFAULT', 'sys_notify_log', FALSE, '', 'id', '站内信与回调通道消息投递审计表', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0)
ON CONFLICT DO NOTHING;

-- slim_admin.cmpt_resource_field (69 条)
INSERT INTO slim_admin.cmpt_resource_field (id, res_id, field_name, field_label, data_type, jdbc_type, field_length, is_pk, default_op, sort_no, create_by, update_by, create_time, update_time, deleted) VALUES
('rf_u1', 'res_demo_user', 'id', '主键ID', 'STRING', 'VARCHAR', 32, TRUE, 'EQ', 1, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('rf_u2', 'res_demo_user', 'username', '登录账号', 'STRING', 'VARCHAR', 64, FALSE, 'LIKE', 2, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('rf_u3', 'res_demo_user', 'real_name', '用户姓名', 'STRING', 'VARCHAR', 64, FALSE, 'LIKE', 3, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('rf_u4', 'res_demo_user', 'employee_no', '工号', 'STRING', 'VARCHAR', 32, FALSE, 'LIKE', 4, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('rf_u5', 'res_demo_user', 'org_name', '所属机构', 'STRING', 'VARCHAR', 160, FALSE, 'LIKE', 5, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('rf_u6', 'res_demo_user', 'phone', '手机号', 'STRING', 'VARCHAR', 32, FALSE, 'LIKE', 6, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('rf_u7', 'res_demo_user', 'gender', '性别', 'STRING', 'VARCHAR', 8, FALSE, 'EQ', 7, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('rf_u8', 'res_demo_user', 'disabled', '账号状态', 'BOOLEAN', 'BOOL', 1, FALSE, 'EQ', 8, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('rf_u9', 'res_demo_user', 'create_time', '创建时间', 'DATETIME', 'TIMESTAMP', 0, FALSE, 'BETWEEN', 9, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('res_tbl_org_1', 'res_tbl_org', 'id', '主键ID', 'STRING', 'VARCHAR', 32, TRUE, 'LIKE', 1, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('res_tbl_org_2', 'res_tbl_org', 'org_code', '机构编码', 'STRING', 'VARCHAR', 32, FALSE, 'LIKE', 2, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('res_tbl_org_3', 'res_tbl_org', 'org_name', '机构名称', 'STRING', 'VARCHAR', 160, FALSE, 'LIKE', 3, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('res_tbl_org_4', 'res_tbl_org', 'parent_id', '上级ID', 'STRING', 'VARCHAR', 32, FALSE, 'LIKE', 4, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('res_tbl_org_5', 'res_tbl_org', 'area_code', '区域编码', 'STRING', 'VARCHAR', 32, FALSE, 'LIKE', 5, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('res_tbl_org_6', 'res_tbl_org', 'area_name', '区域名称', 'STRING', 'VARCHAR', 128, FALSE, 'LIKE', 6, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('res_tbl_org_7', 'res_tbl_org', 'org_type', '机构类型', 'STRING', 'VARCHAR', 64, FALSE, 'LIKE', 7, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('res_tbl_org_8', 'res_tbl_org', 'short_name', '简称', 'STRING', 'VARCHAR', 64, FALSE, 'LIKE', 8, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('res_tbl_org_9', 'res_tbl_org', 'independent', 'independent', 'BOOLEAN', 'BOOL', 0, FALSE, 'EQ', 9, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('res_tbl_org_10', 'res_tbl_org', 'formal', 'formal', 'BOOLEAN', 'BOOL', 0, FALSE, 'EQ', 10, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('res_tbl_org_11', 'res_tbl_org', 'disabled', '是否停用', 'BOOLEAN', 'BOOL', 0, FALSE, 'EQ', 11, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('res_tbl_org_12', 'res_tbl_org', 'sort_no', '排序号', 'NUMBER', 'INT4', 0, FALSE, 'EQ', 12, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('res_tbl_org_13', 'res_tbl_org', 'address', 'address', 'STRING', 'VARCHAR', 255, FALSE, 'LIKE', 13, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('res_tbl_org_14', 'res_tbl_org', 'create_time', '创建时间', 'DATETIME', 'TIMESTAMP', 0, FALSE, 'BETWEEN', 14, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('res_tbl_org_15', 'res_tbl_org', 'update_time', '更新时间', 'DATETIME', 'TIMESTAMP', 0, FALSE, 'BETWEEN', 15, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('res_tbl_org_16', 'res_tbl_org', 'deleted', '删除标记', 'NUMBER', 'INT2', 0, FALSE, 'EQ', 16, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('res_tbl_org_17', 'res_tbl_org', 'create_by', '创建人', 'STRING', 'VARCHAR', 64, FALSE, 'LIKE', 17, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('res_tbl_org_18', 'res_tbl_org', 'update_by', '更新人', 'STRING', 'VARCHAR', 64, FALSE, 'LIKE', 18, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('res_tbl_org_19', 'res_tbl_org', 'ancestors', '祖级路径', 'STRING', 'VARCHAR', 512, FALSE, 'LIKE', 19, NULL, NULL, '2026-12-16 11:12:40.207017', '2026-12-16 11:12:40.207017', 0),
('res_tbl_login_log_1', 'res_tbl_login_log', 'id', '主键ID', 'STRING', 'VARCHAR', 32, TRUE, 'EQ', 1, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_login_log_2', 'res_tbl_login_log', 'username', '登录账号', 'STRING', 'VARCHAR', 64, FALSE, 'LIKE', 2, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_login_log_3', 'res_tbl_login_log', 'real_name', '姓名', 'STRING', 'VARCHAR', 64, FALSE, 'LIKE', 3, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_login_log_4', 'res_tbl_login_log', 'ip_addr', '登录地址', 'STRING', 'VARCHAR', 64, FALSE, 'LIKE', 4, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_login_log_5', 'res_tbl_login_log', 'user_agent', '浏览器标识', 'STRING', 'VARCHAR', 512, FALSE, 'LIKE', 5, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_login_log_6', 'res_tbl_login_log', 'browser', '浏览器', 'STRING', 'VARCHAR', 64, FALSE, 'LIKE', 6, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_login_log_7', 'res_tbl_login_log', 'os', '操作系统', 'STRING', 'VARCHAR', 64, FALSE, 'LIKE', 7, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_login_log_8', 'res_tbl_login_log', 'status', '结果', 'NUMBER', 'INT2', 0, FALSE, 'EQ', 8, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_login_log_9', 'res_tbl_login_log', 'message', '提示信息', 'STRING', 'VARCHAR', 256, FALSE, 'LIKE', 9, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_login_log_10', 'res_tbl_login_log', 'login_time', '登录时间', 'DATETIME', 'TIMESTAMP', 0, FALSE, 'BETWEEN', 10, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_oper_log_1', 'res_tbl_oper_log', 'id', '主键ID', 'STRING', 'VARCHAR', 32, TRUE, 'EQ', 1, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_oper_log_2', 'res_tbl_oper_log', 'module', '业务模块', 'STRING', 'VARCHAR', 128, FALSE, 'LIKE', 2, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_oper_log_3', 'res_tbl_oper_log', 'action', '操作动作', 'STRING', 'VARCHAR', 128, FALSE, 'LIKE', 3, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_oper_log_4', 'res_tbl_oper_log', 'method', '处理方法', 'STRING', 'VARCHAR', 256, FALSE, 'LIKE', 4, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_oper_log_5', 'res_tbl_oper_log', 'http_method', '请求方式', 'STRING', 'VARCHAR', 16, FALSE, 'EQ', 5, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_oper_log_6', 'res_tbl_oper_log', 'request_url', '请求地址', 'STRING', 'VARCHAR', 512, FALSE, 'LIKE', 6, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_oper_log_7', 'res_tbl_oper_log', 'oper_user_id', '操作人ID', 'STRING', 'VARCHAR', 32, FALSE, 'EQ', 7, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_oper_log_8', 'res_tbl_oper_log', 'oper_username', '操作账号', 'STRING', 'VARCHAR', 64, FALSE, 'LIKE', 8, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_oper_log_9', 'res_tbl_oper_log', 'oper_real_name', '操作人', 'STRING', 'VARCHAR', 64, FALSE, 'LIKE', 9, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_oper_log_10', 'res_tbl_oper_log', 'oper_org_name', '所属机构', 'STRING', 'VARCHAR', 160, FALSE, 'LIKE', 10, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_oper_log_11', 'res_tbl_oper_log', 'oper_ip', '客户端地址', 'STRING', 'VARCHAR', 64, FALSE, 'LIKE', 11, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_oper_log_12', 'res_tbl_oper_log', 'request_params', '请求参数', 'STRING', 'TEXT', 0, FALSE, 'LIKE', 12, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_oper_log_13', 'res_tbl_oper_log', 'response_summary', '响应摘要', 'STRING', 'TEXT', 0, FALSE, 'LIKE', 13, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_oper_log_14', 'res_tbl_oper_log', 'status', '状态', 'NUMBER', 'INT2', 0, FALSE, 'EQ', 14, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_oper_log_15', 'res_tbl_oper_log', 'error_msg', '异常信息', 'STRING', 'TEXT', 0, FALSE, 'LIKE', 15, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_oper_log_16', 'res_tbl_oper_log', 'cost_ms', '耗时(ms)', 'NUMBER', 'INT8', 0, FALSE, 'EQ', 16, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_oper_log_17', 'res_tbl_oper_log', 'oper_time', '操作时间', 'DATETIME', 'TIMESTAMP', 0, FALSE, 'BETWEEN', 17, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_notify_log_1', 'res_tbl_notify_log', 'id', '主键ID', 'STRING', 'VARCHAR', 32, TRUE, 'EQ', 1, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_notify_log_2', 'res_tbl_notify_log', 'channel_code', '通道编码', 'STRING', 'VARCHAR', 64, FALSE, 'EQ', 2, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_notify_log_3', 'res_tbl_notify_log', 'channel_name', '通知通道', 'STRING', 'VARCHAR', 128, FALSE, 'LIKE', 3, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_notify_log_4', 'res_tbl_notify_log', 'channel_type', '通道类型', 'STRING', 'VARCHAR', 32, FALSE, 'EQ', 4, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_notify_log_5', 'res_tbl_notify_log', 'category', '业务分类', 'STRING', 'VARCHAR', 32, FALSE, 'EQ', 5, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_notify_log_6', 'res_tbl_notify_log', 'title', '消息标题', 'STRING', 'VARCHAR', 256, FALSE, 'LIKE', 6, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_notify_log_7', 'res_tbl_notify_log', 'recipient_count', '接收人数', 'NUMBER', 'INT4', 0, FALSE, 'EQ', 7, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_notify_log_8', 'res_tbl_notify_log', 'recipient_summary', '接收人', 'STRING', 'VARCHAR', 500, FALSE, 'LIKE', 8, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_notify_log_9', 'res_tbl_notify_log', 'biz_type', '业务类型', 'STRING', 'VARCHAR', 64, FALSE, 'EQ', 9, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_notify_log_10', 'res_tbl_notify_log', 'biz_id', '业务主键', 'STRING', 'VARCHAR', 64, FALSE, 'EQ', 10, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_notify_log_11', 'res_tbl_notify_log', 'status', '发送结果', 'STRING', 'VARCHAR', 16, FALSE, 'EQ', 11, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_notify_log_12', 'res_tbl_notify_log', 'error_msg', '失败原因', 'STRING', 'VARCHAR', 500, FALSE, 'LIKE', 12, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_notify_log_13', 'res_tbl_notify_log', 'cost_ms', '耗时(ms)', 'NUMBER', 'INT8', 0, FALSE, 'EQ', 13, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('res_tbl_notify_log_14', 'res_tbl_notify_log', 'create_time', '发送时间', 'DATETIME', 'TIMESTAMP', 0, FALSE, 'BETWEEN', 14, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0)
ON CONFLICT DO NOTHING;

-- slim_admin.cmpt_dialog (3 条)
INSERT INTO slim_admin.cmpt_dialog (id, dialog_code, dialog_name, res_id, selection_mode, value_field, label_field, return_fields, display_columns, search_fields, dialog_width, page_size, disabled, remark, create_by, update_by, create_time, update_time, deleted) VALUES
('dlg_org_single', 'picker:org', '组织机构选择器', 'res_tbl_org', 'SINGLE', 'id', 'org_name', '["id","org_code","org_name","org_type","area_name"]', '[{"fieldName":"org_code","label":"机构编码","width":"145"},{"fieldName":"org_name","label":"机构名称","minWidth":"180"},{"fieldName":"org_type","label":"机构类型","width":"115","dictType":"sys_org_type"},{"fieldName":"area_name","label":"所属区域","width":"130"}]', '[{"fieldName":"org_name","label":"机构名称","queryOp":"LIKE","controlType":"INPUT","placeholder":"请输入机构名称"},{"fieldName":"org_type","label":"机构类型","queryOp":"EQ","controlType":"DICT_SELECT","dictType":"sys_org_type","placeholder":"全部类型"}]', '820px', 10, FALSE, '通用组织机构选择弹窗，支持按机构名称与机构类型筛选', NULL, NULL, '2026-12-16 11:12:40.666631', '2026-12-16 11:12:40.666631', 0),
('dlg_user_multi', 'picker:user-multi', '人员选择器（多选）', 'res_demo_user', 'MULTIPLE', 'id', 'real_name', '["id","username","real_name","org_name","phone"]', '[{"fieldName":"username","label":"登录账号","width":"130"},{"fieldName":"real_name","label":"姓名","width":"110"},{"fieldName":"org_name","label":"所属机构","minWidth":"160"},{"fieldName":"phone","label":"手机号","width":"130"}]', '[{"fieldName":"real_name","label":"姓名","queryOp":"LIKE","controlType":"INPUT","placeholder":"请输入姓名"},{"fieldName":"org_name","label":"所属机构","queryOp":"LIKE","controlType":"INPUT","placeholder":"请输入机构"}]', '860px', 10, FALSE, '通用多选人员弹窗，适用于项目成员、审批人、抄送人批量选择', NULL, NULL, '2026-12-16 11:12:40.666631', '2026-12-16 11:12:40.666631', 0),
('dlg_user_single', 'picker:user', '人员选择器（单选）', 'res_demo_user', 'SINGLE', 'id', 'real_name', '["id","username","real_name","employee_no","org_name","phone"]', '[{"fieldName":"username","label":"登录账号","width":"130"},{"fieldName":"real_name","label":"姓名","width":"110"},{"fieldName":"employee_no","label":"工号","width":"100"},{"fieldName":"org_name","label":"所属机构","minWidth":"160"},{"fieldName":"phone","label":"手机号","width":"130"},{"fieldName":"gender","label":"性别","width":"80","dictType":"sys_user_gender"}]', '[{"fieldName":"username","label":"登录账号","queryOp":"LIKE","controlType":"INPUT","placeholder":"请输入账号"},{"fieldName":"real_name","label":"姓名","queryOp":"LIKE","controlType":"INPUT","placeholder":"请输入姓名"},{"fieldName":"org_name","label":"所属机构","queryOp":"LIKE","controlType":"INPUT","placeholder":"请输入机构"}]', '860px', 10, FALSE, '通用单选人员弹窗，返回用户主键、账号、姓名、所属机构与手机号', NULL, NULL, '2026-12-16 11:12:40.666631', '2026-12-16 11:12:40.666631', 0)
ON CONFLICT DO NOTHING;

-- slim_admin.cmpt_lstab (3 条)
INSERT INTO slim_admin.cmpt_lstab (id, list_code, list_name, res_id, row_key, show_search, query_cols, show_index, show_selection, show_pager, page_size, page_sizes, default_sort_field, default_sort_order, enable_export, oper_col_width, fixed_oper, disabled, remark, create_by, update_by, create_time, update_time, deleted, allow_write, show_summary, builtin) VALUES
('lt_sys_login_log', 'sys:login-log', '登录日志', 'res_tbl_login_log', 'id', TRUE, 4, FALSE, FALSE, TRUE, 20, '10,20,50,100', 'login_time', 'DESC', TRUE, 90, TRUE, FALSE, '系统内置登录审计日志列表模型', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, FALSE, FALSE, TRUE),
('lt_sys_oper_log', 'sys:oper-log', '操作日志', 'res_tbl_oper_log', 'id', TRUE, 4, FALSE, FALSE, TRUE, 20, '10,20,50,100', 'oper_time', 'DESC', TRUE, 130, TRUE, FALSE, '系统内置操作审计日志列表模型', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, FALSE, FALSE, TRUE),
('lt_sys_notify_log', 'sys:notify-log', '发送日志', 'res_tbl_notify_log', 'id', TRUE, 4, FALSE, FALSE, TRUE, 20, '10,20,50,100', 'create_time', 'DESC', TRUE, 130, TRUE, FALSE, '系统内置消息发送日志列表模型', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, FALSE, FALSE, TRUE)
ON CONFLICT DO NOTHING;

-- slim_admin.cmpt_lstab_field (45 条)
INSERT INTO slim_admin.cmpt_lstab_field (id, lstab_id, field_usage, field_name, label, visible, sort_no, width, min_width, align, fixed, sortable, exportable, render_type, dict_type, static_options, format_expr, query_op, control_type, default_value, placeholder, extra_props, create_by, update_by, create_time, update_time, deleted, summary_type, detail_visible, form_visible, form_required, form_readonly, form_control_type) VALUES
('lf_ll_c1', 'lt_sys_login_log', 'COLUMN', 'username', '登录账号', TRUE, 1, '140', '', 'left', '', TRUE, TRUE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ll_c2', 'lt_sys_login_log', 'COLUMN', 'real_name', '姓名', TRUE, 2, '120', '', 'left', '', FALSE, TRUE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ll_c3', 'lt_sys_login_log', 'COLUMN', 'ip_addr', '登录地址', TRUE, 3, '145', '', 'left', '', FALSE, TRUE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ll_c4', 'lt_sys_login_log', 'COLUMN', 'browser', '浏览器', TRUE, 4, '115', '', 'left', '', FALSE, TRUE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ll_c5', 'lt_sys_login_log', 'COLUMN', 'os', '操作系统', TRUE, 5, '115', '', 'left', '', FALSE, TRUE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ll_c6', 'lt_sys_login_log', 'COLUMN', 'status', '结果', TRUE, 6, '95', '', 'center', '', FALSE, TRUE, 'TAG', '', '[{"label":"成功","value":"1","tagType":"success"},{"label":"失败","value":"0","tagType":"danger"}]', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ll_c7', 'lt_sys_login_log', 'COLUMN', 'message', '提示信息', TRUE, 7, '', '200', 'left', '', FALSE, TRUE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ll_c8', 'lt_sys_login_log', 'COLUMN', 'login_time', '登录时间', TRUE, 8, '175', '', 'left', '', TRUE, TRUE, 'DATETIME', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ll_q1', 'lt_sys_login_log', 'QUERY', 'username', '登录账号', TRUE, 1, '', '', 'left', '', FALSE, TRUE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '登录账号...', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ll_q2', 'lt_sys_login_log', 'QUERY', 'status', '登录结果', TRUE, 2, '', '', 'left', '', FALSE, TRUE, 'TEXT', '', '[{"label":"成功","value":"1","tagType":"success"},{"label":"失败","value":"0","tagType":"danger"}]', '', 'EQ', 'SELECT', '', '全部结果', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ll_q3', 'lt_sys_login_log', 'QUERY', 'login_time', '登录时间', TRUE, 3, '', '', 'left', '', FALSE, TRUE, 'TEXT', '', '', '', 'BETWEEN', 'DATE_RANGE', '', '选择日期范围', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ol_c1', 'lt_sys_oper_log', 'COLUMN', 'module', '业务模块', TRUE, 1, '120', '', 'left', '', FALSE, TRUE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ol_c2', 'lt_sys_oper_log', 'COLUMN', 'action', '操作动作', TRUE, 2, '130', '', 'left', '', FALSE, TRUE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ol_c3', 'lt_sys_oper_log', 'COLUMN', 'request_url', '请求地址', TRUE, 3, '', '220', 'left', '', FALSE, TRUE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ol_c4', 'lt_sys_oper_log', 'COLUMN', 'oper_real_name', '操作人', TRUE, 4, '130', '', 'left', '', FALSE, TRUE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ol_c5', 'lt_sys_oper_log', 'COLUMN', 'oper_ip', '客户端地址', TRUE, 5, '135', '', 'left', '', FALSE, TRUE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ol_c6', 'lt_sys_oper_log', 'COLUMN', 'status', '状态', TRUE, 6, '90', '', 'center', '', FALSE, TRUE, 'TAG', '', '[{"label":"成功","value":"1","tagType":"success"},{"label":"失败","value":"0","tagType":"danger"}]', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ol_c7', 'lt_sys_oper_log', 'COLUMN', 'cost_ms', '耗时', TRUE, 7, '100', '', 'right', '', TRUE, TRUE, 'NUMBER', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ol_c8', 'lt_sys_oper_log', 'COLUMN', 'oper_time', '操作时间', TRUE, 8, '175', '', 'left', '', TRUE, TRUE, 'DATETIME', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ol_c9', 'lt_sys_oper_log', 'COLUMN', 'http_method', '请求方式', FALSE, 9, '95', '', 'left', '', FALSE, TRUE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ol_c10', 'lt_sys_oper_log', 'COLUMN', 'method', '处理方法', FALSE, 10, '', '', 'left', '', FALSE, FALSE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ol_c11', 'lt_sys_oper_log', 'COLUMN', 'oper_username', '操作账号', FALSE, 11, '120', '', 'left', '', FALSE, TRUE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ol_c12', 'lt_sys_oper_log', 'COLUMN', 'oper_org_name', '所属机构', FALSE, 12, '150', '', 'left', '', FALSE, TRUE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ol_c13', 'lt_sys_oper_log', 'COLUMN', 'request_params', '请求参数', FALSE, 13, '', '', 'left', '', FALSE, FALSE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ol_c14', 'lt_sys_oper_log', 'COLUMN', 'response_summary', '响应摘要', FALSE, 14, '', '', 'left', '', FALSE, FALSE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ol_c15', 'lt_sys_oper_log', 'COLUMN', 'error_msg', '异常信息', FALSE, 15, '', '', 'left', '', FALSE, FALSE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ol_q1', 'lt_sys_oper_log', 'QUERY', 'module', '业务模块', TRUE, 1, '', '', 'left', '', FALSE, TRUE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '业务模块...', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ol_q2', 'lt_sys_oper_log', 'QUERY', 'oper_username', '操作账号', TRUE, 2, '', '', 'left', '', FALSE, TRUE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '操作账号...', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ol_q3', 'lt_sys_oper_log', 'QUERY', 'status', '执行状态', TRUE, 3, '', '', 'left', '', FALSE, TRUE, 'TEXT', '', '[{"label":"成功","value":"1","tagType":"success"},{"label":"失败","value":"0","tagType":"danger"}]', '', 'EQ', 'SELECT', '', '全部状态', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_ol_q4', 'lt_sys_oper_log', 'QUERY', 'oper_time', '操作时间', TRUE, 4, '', '', 'left', '', FALSE, TRUE, 'TEXT', '', '', '', 'BETWEEN', 'DATE_RANGE', '', '选择日期范围', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_nl_c1', 'lt_sys_notify_log', 'COLUMN', 'title', '消息标题', TRUE, 1, '', '230', 'left', '', FALSE, TRUE, 'LINK', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_nl_c2', 'lt_sys_notify_log', 'COLUMN', 'channel_name', '通知通道', TRUE, 2, '155', '', 'left', '', FALSE, TRUE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_nl_c3', 'lt_sys_notify_log', 'COLUMN', 'category', '业务分类', TRUE, 3, '115', '', 'center', '', FALSE, TRUE, 'TAG', '', '[{"label":"审批待办","value":"FLOW","tagType":"primary"},{"label":"数据预警","value":"SUPERVISE","tagType":"warning"},{"label":"通知公告","value":"NOTICE","tagType":"success"},{"label":"系统消息","value":"SYSTEM","tagType":"info"}]', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_nl_c4', 'lt_sys_notify_log', 'COLUMN', 'recipient_summary', '接收人', TRUE, 4, '', '170', 'left', '', FALSE, TRUE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_nl_c5', 'lt_sys_notify_log', 'COLUMN', 'status', '发送结果', TRUE, 5, '100', '', 'center', '', FALSE, TRUE, 'TAG', '', '[{"label":"成功","value":"SUCCESS","tagType":"success"},{"label":"失败","value":"FAILED","tagType":"danger"}]', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_nl_c6', 'lt_sys_notify_log', 'COLUMN', 'cost_ms', '耗时', TRUE, 6, '95', '', 'right', '', TRUE, TRUE, 'NUMBER', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_nl_c7', 'lt_sys_notify_log', 'COLUMN', 'create_time', '发送时间', TRUE, 7, '175', '', 'left', '', TRUE, TRUE, 'DATETIME', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_nl_c8', 'lt_sys_notify_log', 'COLUMN', 'channel_code', '通道编码', FALSE, 8, '130', '', 'left', '', FALSE, TRUE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_nl_c9', 'lt_sys_notify_log', 'COLUMN', 'channel_type', '通道类型', FALSE, 9, '110', '', 'left', '', FALSE, TRUE, 'TAG', '', '[{"label":"站内信","value":"IN_APP","tagType":"info"},{"label":"通用回调","value":"WEBHOOK","tagType":"primary"}]', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_nl_c10', 'lt_sys_notify_log', 'COLUMN', 'recipient_count', '接收人数', FALSE, 10, '95', '', 'left', '', FALSE, TRUE, 'NUMBER', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_nl_c11', 'lt_sys_notify_log', 'COLUMN', 'error_msg', '失败原因', FALSE, 11, '', '', 'left', '', FALSE, FALSE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_nl_q1', 'lt_sys_notify_log', 'QUERY', 'title', '消息标题', TRUE, 1, '', '', 'left', '', FALSE, TRUE, 'TEXT', '', '', '', 'LIKE', 'INPUT', '', '消息标题...', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_nl_q2', 'lt_sys_notify_log', 'QUERY', 'category', '业务分类', TRUE, 2, '', '', 'left', '', FALSE, TRUE, 'TEXT', '', '[{"label":"审批待办","value":"FLOW","tagType":"primary"},{"label":"数据预警","value":"SUPERVISE","tagType":"warning"},{"label":"通知公告","value":"NOTICE","tagType":"success"},{"label":"系统消息","value":"SYSTEM","tagType":"info"}]', '', 'EQ', 'SELECT', '', '全部分类', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_nl_q3', 'lt_sys_notify_log', 'QUERY', 'status', '发送结果', TRUE, 3, '', '', 'left', '', FALSE, TRUE, 'TEXT', '', '[{"label":"成功","value":"SUCCESS","tagType":"success"},{"label":"失败","value":"FAILED","tagType":"danger"}]', '', 'EQ', 'SELECT', '', '全部结果', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT'),
('lf_nl_q4', 'lt_sys_notify_log', 'QUERY', 'create_time', '发送时间', TRUE, 4, '', '', 'left', '', FALSE, TRUE, 'TEXT', '', '', '', 'BETWEEN', 'DATE_RANGE', '', '选择日期范围', '', NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0, '', TRUE, FALSE, FALSE, FALSE, 'INPUT')
ON CONFLICT DO NOTHING;

-- slim_admin.cmpt_lstab_filter (9 条)
INSERT INTO slim_admin.cmpt_lstab_filter (id, lstab_id, group_name, label, conditions_json, is_default, sort_no, disabled, create_by, update_by, create_time, update_time, deleted) VALUES
('flt_ll_1', 'lt_sys_login_log', '登录结果', '全部', '[]', TRUE, 1, FALSE, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('flt_ll_2', 'lt_sys_login_log', '登录结果', '成功', '[{"field":"status","op":"EQ","value":1}]', FALSE, 2, FALSE, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('flt_ll_3', 'lt_sys_login_log', '登录结果', '失败', '[{"field":"status","op":"EQ","value":0}]', FALSE, 3, FALSE, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('flt_ol_1', 'lt_sys_oper_log', '执行状态', '全部', '[]', TRUE, 1, FALSE, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('flt_ol_2', 'lt_sys_oper_log', '执行状态', '成功', '[{"field":"status","op":"EQ","value":1}]', FALSE, 2, FALSE, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('flt_ol_3', 'lt_sys_oper_log', '执行状态', '失败', '[{"field":"status","op":"EQ","value":0}]', FALSE, 3, FALSE, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('flt_nl_1', 'lt_sys_notify_log', '发送结果', '全部', '[]', TRUE, 1, FALSE, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('flt_nl_2', 'lt_sys_notify_log', '发送结果', '成功', '[{"field":"status","op":"EQ","value":"SUCCESS"}]', FALSE, 2, FALSE, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('flt_nl_3', 'lt_sys_notify_log', '发送结果', '失败', '[{"field":"status","op":"EQ","value":"FAILED"}]', FALSE, 3, FALSE, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0)
ON CONFLICT DO NOTHING;

-- slim_admin.cmpt_lstab_action (5 条)
INSERT INTO slim_admin.cmpt_lstab_action (id, lstab_id, action_code, action_name, position, btn_type, icon, action_type, action_target, confirm_text, perm_code, sort_no, disabled, create_by, update_by, create_time, update_time, deleted) VALUES
('act_ll_del', 'lt_sys_login_log', 'delete', '删除', 'ROW', 'danger', '', 'EMIT', '', '', 'sys:loginlog:delete', 1, FALSE, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('act_ol_view', 'lt_sys_oper_log', 'view', '详情', 'ROW', 'primary', '', 'EMIT', '', '', '', 1, FALSE, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('act_ol_del', 'lt_sys_oper_log', 'delete', '删除', 'ROW', 'danger', '', 'EMIT', '', '', 'sys:operlog:delete', 2, FALSE, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('act_nl_view', 'lt_sys_notify_log', 'view', '详情', 'ROW', 'primary', '', 'EMIT', '', '', '', 1, FALSE, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0),
('act_nl_del', 'lt_sys_notify_log', 'delete', '删除', 'ROW', 'danger', '', 'EMIT', '', '', 'sys:notify:log:delete', 2, FALSE, NULL, NULL, '2026-12-17 11:20:00', '2026-12-17 11:20:00', 0)
ON CONFLICT DO NOTHING;
