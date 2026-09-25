-- ============================================================================
-- SlimAdmin 图表引擎（FaChart）与看板/数据大屏（FaDashboard）升级脚本（幂等，PG 16+）
-- 包含：
--   1. cmpt_chart（图表模型表，支持关联物理表聚合 & SQL 脚本查询）
--   2. cmpt_dashboard（管理看板 / 独立全屏数据大屏编排表）
--   3. 通用企业运营演示表（biz_ops_daily / biz_ops_event）与饱满种子数据
--   4. 登记资源元数据 + 11 个预置图表 + 2 套开箱即用大屏/看板 + 菜单权限
-- ============================================================================

SET search_path TO slim_admin;

-- 1. 图表模型表
CREATE TABLE IF NOT EXISTS slim_admin.cmpt_chart (
    id                 VARCHAR(32)  PRIMARY KEY,
    chart_code         VARCHAR(128) NOT NULL,
    chart_name         VARCHAR(128) NOT NULL,
    res_id             VARCHAR(32)  NOT NULL,
    chart_type         VARCHAR(32)  NOT NULL DEFAULT 'BAR',
    mapping_json       TEXT         DEFAULT '{}',
    params_json        TEXT         DEFAULT '[]',
    option_patch_json  TEXT         DEFAULT '{}',
    perm_code          VARCHAR(128) DEFAULT '',
    max_rows           INT          NOT NULL DEFAULT 200,
    cache_ttl_sec      INT          NOT NULL DEFAULT 30,
    disabled           BOOLEAN      NOT NULL DEFAULT FALSE,
    remark             TEXT,
    create_by          VARCHAR(64),
    update_by          VARCHAR(64),
    create_time        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted            SMALLINT     NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_cmpt_chart_code_active ON slim_admin.cmpt_chart (chart_code) WHERE deleted = 0;
CREATE INDEX IF NOT EXISTS idx_cmpt_chart_res ON slim_admin.cmpt_chart (res_id);

-- 2. 看板与数据大屏编排表
CREATE TABLE IF NOT EXISTS slim_admin.cmpt_dashboard (
    id                   VARCHAR(32)  PRIMARY KEY,
    dashboard_code       VARCHAR(128) NOT NULL,
    dashboard_name       VARCHAR(128) NOT NULL,
    subtitle             VARCHAR(255) DEFAULT '',
    display_mode         VARCHAR(16)  NOT NULL DEFAULT 'DASHBOARD',
    screen_theme         VARCHAR(32)  NOT NULL DEFAULT 'cyber-blue',
    refresh_interval_sec INT          NOT NULL DEFAULT 0,
    filters_json         TEXT         DEFAULT '[]',
    layout_json          TEXT         DEFAULT '[]',
    perm_code            VARCHAR(128) DEFAULT '',
    disabled             BOOLEAN      NOT NULL DEFAULT FALSE,
    remark               TEXT,
    create_by            VARCHAR(64),
    update_by            VARCHAR(64),
    create_time          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted              SMALLINT     NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_cmpt_dashboard_code_active ON slim_admin.cmpt_dashboard (dashboard_code) WHERE deleted = 0;

-- ============================================================================
-- 3. 通用企业运营大屏演示业务表（用于图表物理表聚合 & SQL 趋势分析）
-- ============================================================================

CREATE TABLE IF NOT EXISTS slim_admin.biz_ops_daily (
    id            VARCHAR(32)    PRIMARY KEY,
    stat_date     DATE           NOT NULL,
    region_name   VARCHAR(64)    NOT NULL,
    biz_line      VARCHAR(64)    NOT NULL,
    revenue       NUMERIC(12, 2) NOT NULL DEFAULT 0,
    order_count   INT            NOT NULL DEFAULT 0,
    active_users  INT            NOT NULL DEFAULT 0,
    sla_rate      NUMERIC(5, 2)  NOT NULL DEFAULT 99.00,
    csat_score    NUMERIC(4, 2)  NOT NULL DEFAULT 4.80,
    deleted       SMALLINT       NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_biz_ops_daily_date ON slim_admin.biz_ops_daily (stat_date);
CREATE INDEX IF NOT EXISTS idx_biz_ops_daily_region ON slim_admin.biz_ops_daily (region_name, biz_line);

CREATE TABLE IF NOT EXISTS slim_admin.biz_ops_event (
    id            VARCHAR(32)    PRIMARY KEY,
    event_no      VARCHAR(32)    NOT NULL,
    biz_line      VARCHAR(64)    NOT NULL,
    org_name      VARCHAR(128)   NOT NULL,
    title         VARCHAR(200)   NOT NULL,
    status_label  VARCHAR(32)    NOT NULL,
    amount        NUMERIC(10, 2) NOT NULL DEFAULT 0,
    event_time    TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted       SMALLINT       NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_biz_ops_event_time ON slim_admin.biz_ops_event (event_time DESC);

-- 种子数据：近 14 天企业每日多区域、多业务线经营数据（70 条）
INSERT INTO slim_admin.biz_ops_daily (id, stat_date, region_name, biz_line, revenue, order_count, active_users, sla_rate, csat_score)
SELECT
    'ops_' || to_char(d.dt, 'YYYYMMDD') || '_' || r.idx,
    d.dt,
    r.region_name,
    r.biz_line,
    ROUND((r.base_rev * (0.86 + ((EXTRACT(DAY FROM d.dt)::int * 7 + r.idx * 13) % 35) / 100.0) + (14 - d.offset_day) * 1.45)::numeric, 2),
    r.base_orders + ((EXTRACT(DAY FROM d.dt)::int * 5 + r.idx * 11) % 28) + (14 - d.offset_day) * 2,
    r.base_users + ((EXTRACT(DAY FROM d.dt)::int * 9 + r.idx * 17) % 45) + (14 - d.offset_day) * 3,
    ROUND((96.8 + ((EXTRACT(DAY FROM d.dt)::int + r.idx * 3) % 30) / 10.0)::numeric, 2),
    ROUND((4.55 + ((EXTRACT(DAY FROM d.dt)::int + r.idx) % 40) / 100.0)::numeric, 2)
FROM (
    SELECT (CURRENT_DATE - offs)::date AS dt, offs AS offset_day
    FROM generate_series(0, 13) AS offs
) d
CROSS JOIN (
    VALUES
        (1, '华南大区', '云平台服务',   186.50, 92,  420),
        (2, '华东大区', '企业协同套件', 214.80, 118, 510),
        (3, '华北大区', '数据智能分析', 162.30, 76,  345),
        (4, '西南大区', '行业解决方案', 128.40, 64,  280),
        (5, '华中大区', '云平台服务',   109.60, 58,  235)
) AS r(idx, region_name, biz_line, base_rev, base_orders, base_users)
ON CONFLICT (id) DO NOTHING;

-- 种子数据：16 条企业实时运营与交付动态（供大屏轮播榜单展示）
INSERT INTO slim_admin.biz_ops_event (id, event_no, biz_line, org_name, title, status_label, amount, event_time) VALUES
('ev_001', 'OP-2026-0101', '云平台服务',   '华南研发中心', '核心数据中台年度续约完成',       '已完成', 48.60, CURRENT_TIMESTAMP - INTERVAL '12 minutes'),
('ev_002', 'OP-2026-0102', '企业协同套件', '产品与设计部', '集团移动审批二期上线交付',       '已上线', 32.40, CURRENT_TIMESTAMP - INTERVAL '26 minutes'),
('ev_003', 'OP-2026-0103', '数据智能分析', '运营服务中心', '华东区域经营大屏指标核验通过',   '已完成', 19.80, CURRENT_TIMESTAMP - INTERVAL '41 minutes'),
('ev_004', 'OP-2026-0104', '行业解决方案', '集团总部',     '供应链协同项目阶段里程碑验收',   '进行中', 64.00, CURRENT_TIMESTAMP - INTERVAL '1 hour'),
('ev_005', 'OP-2026-0105', '云平台服务',   '华南研发中心', '多区域对象存储冷备集群扩容',     '已完成', 27.50, CURRENT_TIMESTAMP - INTERVAL '2 hours'),
('ev_006', 'OP-2026-0106', '企业协同套件', '运营服务中心', '华北客户统一认证中心单点对接',   '已上线', 22.00, CURRENT_TIMESTAMP - INTERVAL '3 hours'),
('ev_007', 'OP-2026-0107', '数据智能分析', '产品与设计部', '季度营收预测模型自动调度运行',   '已完成', 15.20, CURRENT_TIMESTAMP - INTERVAL '4 hours'),
('ev_008', 'OP-2026-0108', '行业解决方案', '创新业务试点组','智能客服工单分派引擎灰度发布',  '进行中', 38.90, CURRENT_TIMESTAMP - INTERVAL '5 hours'),
('ev_009', 'OP-2026-0109', '云平台服务',   '集团总部',     '西南大区私有化底座集群巡检正常', '已完成', 41.20, CURRENT_TIMESTAMP - INTERVAL '6 hours'),
('ev_010', 'OP-2026-0110', '企业协同套件', '华南研发中心', '电子签章与合同归档流程联调通过', '已上线', 29.80, CURRENT_TIMESTAMP - INTERVAL '7 hours'),
('ev_011', 'OP-2026-0111', '数据智能分析', '运营服务中心', '华中客户经营指标月报自动推送',   '已完成', 18.40, CURRENT_TIMESTAMP - INTERVAL '8 hours'),
('ev_012', 'OP-2026-0112', '行业解决方案', '集团总部',     '企业资产台账数字化升级签约',     '已完成', 76.50, CURRENT_TIMESTAMP - INTERVAL '9 hours'),
('ev_013', 'OP-2026-0113', '云平台服务',   '产品与设计部', '高并发接口限流与监控面板生效',   '已上线', 14.60, CURRENT_TIMESTAMP - INTERVAL '10 hours'),
('ev_014', 'OP-2026-0114', '企业协同套件', '运营服务中心', '华南区域 300+ 成员权限批量同步', '已完成', 21.30, CURRENT_TIMESTAMP - INTERVAL '12 hours'),
('ev_015', 'OP-2026-0115', '数据智能分析', '华南研发中心', '跨库多数据源 SQL 加速缓存上线',  '已上线', 35.00, CURRENT_TIMESTAMP - INTERVAL '14 hours'),
('ev_016', 'OP-2026-0116', '行业解决方案', '创新业务试点组','大客户年度服务质量满意度回访',  '进行中', 52.80, CURRENT_TIMESTAMP - INTERVAL '16 hours')
ON CONFLICT (id) DO NOTHING;

-- ============================================================================
-- 4. 登记物理表资源与大屏统计 SQL 资源
-- ============================================================================

INSERT INTO slim_admin.cmpt_resource (id, res_code, res_name, res_type, ds_id, table_name, is_view, sql_text, pk_field, remark) VALUES
('res_tbl_biz_ops',   'table:biz_ops_daily', '每日经营指标表', 'TABLE', 'DEFAULT', 'biz_ops_daily', FALSE, '', 'id', '企业近 14 日多区域、多业务线营收/订单/活跃度/SLA 物理表'),
('res_tbl_biz_event', 'table:biz_ops_event', '实时业务动态表', 'TABLE', 'DEFAULT', 'biz_ops_event', FALSE, '', 'id', '实时企业协作、交付里程碑与服务动态流水表'),
('res_sql_kpi_ops',   'sql:ops_kpi_summary', '经营核心指标汇总SQL', 'SQL', 'DEFAULT', '', FALSE,
 'SELECT ROUND(SUM(revenue), 1) AS total_revenue, SUM(order_count) AS total_orders, SUM(active_users) AS total_active, ROUND(AVG(sla_rate), 2) AS avg_sla, ''+14.8%'' AS rev_growth, ''+11.2%'' AS order_growth, ''+8.6%'' AS active_growth, ''+0.4%'' AS sla_growth FROM slim_admin.biz_ops_daily WHERE deleted = 0 AND (COALESCE(#{params.regionName}, '''') = '''' OR region_name = #{params.regionName}) AND (COALESCE(#{params.bizLine}, '''') = '''' OR biz_line = #{params.bizLine})',
 'total_revenue', '供大屏与看板 KPI 卡片读取的核心汇总指标'),
('res_sql_daily_trend', 'sql:ops_daily_trend', '近14日经营趋势SQL', 'SQL', 'DEFAULT', '', FALSE,
 'SELECT to_char(stat_date, ''MM-DD'') AS stat_day, ROUND(SUM(revenue), 1) AS day_revenue, SUM(order_count) AS day_orders, SUM(active_users) AS day_active FROM slim_admin.biz_ops_daily WHERE deleted = 0 AND (COALESCE(#{params.regionName}, '''') = '''' OR region_name = #{params.regionName}) AND (COALESCE(#{params.bizLine}, '''') = '''' OR biz_line = #{params.bizLine}) GROUP BY stat_date ORDER BY stat_date ASC',
 'stat_day', '按日期聚合营收、订单量与活跃用户的趋势查询'),
('res_sql_funnel', 'sql:ops_delivery_funnel', '业务交付转化漏斗SQL', 'SQL', 'DEFAULT', '', FALSE,
 'SELECT stage_name, stage_val FROM (VALUES (1, ''线索触达'', 1280), (2, ''需求确认'', 940), (3, ''方案评审'', 685), (4, ''商务签约'', 462), (5, ''上线验收'', 398)) AS t(seq, stage_name, stage_val) ORDER BY seq ASC',
 'stage_name', '企业项目从线索触达到上线验收的漏斗转化数据'),
('res_sql_gauge', 'sql:ops_target_gauge', '季度目标达成率SQL', 'SQL', 'DEFAULT', '', FALSE,
 'SELECT ''季度营收达成率'' AS target_name, LEAST(100, ROUND(SUM(revenue) / 13500.0 * 100, 1)) AS achieve_rate FROM slim_admin.biz_ops_daily WHERE deleted = 0 AND (COALESCE(#{params.regionName}, '''') = '''' OR region_name = #{params.regionName})',
 'target_name', '基于实际累计营收与季度目标核算的实时达成率')
ON CONFLICT (id) DO NOTHING;

-- 资源字段元数据（便于设计器下拉选择维度与指标字段）
INSERT INTO slim_admin.cmpt_resource_field (id, res_id, field_name, field_label, data_type, jdbc_type, field_length, is_pk, default_op, sort_no) VALUES
('rf_ops_1', 'res_tbl_biz_ops', 'id',           '主键',       'STRING',  'varchar', 32, TRUE,  'EQ',      1),
('rf_ops_2', 'res_tbl_biz_ops', 'stat_date',    '统计日期',   'DATE',    'date',    0,  FALSE, 'BETWEEN', 2),
('rf_ops_3', 'res_tbl_biz_ops', 'region_name',  '所属区域',   'STRING',  'varchar', 64, FALSE, 'EQ',      3),
('rf_ops_4', 'res_tbl_biz_ops', 'biz_line',     '业务线',     'STRING',  'varchar', 64, FALSE, 'EQ',      4),
('rf_ops_5', 'res_tbl_biz_ops', 'revenue',      '营收(万元)', 'NUMBER',  'numeric', 12, FALSE, 'EQ',      5),
('rf_ops_6', 'res_tbl_biz_ops', 'order_count',  '订单量',     'NUMBER',  'int4',    10, FALSE, 'EQ',      6),
('rf_ops_7', 'res_tbl_biz_ops', 'active_users', '活跃人数',   'NUMBER',  'int4',    10, FALSE, 'EQ',      7),
('rf_ops_8', 'res_tbl_biz_ops', 'sla_rate',     'SLA达成率',  'NUMBER',  'numeric', 5,  FALSE, 'EQ',      8),
('rf_ops_9', 'res_tbl_biz_ops', 'csat_score',   '满意度评分', 'NUMBER',  'numeric', 4,  FALSE, 'EQ',      9),

('rf_ev_1', 'res_tbl_biz_event', 'event_no',     '事件编号', 'STRING',   'varchar',   32,  FALSE, 'LIKE', 1),
('rf_ev_2', 'res_tbl_biz_event', 'biz_line',     '业务线',   'STRING',   'varchar',   64,  FALSE, 'EQ',   2),
('rf_ev_3', 'res_tbl_biz_event', 'org_name',     '责任机构', 'STRING',   'varchar',   128, FALSE, 'LIKE', 3),
('rf_ev_4', 'res_tbl_biz_event', 'title',        '动态标题', 'STRING',   'varchar',   200, FALSE, 'LIKE', 4),
('rf_ev_5', 'res_tbl_biz_event', 'status_label', '当前状态', 'STRING',   'varchar',   32,  FALSE, 'EQ',   5),
('rf_ev_6', 'res_tbl_biz_event', 'amount',       '金额(万)', 'NUMBER',   'numeric',   10,  FALSE, 'EQ',   6),
('rf_ev_7', 'res_tbl_biz_event', 'event_time',   '发生时间', 'DATETIME', 'timestamp', 0,   FALSE, 'EQ',   7),

('rf_kpi_1', 'res_sql_kpi_ops', 'total_revenue', '累计营收',   'NUMBER', 'numeric', 12, FALSE, 'EQ', 1),
('rf_kpi_2', 'res_sql_kpi_ops', 'total_orders',  '订单总量',   'NUMBER', 'int8',    10, FALSE, 'EQ', 2),
('rf_kpi_3', 'res_sql_kpi_ops', 'total_active',  '活跃成员',   'NUMBER', 'int8',    10, FALSE, 'EQ', 3),
('rf_kpi_4', 'res_sql_kpi_ops', 'avg_sla',       'SLA达成率',  'NUMBER', 'numeric', 5,  FALSE, 'EQ', 4),
('rf_kpi_5', 'res_sql_kpi_ops', 'rev_growth',    '营收同比',   'STRING', 'varchar', 16, FALSE, 'EQ', 5),
('rf_kpi_6', 'res_sql_kpi_ops', 'order_growth',  '订单同比',   'STRING', 'varchar', 16, FALSE, 'EQ', 6),
('rf_kpi_7', 'res_sql_kpi_ops', 'active_growth', '活跃同比',   'STRING', 'varchar', 16, FALSE, 'EQ', 7),
('rf_kpi_8', 'res_sql_kpi_ops', 'sla_growth',    'SLA变化',    'STRING', 'varchar', 16, FALSE, 'EQ', 8),

('rf_tr_1', 'res_sql_daily_trend', 'stat_day',    '日期',       'STRING', 'varchar', 16, TRUE,  'EQ', 1),
('rf_tr_2', 'res_sql_daily_trend', 'day_revenue', '日营收(万)', 'NUMBER', 'numeric', 12, FALSE, 'EQ', 2),
('rf_tr_3', 'res_sql_daily_trend', 'day_orders',  '日订单量',   'NUMBER', 'int8',    10, FALSE, 'EQ', 3),
('rf_tr_4', 'res_sql_daily_trend', 'day_active',  '日活跃数',   'NUMBER', 'int8',    10, FALSE, 'EQ', 4),

('rf_fn_1', 'res_sql_funnel', 'stage_name', '转化阶段', 'STRING', 'varchar', 64, TRUE,  'EQ', 1),
('rf_fn_2', 'res_sql_funnel', 'stage_val',  '商机数量', 'NUMBER', 'int4',    10, FALSE, 'EQ', 2),

('rf_gg_1', 'res_sql_gauge', 'target_name',  '指标名称', 'STRING', 'varchar', 64, TRUE,  'EQ', 1),
('rf_gg_2', 'res_sql_gauge', 'achieve_rate', '达成率',   'NUMBER', 'numeric', 5,  FALSE, 'EQ', 2)
ON CONFLICT (id) DO NOTHING;

-- ============================================================================
-- 5. 预置 11 个开箱即用图表模型（覆盖物理表聚合 + SQL 脚本 + 7 种图表类型）
-- ============================================================================

INSERT INTO slim_admin.cmpt_chart (
    id, chart_code, chart_name, res_id, chart_type, mapping_json, params_json, option_patch_json, perm_code, max_rows, cache_ttl_sec, disabled, remark
) VALUES
-- 4 张核心 KPI 指标卡（关联 SQL 汇总）
('ch_kpi_rev', 'ops:kpi:revenue', '累计经营营收', 'res_sql_kpi_ops', 'KPI',
 '{"valueField":"total_revenue","subValueField":"rev_growth","subLabel":"较上周期","unit":"万元","prefix":"¥","icon":"Coin","tone":"primary"}',
 '[{"key":"regionName","label":"所属区域"},{"key":"bizLine","label":"业务线"}]',
 '{}', '', 10, 30, FALSE, '近 14 日全平台累计营收总额'),

('ch_kpi_ord', 'ops:kpi:orders', '累计成交订单', 'res_sql_kpi_ops', 'KPI',
 '{"valueField":"total_orders","subValueField":"order_growth","subLabel":"较上周期","unit":"笔","icon":"Tickets","tone":"success"}',
 '[{"key":"regionName","label":"所属区域"},{"key":"bizLine","label":"业务线"}]',
 '{}', '', 10, 30, FALSE, '近 14 日全平台累计订单总量'),

('ch_kpi_act', 'ops:kpi:active', '活跃协同人次', 'res_sql_kpi_ops', 'KPI',
 '{"valueField":"total_active","subValueField":"active_growth","subLabel":"较上周期","unit":"人次","icon":"User","tone":"info"}',
 '[{"key":"regionName","label":"所属区域"},{"key":"bizLine","label":"业务线"}]',
 '{}', '', 10, 30, FALSE, '近 14 日累计活跃访问人次'),

('ch_kpi_sla', 'ops:kpi:sla', '服务 SLA 达成率', 'res_sql_kpi_ops', 'KPI',
 '{"valueField":"avg_sla","subValueField":"sla_growth","subLabel":"稳步提升","unit":"%","icon":"CircleCheck","tone":"warning"}',
 '[{"key":"regionName","label":"所属区域"},{"key":"bizLine","label":"业务线"}]',
 '{}', '', 10, 30, FALSE, '服务交付与工单响应平均 SLA 达标率'),

-- 双轴折线+柱状趋势图（关联 SQL）
('ch_line_trend', 'ops:trend:daily', '近 14 日营收与订单趋势', 'res_sql_daily_trend', 'LINE',
 '{"xField":"stat_day","smooth":true,"area":true,"series":[{"field":"day_revenue","name":"日营收","type":"line","unit":"万元","yAxisIndex":0},{"field":"day_orders","name":"日订单量","type":"bar","unit":"笔","yAxisIndex":1}]}',
 '[{"key":"regionName","label":"所属区域"},{"key":"bizLine","label":"业务线"}]',
 '{}', '', 60, 30, FALSE, '展示近 14 日每日营收（折线面积）与订单量（柱状）双轴走势'),

-- 区域营收排行柱状图（直接关联物理表 table:biz_ops_daily 自动 SUM 聚合！）
('ch_bar_region', 'ops:bar:region-revenue', '各区域营收排行', 'res_tbl_biz_ops', 'BAR',
 '{"xField":"region_name","horizontal":false,"sortOrder":"DESC","topN":10,"series":[{"field":"revenue","name":"累计营收","agg":"SUM","unit":"万元"},{"field":"order_count","name":"订单量","agg":"SUM","unit":"笔"}]}',
 '[{"key":"regionName","field":"region_name","op":"EQ","label":"所属区域"},{"key":"bizLine","field":"biz_line","op":"EQ","label":"业务线"}]',
 '{}', '', 50, 30, FALSE, '直接绑定每日经营指标物理表，按所属区域自动执行 SUM 聚合排行'),

-- 业务线订单占比环图（直接关联物理表 table:biz_ops_daily 自动 SUM 聚合！）
('ch_pie_bizline', 'ops:pie:bizline-share', '业务线订单占比', 'res_tbl_biz_ops', 'PIE',
 '{"xField":"biz_line","donut":true,"sortOrder":"DESC","series":[{"field":"order_count","name":"订单量","agg":"SUM","unit":"笔"}]}',
 '[{"key":"regionName","field":"region_name","op":"EQ","label":"所属区域"}]',
 '{}', '', 20, 30, FALSE, '直接绑定物理表按业务线聚合订单占比'),

-- 各机构人员分布横向条形图（直接关联物理表 sys_user 自动 COUNT 聚合 + 下钻 demo:user:list！）
('ch_bar_org_user', 'ops:bar:org-users', '各机构成员分布', 'res_demo_user', 'BAR',
 '{"xField":"org_name","horizontal":true,"sortOrder":"DESC","topN":8,"series":[{"field":"id","name":"成员数","agg":"COUNT","unit":"人"}],"drill":{"listCode":"demo:user:list","paramKey":"org_name"}}',
 '[]',
 '{}', '', 50, 30, FALSE, '直接关联用户物理表按机构分组计数，点击柱条可下钻查看成员明细'),

-- 季度营收目标达成率仪表盘（关联 SQL）
('ch_gauge_target', 'ops:gauge:target', '季度营收目标达成率', 'res_sql_gauge', 'GAUGE',
 '{"xField":"target_name","series":[{"field":"achieve_rate","name":"达成率","unit":"%"}]}',
 '[{"key":"regionName","label":"所属区域"}]',
 '{}', '', 10, 30, FALSE, '核心年度/季度经营目标完成进度仪表盘'),

-- 业务交付转化漏斗图（关联 SQL）
('ch_funnel_biz', 'ops:funnel:delivery', '业务商机交付漏斗', 'res_sql_funnel', 'FUNNEL',
 '{"xField":"stage_name","series":[{"field":"stage_val","name":"项目数","unit":"个"}]}',
 '[]',
 '{}', '', 20, 60, FALSE, '展示从线索触达到最终上线验收的各阶段转化率'),

-- 实时业务动态滚动榜单（直接关联物理表 biz_ops_event，不聚合取最新明细！）
('ch_scroll_events', 'ops:scroll:live-events', '实时业务交付动态', 'res_tbl_biz_event', 'SCROLL_TABLE',
 '{"orderBy":"event_time","sortOrder":"DESC","topN":16,"scrollSpeed":35,"columns":[{"field":"event_no","label":"编号","width":"115px"},{"field":"org_name","label":"机构","width":"110px"},{"field":"title","label":"业务动态"},{"field":"status_label","label":"状态","width":"76px","badge":true},{"field":"amount","label":"金额(万)","width":"84px","align":"right"}]}',
 '[{"key":"bizLine","field":"biz_line","op":"EQ","label":"业务线"}]',
 '{}', '', 30, 15, FALSE, '大屏专用实时轮播动态列表，支持鼠标悬停暂停')
ON CONFLICT (id) DO NOTHING;

-- ============================================================================
-- 6. 预置 2 套开箱即用的大屏与管理看板
-- ============================================================================

INSERT INTO slim_admin.cmpt_dashboard (
    id, dashboard_code, dashboard_name, subtitle, display_mode, screen_theme, refresh_interval_sec, filters_json, layout_json, perm_code, disabled, remark
) VALUES
('dash_screen_ops', 'screen:enterprise-ops', '集团数字化运营指挥大屏', '全集团实时经营态势 · 多区域协同交付监测中心', 'SCREEN', 'cyber-blue', 30,
 '[]',
 '[
   {"id":"w1","chartCode":"ops:kpi:revenue","title":"累计经营营收","colSpan":6,"height":112},
   {"id":"w2","chartCode":"ops:kpi:orders","title":"累计成交订单","colSpan":6,"height":112},
   {"id":"w3","chartCode":"ops:kpi:active","title":"活跃协同人次","colSpan":6,"height":112},
   {"id":"w4","chartCode":"ops:kpi:sla","title":"服务 SLA 达成率","colSpan":6,"height":112},
   {"id":"w5","chartCode":"ops:bar:region-revenue","title":"各区域营收与订单排行","colSpan":7,"height":310},
   {"id":"w6","chartCode":"ops:trend:daily","title":"近 14 日营收与订单趋势","colSpan":10,"height":310},
   {"id":"w7","chartCode":"ops:gauge:target","title":"季度营收目标达成率","colSpan":7,"height":310},
   {"id":"w8","chartCode":"ops:pie:bizline-share","title":"业务线订单占比","colSpan":7,"height":300},
   {"id":"w9","chartCode":"ops:scroll:live-events","title":"实时业务交付动态","colSpan":10,"height":300},
   {"id":"w10","chartCode":"ops:funnel:delivery","title":"业务商机交付漏斗","colSpan":7,"height":300}
 ]',
 '', FALSE, '独立全屏指挥大屏示例，融合 4 张 KPI 数字翻牌 + 物理表聚合图 + SQL 趋势图 + 实时滚动动态'),

('dash_mgr_overview', 'dash:enterprise-overview', '企业经营与组织运行看板', '支持按区域与业务线实时联动筛选，点击图表支持下钻明细', 'DASHBOARD', 'command-light', 0,
 '[
   {"key":"regionName","label":"所属区域","type":"SELECT","options":[{"label":"华南大区","value":"华南大区"},{"label":"华东大区","value":"华东大区"},{"label":"华北大区","value":"华北大区"},{"label":"西南大区","value":"西南大区"},{"label":"华中大区","value":"华中大区"}]},
   {"key":"bizLine","label":"业务线","type":"SELECT","options":[{"label":"云平台服务","value":"云平台服务"},{"label":"企业协同套件","value":"企业协同套件"},{"label":"数据智能分析","value":"数据智能分析"},{"label":"行业解决方案","value":"行业解决方案"}]}
 ]',
 '[
   {"id":"d1","chartCode":"ops:kpi:revenue","title":"累计经营营收","colSpan":6,"height":116},
   {"id":"d2","chartCode":"ops:kpi:orders","title":"累计成交订单","colSpan":6,"height":116},
   {"id":"d3","chartCode":"ops:kpi:active","title":"活跃协同人次","colSpan":6,"height":116},
   {"id":"d4","chartCode":"ops:kpi:sla","title":"服务 SLA 达成率","colSpan":6,"height":116},
   {"id":"d5","chartCode":"ops:trend:daily","title":"近 14 日营收与订单趋势","colSpan":14,"height":340},
   {"id":"d6","chartCode":"ops:pie:bizline-share","title":"业务线订单占比","colSpan":10,"height":340},
   {"id":"d7","chartCode":"ops:bar:region-revenue","title":"各区域营收排行","colSpan":12,"height":320},
   {"id":"d8","chartCode":"ops:bar:org-users","title":"各机构成员分布（点击下钻）","colSpan":12,"height":320}
 ]',
 '', FALSE, '嵌入后台的管理看板示例，跟随 4 套主系统主题并提供顶部筛选联动')
ON CONFLICT (id) DO NOTHING;

-- ============================================================================
-- 7. 新增菜单与按钮权限（挂入常用组件与组件帮助）
-- ============================================================================

INSERT INTO slim_admin.sys_menu (id, parent_id, menu_type, menu_name, path, icon, perm_code, sort_no, visible, disabled) VALUES
('603',  '600', 'C', '图表模型',       '/cmpt/chart',     'PieChart',     'cmpt:chart:list',       4, TRUE, FALSE),
('6031', '603', 'F', '图表新增',       '',                '',             'cmpt:chart:add',        1, TRUE, FALSE),
('6032', '603', 'F', '图表编辑',       '',                '',             'cmpt:chart:edit',       2, TRUE, FALSE),
('6033', '603', 'F', '图表删除',       '',                '',             'cmpt:chart:delete',     3, TRUE, FALSE),
('604',  '600', 'C', '看板与大屏',     '/cmpt/dashboard', 'DataBoard',    'cmpt:dashboard:list',   5, TRUE, FALSE),
('6041', '604', 'F', '看板新增',       '',                '',             'cmpt:dashboard:add',    1, TRUE, FALSE),
('6042', '604', 'F', '看板编辑',       '',                '',             'cmpt:dashboard:edit',   2, TRUE, FALSE),
('6043', '604', 'F', '看板删除',       '',                '',             'cmpt:dashboard:delete', 3, TRUE, FALSE),
('807',  '800', 'C', '图表与大屏组件', '/help/chart',     'DataAnalysis', 'cmpt:help:view',        6, TRUE, FALSE)
ON CONFLICT (id) DO NOTHING;

UPDATE slim_admin.sys_menu SET sort_no = 7 WHERE id = '803';

-- 超级管理员与已有「常用组件 / 组件帮助」权限的角色自动授权
INSERT INTO slim_admin.sys_role_menu (role_id, menu_id)
SELECT '1', id FROM slim_admin.sys_menu
ON CONFLICT (role_id, menu_id) DO NOTHING;

INSERT INTO slim_admin.sys_role_menu (role_id, menu_id)
SELECT DISTINCT role_id, m.id
FROM slim_admin.sys_role_menu rm
CROSS JOIN (VALUES ('603'), ('604'), ('807')) AS m(id)
WHERE rm.menu_id IN ('600', '800')
ON CONFLICT (role_id, menu_id) DO NOTHING;
