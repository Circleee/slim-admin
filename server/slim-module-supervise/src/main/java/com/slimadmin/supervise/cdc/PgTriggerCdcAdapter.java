package com.slimadmin.supervise.cdc;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.supervise.domain.SupCdcSourceEntity;
import com.slimadmin.supervise.model.CdcDiagnosticResult;
import com.slimadmin.supervise.model.DataChangeEvent;
import com.slimadmin.system.service.DynamicDataSourceManager;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/**
 * PostgreSQL 轻量触发器 + 异步事件队列适配器（零重启开箱即用，天然捕获完整 OLD/NEW 与 DELETE）
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PgTriggerCdcAdapter implements CdcCollectorAdapter {

    public static final String MODE = "PG_TRIGGER";
    private static final Set<String> FORBIDDEN_SELF_TABLES = Set.of(
            "sup_cdc_trigger_queue", "sup_cdc_event", "sup_alert", "sup_cdc_source", "sup_rule", "sup_whitelist"
    );
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final DynamicDataSourceManager dsManager;
    private final JdbcTemplate primaryJdbcTemplate;
    private final ObjectMapper objectMapper;

    private final Map<String, ActiveTriggerSource> activeSources = new ConcurrentHashMap<>();
    private final ScheduledExecutorService poller = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "slim-pg-trigger-consumer");
        t.setDaemon(true);
        return t;
    });
    private volatile boolean pollerStarted = false;

    private record ActiveTriggerSource(
            SupCdcSourceEntity source,
            String qualifiedTable,
            String triggerName,
            Consumer<DataChangeEvent> sink
    ) {}

    @Override
    public boolean supports(String captureMode) {
        return MODE.equalsIgnoreCase(captureMode);
    }

    @Override
    public CdcDiagnosticResult diagnose(SupCdcSourceEntity source) {
        List<CdcDiagnosticResult.CheckItem> items = new ArrayList<>();
        String product = "";
        String version = "";
        boolean isPrimary = DynamicDataSourceManager.DEFAULT_DS_ID.equalsIgnoreCase(source.getDsId());
        items.add(new CdcDiagnosticResult.CheckItem("数据源范围", isPrimary,
                isPrimary ? "主库 PostgreSQL（支持内置触发器缓冲队列）" : "触发器模式仅适用于主库，外部数据源请改用「跨库快照轮询」或「Debezium」"));
        try {
            DynamicDataSourceManager.DsMeta dsMeta = dsManager.resolve(source.getDsId());
            try (Connection conn = dsMeta.dataSource().getConnection()) {
                DatabaseMetaData meta = conn.getMetaData();
                product = meta.getDatabaseProductName();
                version = meta.getDatabaseProductVersion();
                boolean isPg = product.toLowerCase(Locale.ROOT).contains("postgres");
                items.add(new CdcDiagnosticResult.CheckItem("数据库类型", isPg, product + " " + version));

                String rawTable = stripSchema(source.getTableName());
                boolean notSelf = !FORBIDDEN_SELF_TABLES.contains(rawTable.toLowerCase(Locale.ROOT));
                items.add(new CdcDiagnosticResult.CheckItem("防自循环保护", notSelf,
                        notSelf ? "业务表合法，不会产生触发器递归写入" : "禁止对数据监督自身队列/事件表安装触发器"));

                String schema = resolveSchema(source.getSchemaName());
                boolean exists = false;
                try (ResultSet rs = meta.getTables(null, schema, rawTable, new String[]{"TABLE"})) {
                    exists = rs.next();
                }
                items.add(new CdcDiagnosticResult.CheckItem("目标监听表存在性", exists, schema + "." + rawTable));
            }
        } catch (Exception e) {
            items.add(new CdcDiagnosticResult.CheckItem("数据库连接", false, e.getMessage() == null ? "连接失败" : e.getMessage()));
        }

        boolean ready = items.stream().allMatch(CdcDiagnosticResult.CheckItem::passed);
        return new CdcDiagnosticResult(
                ready,
                MODE,
                product,
                version,
                ready ? "环境就绪，无需重启数据库即可毫秒级捕获前后快照" : "触发器监听条件未满足",
                items,
                ready ? "点击启用后会自动在目标表安装轻量触发器，停用时自动卸载清理。" : "请修正未通过项或改用其他采集模式。"
        );
    }

    @Override
    public void start(SupCdcSourceEntity source, Consumer<DataChangeEvent> sink, Consumer<String> errorHandler) {
        CdcDiagnosticResult diag = diagnose(source);
        if (!diag.ready()) {
            throw new BusinessException(400, diag.items().stream()
                    .filter(i -> !i.passed())
                    .map(i -> i.name() + "：" + i.detail())
                    .findFirst()
                    .orElse("触发器监听初始化失败"));
        }

        stop(source.getId());
        ensureTriggerFunction();

        String schema = dsManager.validateIdentifier(resolveSchema(source.getSchemaName()), "Schema");
        String table = dsManager.validateIdentifier(stripSchema(source.getTableName()), "表名");
        String qualifiedTable = "\"" + schema + "\".\"" + table + "\"";
        String triggerName = "trg_slim_sup_" + sanitizeId(source.getId());

        String dropSql = "DROP TRIGGER IF EXISTS \"" + triggerName + "\" ON " + qualifiedTable;
        String createSql = "CREATE TRIGGER \"" + triggerName + "\" "
                + "AFTER INSERT OR UPDATE OR DELETE ON " + qualifiedTable + " "
                + "FOR EACH ROW EXECUTE FUNCTION slim_admin.slim_sup_cdc_trigger_fn('" + sanitizeId(source.getId()) + "')";

        primaryJdbcTemplate.execute(dropSql);
        primaryJdbcTemplate.execute(createSql);

        activeSources.put(source.getId(), new ActiveTriggerSource(source, qualifiedTable, triggerName, sink));
        ensurePollerRunning();
        log.info("已启动 PG 触发器 CDC 采集源：code={}, table={}, trigger={}", source.getSourceCode(), qualifiedTable, triggerName);
    }

    @Override
    public void stop(String sourceId) {
        ActiveTriggerSource active = activeSources.remove(sourceId);
        if (active != null) {
            try {
                primaryJdbcTemplate.execute("DROP TRIGGER IF EXISTS \"" + active.triggerName() + "\" ON " + active.qualifiedTable());
                log.info("已卸载 PG 触发器：trigger={}, table={}", active.triggerName(), active.qualifiedTable());
            } catch (Exception e) {
                log.warn("卸载 PG 触发器跳过：trigger={}, err={}", active.triggerName(), e.getMessage());
            }
        }
    }

    @Override
    public boolean isRunning(String sourceId) {
        return activeSources.containsKey(sourceId);
    }

    /** 主动拉取一次缓冲队列（供测试或高实时同步调用） */
    public void drainQueueNow() {
        if (activeSources.isEmpty()) return;
        try {
            List<Map<String, Object>> rows = primaryJdbcTemplate.queryForList(
                    "SELECT seq_id, source_id, schema_name, table_name, op_type, before_json, after_json, event_time "
                            + "FROM slim_admin.sup_cdc_trigger_queue ORDER BY seq_id ASC LIMIT 200"
            );
            if (rows.isEmpty()) return;

            List<Long> processedSeqIds = new ArrayList<>(rows.size());
            for (Map<String, Object> r : rows) {
                Long seqId = ((Number) r.get("seq_id")).longValue();
                processedSeqIds.add(seqId);
                String srcId = String.valueOf(r.get("source_id"));
                ActiveTriggerSource active = activeSources.get(srcId);
                if (active == null) continue;

                try {
                    String schema = r.get("schema_name") == null ? "" : String.valueOf(r.get("schema_name"));
                    String table = String.valueOf(r.get("table_name"));
                    String op = String.valueOf(r.get("op_type"));
                    Map<String, Object> before = parseJsonMap(r.get("before_json"));
                    Map<String, Object> after = parseJsonMap(r.get("after_json"));
                    LocalDateTime evtTime = toLocalDateTime(r.get("event_time"));

                    DataChangeEvent evt = DataChangeEvent.build(
                            active.source().getId(),
                            active.source().getSourceCode(),
                            active.source().getDsId(),
                            schema,
                            table,
                            MODE,
                            op,
                            active.source().getPkColumn(),
                            null,
                            before,
                            after,
                            evtTime
                    );
                    active.sink().accept(evt);
                } catch (Exception ex) {
                    log.warn("消费触发器 CDC 事件异常：seqId={}, err={}", seqId, ex.getMessage());
                }
            }

            if (!processedSeqIds.isEmpty()) {
                long maxSeq = processedSeqIds.get(processedSeqIds.size() - 1);
                primaryJdbcTemplate.update("DELETE FROM slim_admin.sup_cdc_trigger_queue WHERE seq_id <= ?", maxSeq);
            }
        } catch (Exception e) {
            log.debug("轮询触发器 CDC 缓冲队列跳过：{}", e.getMessage());
        }
    }

    @PreDestroy
    public void shutdown() {
        for (String id : new ArrayList<>(activeSources.keySet())) {
            stop(id);
        }
        poller.shutdown();
        try {
            if (!poller.awaitTermination(5, TimeUnit.SECONDS)) {
                poller.shutdownNow();
            }
        } catch (InterruptedException e) {
            poller.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private synchronized void ensurePollerRunning() {
        if (pollerStarted) return;
        pollerStarted = true;
        poller.scheduleWithFixedDelay(this::drainQueueNow, 500, 800, TimeUnit.MILLISECONDS);
    }

    private void ensureTriggerFunction() {
        primaryJdbcTemplate.execute("""
                CREATE OR REPLACE FUNCTION slim_admin.slim_sup_cdc_trigger_fn()
                RETURNS TRIGGER AS $$
                BEGIN
                    IF (TG_OP = 'INSERT') THEN
                        INSERT INTO slim_admin.sup_cdc_trigger_queue (source_id, schema_name, table_name, op_type, before_json, after_json)
                        VALUES (TG_ARGV[0], TG_TABLE_SCHEMA, TG_TABLE_NAME, 'INSERT', NULL, row_to_json(NEW)::text);
                        PERFORM pg_notify('slim_sup_cdc', TG_ARGV[0]);
                        RETURN NEW;
                    ELSIF (TG_OP = 'UPDATE') THEN
                        INSERT INTO slim_admin.sup_cdc_trigger_queue (source_id, schema_name, table_name, op_type, before_json, after_json)
                        VALUES (TG_ARGV[0], TG_TABLE_SCHEMA, TG_TABLE_NAME, 'UPDATE', row_to_json(OLD)::text, row_to_json(NEW)::text);
                        PERFORM pg_notify('slim_sup_cdc', TG_ARGV[0]);
                        RETURN NEW;
                    ELSIF (TG_OP = 'DELETE') THEN
                        INSERT INTO slim_admin.sup_cdc_trigger_queue (source_id, schema_name, table_name, op_type, before_json, after_json)
                        VALUES (TG_ARGV[0], TG_TABLE_SCHEMA, TG_TABLE_NAME, 'DELETE', row_to_json(OLD)::text, NULL);
                        PERFORM pg_notify('slim_sup_cdc', TG_ARGV[0]);
                        RETURN OLD;
                    END IF;
                    RETURN NULL;
                END;
                $$ LANGUAGE plpgsql;
                """);
    }

    private Map<String, Object> parseJsonMap(Object raw) {
        if (raw == null) return Collections.emptyMap();
        String str = String.valueOf(raw);
        if (str.isBlank()) return Collections.emptyMap();
        try {
            return objectMapper.readValue(str, MAP_TYPE);
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    private LocalDateTime toLocalDateTime(Object obj) {
        if (obj instanceof LocalDateTime ldt) return ldt;
        if (obj instanceof Timestamp ts) return ts.toLocalDateTime();
        return LocalDateTime.now();
    }

    private String resolveSchema(String schemaName) {
        return (schemaName == null || schemaName.isBlank()) ? "slim_admin" : schemaName.trim();
    }

    private String stripSchema(String tableName) {
        if (tableName == null) return "";
        String t = tableName.trim();
        int dot = t.indexOf('.');
        return dot >= 0 ? t.substring(dot + 1) : t;
    }

    private String sanitizeId(String id) {
        return (id == null ? "0" : id).replaceAll("[^a-zA-Z0-9_]", "_");
    }
}
