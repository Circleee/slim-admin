package com.slimadmin.supervise.cdc;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.supervise.domain.SupCdcSourceEntity;
import com.slimadmin.supervise.model.CdcDiagnosticResult;
import com.slimadmin.supervise.model.DataChangeEvent;
import com.slimadmin.system.service.DynamicDataSourceManager;
import io.debezium.engine.ChangeEvent;
import io.debezium.engine.DebeziumEngine;
import io.debezium.engine.format.Json;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/**
 * 嵌入式 Debezium 3.x 跨库真日志 CDC 适配器（单进程内直连 PG WAL / MySQL Binlog，零 Kafka 零 Flink）
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DebeziumEmbeddedAdapter implements CdcCollectorAdapter {

    public static final String MODE_PG_WAL = "DEBEZIUM_WAL";
    public static final String MODE_MYSQL_BINLOG = "DEBEZIUM_MYSQL";

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final DynamicDataSourceManager dsManager;
    private final ObjectMapper objectMapper;

    private final Map<String, RunningHandle> running = new ConcurrentHashMap<>();

    private record RunningHandle(
            DebeziumEngine<ChangeEvent<String, String>> engine,
            ExecutorService executor
    ) {}

    @Override
    public boolean supports(String captureMode) {
        return MODE_PG_WAL.equalsIgnoreCase(captureMode) || MODE_MYSQL_BINLOG.equalsIgnoreCase(captureMode);
    }

    @Override
    public CdcDiagnosticResult diagnose(SupCdcSourceEntity source) {
        List<CdcDiagnosticResult.CheckItem> items = new ArrayList<>();
        String mode = source.getCaptureMode();
        boolean isMysql = MODE_MYSQL_BINLOG.equalsIgnoreCase(mode);
        String product = "";
        String version = "";

        try {
            DynamicDataSourceManager.DsMeta dsMeta = dsManager.resolve(source.getDsId());
            try (Connection conn = dsMeta.dataSource().getConnection()) {
                DatabaseMetaData meta = conn.getMetaData();
                product = meta.getDatabaseProductName();
                version = meta.getDatabaseProductVersion();
                items.add(new CdcDiagnosticResult.CheckItem("数据库连接", true, product + " " + version));

                if (!isMysql) {
                    // PostgreSQL WAL 逻辑复制前置检查
                    String walLevel = querySingleString(conn, "SHOW wal_level");
                    boolean walOk = "logical".equalsIgnoreCase(walLevel);
                    items.add(new CdcDiagnosticResult.CheckItem(
                            "WAL 逻辑复制级别",
                            walOk,
                            "当前 wal_level=" + walLevel + (walOk ? "（满足条件）" : "（需设为 logical）")
                    ));

                    boolean repOk = false;
                    String roleDetail = "未查询到角色复制权限";
                    try (Statement st = conn.createStatement();
                         ResultSet rs = st.executeQuery("SELECT rolname, rolsuper, rolreplication FROM pg_roles WHERE rolname = current_user")) {
                        if (rs.next()) {
                            boolean isSuper = rs.getBoolean("rolsuper");
                            boolean isRep = rs.getBoolean("rolreplication");
                            repOk = isSuper || isRep;
                            roleDetail = "账号 " + rs.getString("rolname") + "（super=" + isSuper + ", replication=" + isRep + "）";
                        }
                    }
                    items.add(new CdcDiagnosticResult.CheckItem("复制流账号权限", repOk, roleDetail));

                    String maxSlots = querySingleString(conn, "SHOW max_replication_slots");
                    boolean slotOk = parseIntSafe(maxSlots) > 0;
                    items.add(new CdcDiagnosticResult.CheckItem("复制槽配额", slotOk, "max_replication_slots=" + maxSlots));

                    boolean tableOk = checkTableExists(conn, dsMeta.dbType(), source.getSchemaName(), source.getTableName());
                    items.add(new CdcDiagnosticResult.CheckItem("目标监听表存在性", tableOk,
                            (source.getSchemaName() == null ? "" : source.getSchemaName() + ".") + source.getTableName()));

                    boolean ready = items.stream().allMatch(CdcDiagnosticResult.CheckItem::passed);
                    String suggestion = ready
                            ? "已满足嵌入式 Debezium PostgreSQL WAL 逻辑复制全部前置条件，可直接启动。如需在 UPDATE 时捕获完整旧值，建议对目标表执行 ALTER TABLE ... REPLICA IDENTITY FULL。"
                            : (!walOk
                                ? "当前数据库 wal_level=" + walLevel + "，请执行 ALTER SYSTEM SET wal_level = logical; 并重启 PostgreSQL；或无需重启，直接切换为「PG 触发器队列」/「跨库快照轮询」模式立即使用。"
                                : "请检查上方未通过的检查项后再启动。");
                    return new CdcDiagnosticResult(ready, mode, product, version,
                            ready ? "环境就绪，可启用真 WAL 逻辑复制" : "WAL 逻辑复制条件尚未全部满足", items, suggestion);
                } else {
                    // MySQL Binlog 前置检查
                    String logBin = queryMysqlVar(conn, "log_bin");
                    boolean binOk = "ON".equalsIgnoreCase(logBin) || "1".equals(logBin);
                    items.add(new CdcDiagnosticResult.CheckItem("Binlog 开关", binOk, "log_bin=" + logBin));

                    String binFormat = queryMysqlVar(conn, "binlog_format");
                    boolean fmtOk = "ROW".equalsIgnoreCase(binFormat);
                    items.add(new CdcDiagnosticResult.CheckItem("Binlog 格式", fmtOk, "binlog_format=" + binFormat + (fmtOk ? "" : "（需为 ROW）")));

                    String rowImage = queryMysqlVar(conn, "binlog_row_image");
                    boolean imgOk = "FULL".equalsIgnoreCase(rowImage);
                    items.add(new CdcDiagnosticResult.CheckItem("行镜像完整度", imgOk, "binlog_row_image=" + rowImage + (imgOk ? "" : "（推荐 FULL）")));

                    boolean tableOk = checkTableExists(conn, dsMeta.dbType(), source.getSchemaName(), source.getTableName());
                    items.add(new CdcDiagnosticResult.CheckItem("目标监听表存在性", tableOk,
                            (source.getSchemaName() == null ? "" : source.getSchemaName() + ".") + source.getTableName()));

                    boolean ready = binOk && fmtOk && tableOk;
                    String suggestion = ready
                            ? "已满足嵌入式 Debezium MySQL Binlog 监听前置条件，可直接启动。"
                            : "请在 my.cnf 中开启 log_bin=ON、binlog_format=ROW、binlog_row_image=FULL 并授予 REPLICATION SLAVE / REPLICATION CLIENT 权限；或切换为「跨库快照轮询」模式免配置使用。";
                    return new CdcDiagnosticResult(ready, mode, product, version,
                            ready ? "环境就绪，可启用 MySQL Binlog 监听" : "MySQL Binlog 条件尚未全部满足", items, suggestion);
                }
            }
        } catch (Exception e) {
            items.add(new CdcDiagnosticResult.CheckItem("连接与探查", false, e.getMessage() == null ? "连接异常" : e.getMessage()));
            return new CdcDiagnosticResult(false, mode, product, version, "诊断失败", items, "请检查数据源连接配置是否可用。");
        }
    }

    @Override
    public void start(SupCdcSourceEntity source, Consumer<DataChangeEvent> sink, Consumer<String> errorHandler) {
        stop(source.getId());

        // 启动前执行一次快速诊断，不满足条件直接给出清晰可操作提示
        CdcDiagnosticResult diag = diagnose(source);
        if (!diag.ready()) {
            throw new BusinessException(400, diag.suggestion());
        }

        DynamicDataSourceManager.ConnectionSpec spec = dsManager.resolveConnectionSpec(source.getDsId());
        String safeTable = dsManager.validateTableName(source.getTableName());
        String schema = (source.getSchemaName() == null || source.getSchemaName().isBlank())
                ? spec.schemaName()
                : dsManager.validateIdentifier(source.getSchemaName(), "Schema");

        Path dataDir = Paths.get(System.getProperty("user.dir"), "data", "cdc");
        try {
            Files.createDirectories(dataDir);
        } catch (IOException e) {
            throw new BusinessException(500, "创建 CDC 位点目录失败：" + e.getMessage());
        }

        String safeCode = sanitizeName(source.getSourceCode());
        Properties props = new Properties();
        props.setProperty("name", "slim-debezium-" + safeCode);
        props.setProperty("offset.storage", "org.apache.kafka.connect.storage.FileOffsetBackingStore");
        props.setProperty("offset.storage.file.filename", dataDir.resolve("offsets-" + source.getId() + ".dat").toAbsolutePath().toString());
        props.setProperty("offset.flush.interval.ms", "5000");
        props.setProperty("topic.prefix", "slim_cdc_" + safeCode);
        props.setProperty("database.hostname", spec.host());
        props.setProperty("database.port", String.valueOf(spec.port()));
        props.setProperty("database.user", spec.username());
        props.setProperty("database.password", spec.password());
        props.setProperty("decimal.handling.mode", "double");
        props.setProperty("time.precision.mode", "connect");

        String qualified = safeTable.contains(".") ? safeTable : (schema + "." + safeTable);
        props.setProperty("table.include.list", qualified);

        if (MODE_MYSQL_BINLOG.equalsIgnoreCase(source.getCaptureMode())) {
            props.setProperty("connector.class", "io.debezium.connector.mysql.MySqlConnector");
            props.setProperty("database.include.list", schema);
            props.setProperty("database.server.id", String.valueOf(184000 + Math.abs(source.getId().hashCode() % 10000)));
            props.setProperty("snapshot.mode", "schema_only");
            props.setProperty("schema.history.internal", "io.debezium.storage.file.history.FileSchemaHistory");
            props.setProperty("schema.history.internal.file.filename",
                    dataDir.resolve("history-" + source.getId() + ".dat").toAbsolutePath().toString());
        } else {
            props.setProperty("connector.class", "io.debezium.connector.postgresql.PostgresConnector");
            props.setProperty("database.dbname", spec.database());
            props.setProperty("plugin.name", "pgoutput");
            props.setProperty("slot.name", ("slim_cdc_" + safeCode).toLowerCase(Locale.ROOT));
            props.setProperty("publication.autocreate.mode", "filtered");
            props.setProperty("snapshot.mode", "no_data");
        }

        final ClassLoader springClassLoader = Thread.currentThread().getContextClassLoader();
        DebeziumEngine<ChangeEvent<String, String>> engine = DebeziumEngine.create(Json.class)
                .using(props)
                .notifying(record -> handleDebeziumRecord(source, schema, safeTable, record, sink))
                .using((success, message, error) -> {
                    if (!success) {
                        String errText = (message != null && !message.isBlank())
                                ? message
                                : (error != null ? error.getMessage() : "Debezium 引擎异常停止");
                        log.warn("Debezium 采集源 {} 异常终止：{}", source.getSourceCode(), errText);
                        running.remove(source.getId());
                        if (errorHandler != null) {
                            errorHandler.accept(errText);
                        }
                    }
                })
                .build();

        ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "slim-debezium-" + safeCode);
            t.setDaemon(true);
            return t;
        });

        running.put(source.getId(), new RunningHandle(engine, executor));
        executor.submit(() -> {
            ClassLoader prev = Thread.currentThread().getContextClassLoader();
            try {
                Thread.currentThread().setContextClassLoader(springClassLoader);
                engine.run();
            } catch (Throwable ex) {
                log.warn("Debezium 线程异常退出：source={}, err={}", source.getSourceCode(), ex.getMessage());
                running.remove(source.getId());
                if (errorHandler != null) {
                    errorHandler.accept(ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage());
                }
            } finally {
                Thread.currentThread().setContextClassLoader(prev);
            }
        });
        log.info("已启动嵌入式 Debezium 采集源：code={}, mode={}, table={}", source.getSourceCode(), source.getCaptureMode(), qualified);
    }

    @Override
    public void stop(String sourceId) {
        RunningHandle handle = running.remove(sourceId);
        if (handle == null) return;
        try {
            handle.engine().close();
        } catch (IOException e) {
            log.debug("关闭 Debezium 引擎告警：{}", e.getMessage());
        }
        handle.executor().shutdown();
        try {
            if (!handle.executor().awaitTermination(5, TimeUnit.SECONDS)) {
                handle.executor().shutdownNow();
            }
        } catch (InterruptedException e) {
            handle.executor().shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public boolean isRunning(String sourceId) {
        return running.containsKey(sourceId);
    }

    @PreDestroy
    public void shutdownAll() {
        for (String id : new ArrayList<>(running.keySet())) {
            stop(id);
        }
    }

    private void handleDebeziumRecord(
            SupCdcSourceEntity source,
            String defaultSchema,
            String defaultTable,
            ChangeEvent<String, String> record,
            Consumer<DataChangeEvent> sink
    ) {
        String val = record.value();
        if (val == null || val.isBlank()) return;
        try {
            JsonNode root = objectMapper.readTree(val);
            JsonNode payload = root.has("payload") ? root.get("payload") : root;
            if (payload == null || payload.isNull()) return;
            String rawOp = payload.path("op").asText("");
            String op = switch (rawOp) {
                case "c", "r" -> "INSERT";
                case "u" -> "UPDATE";
                case "d" -> "DELETE";
                default -> "";
            };
            if (op.isEmpty()) return;

            Map<String, Object> before = payload.hasNonNull("before")
                    ? objectMapper.convertValue(payload.get("before"), MAP_TYPE)
                    : Collections.emptyMap();
            Map<String, Object> after = payload.hasNonNull("after")
                    ? objectMapper.convertValue(payload.get("after"), MAP_TYPE)
                    : Collections.emptyMap();

            JsonNode srcNode = payload.path("source");
            String schema = srcNode.path("schema").asText(srcNode.path("db").asText(defaultSchema));
            String table = srcNode.path("table").asText(defaultTable);
            long tsMs = payload.path("ts_ms").asLong(System.currentTimeMillis());
            LocalDateTime eventTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(tsMs), ZoneId.systemDefault());

            DataChangeEvent evt = DataChangeEvent.build(
                    source.getId(),
                    source.getSourceCode(),
                    source.getDsId(),
                    schema,
                    table,
                    source.getCaptureMode(),
                    op,
                    source.getPkColumn(),
                    null,
                    before,
                    after,
                    eventTime
            );
            sink.accept(evt);
        } catch (Exception e) {
            log.warn("解析 Debezium CDC 事件失败：source={}, err={}", source.getSourceCode(), e.getMessage());
        }
    }

    private boolean checkTableExists(Connection conn, String dbType, String schema, String tableName) {
        try {
            String cleanTable = tableName.contains(".") ? tableName.substring(tableName.indexOf('.') + 1) : tableName;
            String cleanSchema = tableName.contains(".") ? tableName.substring(0, tableName.indexOf('.')) : schema;
            DatabaseMetaData meta = conn.getMetaData();
            String catalog = "MYSQL".equalsIgnoreCase(dbType) ? cleanSchema : null;
            String schemaPattern = "MYSQL".equalsIgnoreCase(dbType) ? null : cleanSchema;
            try (ResultSet rs = meta.getTables(catalog, schemaPattern, cleanTable, new String[]{"TABLE"})) {
                return rs.next();
            }
        } catch (Exception e) {
            return false;
        }
    }

    private String querySingleString(Connection conn, String sql) {
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getString(1) : "";
        } catch (Exception e) {
            return "";
        }
    }

    private String queryMysqlVar(Connection conn, String varName) {
        if (varName == null || !varName.matches("^[a-zA-Z0-9_]+$")) {
            return "";
        }
        try (java.sql.PreparedStatement ps = conn.prepareStatement("SHOW VARIABLES LIKE ?")) {
            ps.setString(1, varName);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(2) : "";
            }
        } catch (Exception e) {
            return "";
        }
    }

    private int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s == null ? "0" : s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private String sanitizeName(String raw) {
        String s = (raw == null ? "src" : raw).replaceAll("[^a-zA-Z0-9_]", "_");
        return s.length() > 36 ? s.substring(0, 36) : s;
    }
}
