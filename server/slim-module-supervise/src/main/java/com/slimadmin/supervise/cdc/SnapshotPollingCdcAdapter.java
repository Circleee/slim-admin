package com.slimadmin.supervise.cdc;

import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.supervise.domain.SupCdcSourceEntity;
import com.slimadmin.supervise.model.CdcDiagnosticResult;
import com.slimadmin.supervise.model.DataChangeEvent;
import com.slimadmin.system.service.DynamicDataSourceManager;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/**
 * 跨库通用快照轮询 CDC 适配器（零入侵、零特权要求，兼容任意 PostgreSQL / MySQL / 只读外库并精确计算前后 Diff）
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SnapshotPollingCdcAdapter implements CdcCollectorAdapter {

    public static final String MODE = "SNAPSHOT_POLLING";
    private static final int MAX_SNAPSHOT_ROWS = 5000;

    private final DynamicDataSourceManager dsManager;

    private final Map<String, PollingHandle> handles = new ConcurrentHashMap<>();
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2, r -> {
        Thread t = new Thread(r, "slim-cdc-snapshot-poller");
        t.setDaemon(true);
        return t;
    });

    private static final class PollingHandle {
        final SupCdcSourceEntity source;
        final String qualifiedTable;
        final String pkColumn;
        final Consumer<DataChangeEvent> sink;
        final Consumer<String> errorHandler;
        volatile Map<String, Map<String, Object>> baseline;
        ScheduledFuture<?> future;

        PollingHandle(SupCdcSourceEntity source, String qualifiedTable, String pkColumn,
                      Consumer<DataChangeEvent> sink, Consumer<String> errorHandler,
                      Map<String, Map<String, Object>> baseline) {
            this.source = source;
            this.qualifiedTable = qualifiedTable;
            this.pkColumn = pkColumn;
            this.sink = sink;
            this.errorHandler = errorHandler;
            this.baseline = baseline;
        }
    }

    @Override
    public boolean supports(String captureMode) {
        return MODE.equalsIgnoreCase(captureMode);
    }

    @Override
    public CdcDiagnosticResult diagnose(SupCdcSourceEntity source) {
        List<CdcDiagnosticResult.CheckItem> items = new ArrayList<>();
        String product = "";
        String version = "";
        try {
            DynamicDataSourceManager.DsMeta dsMeta = dsManager.resolve(source.getDsId());
            try (Connection conn = dsMeta.dataSource().getConnection()) {
                DatabaseMetaData meta = conn.getMetaData();
                product = meta.getDatabaseProductName();
                version = meta.getDatabaseProductVersion();
                items.add(new CdcDiagnosticResult.CheckItem("跨库连接", true, product + " " + version));
            }
            String qualified = dsManager.quoteQualifiedTable(dsMeta.dbType(), source.getSchemaName(), source.getTableName());
            Long cnt = dsMeta.jdbcTemplate().getJdbcTemplate().queryForObject("SELECT COUNT(1) FROM " + qualified, Long.class);
            long rowCount = cnt == null ? 0L : cnt;
            boolean sizeOk = rowCount <= MAX_SNAPSHOT_ROWS;
            items.add(new CdcDiagnosticResult.CheckItem("只读查询与规模检查", true,
                    "表 " + source.getTableName() + " 当前 " + rowCount + " 行" + (sizeOk ? "（适合全量快照对比）" : "（超过 5000 行，将仅对比前 5000 行）")));

            String pk = dsManager.validateIdentifier(
                    (source.getPkColumn() == null || source.getPkColumn().isBlank()) ? "id" : source.getPkColumn(), "主键列");
            String quotedPk = dsManager.quoteIdent(dsMeta.dbType(), pk);
            dsMeta.jdbcTemplate().getJdbcTemplate().queryForList("SELECT " + quotedPk + " FROM " + qualified + " LIMIT 1");
            items.add(new CdcDiagnosticResult.CheckItem("主键列校验", true, "主键列 " + pk + " 读取正常"));
        } catch (Exception e) {
            items.add(new CdcDiagnosticResult.CheckItem("表访问检查", false, e.getMessage() == null ? "无法查询目标表" : e.getMessage()));
        }

        boolean ready = items.stream().allMatch(CdcDiagnosticResult.CheckItem::passed);
        return new CdcDiagnosticResult(
                ready,
                MODE,
                product,
                version,
                ready ? "跨库快照轮询就绪（支持任意只读数据库）" : "表访问或主键列检查未通过",
                items,
                ready ? "零改库、零特权要求，按周期对比快照并精确生成新增/修改/删除事件与字段 Diff。" : "请检查数据源连接、表名及主键列是否正确。"
        );
    }

    @Override
    public void start(SupCdcSourceEntity source, Consumer<DataChangeEvent> sink, Consumer<String> errorHandler) {
        stop(source.getId());
        DynamicDataSourceManager.DsMeta dsMeta = dsManager.resolve(source.getDsId());
        String qualified = dsManager.quoteQualifiedTable(dsMeta.dbType(), source.getSchemaName(), source.getTableName());
        String pkCol = dsManager.validateIdentifier(
                (source.getPkColumn() == null || source.getPkColumn().isBlank()) ? "id" : source.getPkColumn(), "主键列");

        Map<String, Map<String, Object>> initial = fetchSnapshot(dsMeta, qualified, pkCol);
        PollingHandle handle = new PollingHandle(source, qualified, pkCol, sink, errorHandler, initial);

        int intervalSec = (source.getPollIntervalSec() == null || source.getPollIntervalSec() < 2)
                ? 5 : Math.min(source.getPollIntervalSec(), 300);
        handle.future = scheduler.scheduleWithFixedDelay(() -> pollOnce(handle), intervalSec, intervalSec, TimeUnit.SECONDS);
        handles.put(source.getId(), handle);
        log.info("已启动跨库快照轮询 CDC：code={}, table={}, baselineRows={}, interval={}s",
                source.getSourceCode(), qualified, initial.size(), intervalSec);
    }

    /** 主动触发一次快照轮询对比（便于手工测试或集成验证） */
    public void pollNow(String sourceId) {
        PollingHandle handle = handles.get(sourceId);
        if (handle != null) {
            pollOnce(handle);
        }
    }

    @Override
    public void stop(String sourceId) {
        PollingHandle handle = handles.remove(sourceId);
        if (handle != null && handle.future != null) {
            handle.future.cancel(false);
        }
    }

    @Override
    public boolean isRunning(String sourceId) {
        return handles.containsKey(sourceId);
    }

    @PreDestroy
    public void shutdown() {
        for (String id : new ArrayList<>(handles.keySet())) {
            stop(id);
        }
        scheduler.shutdown();
        try {
            if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            scheduler.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private void pollOnce(PollingHandle handle) {
        try {
            DynamicDataSourceManager.DsMeta dsMeta = dsManager.resolve(handle.source.getDsId());
            Map<String, Map<String, Object>> current = fetchSnapshot(dsMeta, handle.qualifiedTable, handle.pkColumn);
            Map<String, Map<String, Object>> prev = handle.baseline;
            LocalDateTime now = LocalDateTime.now();

            // 1. 新增 & 修改
            for (Map.Entry<String, Map<String, Object>> entry : current.entrySet()) {
                String pk = entry.getKey();
                Map<String, Object> curRow = entry.getValue();
                Map<String, Object> oldRow = prev.get(pk);
                if (oldRow == null) {
                    emit(handle, "INSERT", pk, Collections.emptyMap(), curRow, now);
                } else if (!rowsEqual(oldRow, curRow)) {
                    emit(handle, "UPDATE", pk, oldRow, curRow, now);
                }
            }
            // 2. 删除
            for (Map.Entry<String, Map<String, Object>> entry : prev.entrySet()) {
                if (!current.containsKey(entry.getKey())) {
                    emit(handle, "DELETE", entry.getKey(), entry.getValue(), Collections.emptyMap(), now);
                }
            }
            handle.baseline = current;
        } catch (Exception e) {
            log.warn("快照轮询 CDC 异常：source={}, err={}", handle.source.getSourceCode(), e.getMessage());
            if (handle.errorHandler != null) {
                handle.errorHandler.accept(e.getMessage() == null ? "轮询读取失败" : e.getMessage());
            }
        }
    }

    private void emit(PollingHandle handle, String op, String pk, Map<String, Object> before, Map<String, Object> after, LocalDateTime now) {
        DataChangeEvent evt = DataChangeEvent.build(
                handle.source.getId(),
                handle.source.getSourceCode(),
                handle.source.getDsId(),
                handle.source.getSchemaName(),
                handle.source.getTableName(),
                MODE,
                op,
                handle.pkColumn,
                pk,
                before,
                after,
                now
        );
        handle.sink.accept(evt);
    }

    private Map<String, Map<String, Object>> fetchSnapshot(DynamicDataSourceManager.DsMeta dsMeta, String qualifiedTable, String pkCol) {
        String quotedPk = dsManager.quoteIdent(dsMeta.dbType(), pkCol);
        String sql = "SELECT * FROM " + qualifiedTable + " ORDER BY " + quotedPk + " ASC LIMIT " + MAX_SNAPSHOT_ROWS;
        List<Map<String, Object>> rows;
        try {
            rows = dsMeta.jdbcTemplate().getJdbcTemplate().queryForList(sql);
        } catch (Exception e) {
            throw new BusinessException(400, "查询快照失败：" + e.getMessage());
        }
        Map<String, Map<String, Object>> snapshot = new LinkedHashMap<>(rows.size());
        for (Map<String, Object> raw : rows) {
            Map<String, Object> normalized = new LinkedHashMap<>();
            Object pkVal = null;
            for (Map.Entry<String, Object> col : raw.entrySet()) {
                String k = col.getKey();
                Object v = normalizeValue(col.getValue());
                normalized.put(k, v);
                if (k.equalsIgnoreCase(pkCol)) {
                    pkVal = v;
                }
            }
            if (pkVal != null) {
                snapshot.put(String.valueOf(pkVal), normalized);
            }
        }
        return snapshot;
    }

    private Object normalizeValue(Object v) {
        if (v == null) return null;
        if (v instanceof java.sql.Timestamp ts) return ts.toLocalDateTime().toString();
        if (v instanceof java.sql.Date d) return d.toLocalDate().toString();
        return v;
    }

    private boolean rowsEqual(Map<String, Object> a, Map<String, Object> b) {
        if (a.size() != b.size()) return false;
        for (Map.Entry<String, Object> e : a.entrySet()) {
            Object bv = b.get(e.getKey());
            if (!Objects.equals(String.valueOf(e.getValue()), String.valueOf(bv))) {
                return false;
            }
        }
        return true;
    }
}
