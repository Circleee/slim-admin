package com.slimadmin.supervise.model;

import java.time.LocalDateTime;
import java.util.*;

/**
 * 统一跨库 CDC 数据变更事件模型（屏蔽 Debezium / 触发器 / 快照轮询 / Webhook 底层差异）
 */
public record DataChangeEvent(
        String sourceId,
        String sourceCode,
        String dsId,
        String schemaName,
        String tableName,
        String captureMode,
        String opType,
        String pkValue,
        Map<String, Object> before,
        Map<String, Object> after,
        List<String> changedFields,
        List<FieldDiff> diffs,
        LocalDateTime eventTime
) {
    private static final Set<String> MASKED_FIELDS = Set.of(
            "password_hash", "password", "passwd", "secret", "secret_key", "access_secret"
    );

    public record FieldDiff(String field, Object before, Object after) {}

    public static DataChangeEvent build(
            String sourceId,
            String sourceCode,
            String dsId,
            String schemaName,
            String tableName,
            String captureMode,
            String opType,
            String pkColumn,
            String explicitPkValue,
            Map<String, Object> rawBefore,
            Map<String, Object> rawAfter,
            LocalDateTime eventTime
    ) {
        String normOp = opType == null ? "UPDATE" : opType.trim().toUpperCase(Locale.ROOT);
        Map<String, Object> safeBefore = sanitizeMap(rawBefore);
        Map<String, Object> safeAfter = sanitizeMap(rawAfter);

        String pkCol = (pkColumn == null || pkColumn.isBlank()) ? "id" : pkColumn.trim();
        String pk = explicitPkValue;
        if (pk == null || pk.isBlank()) {
            Object candidate = safeAfter.containsKey(pkCol) ? safeAfter.get(pkCol) : safeBefore.get(pkCol);
            pk = candidate == null ? "" : String.valueOf(candidate);
        }

        List<String> changed = new ArrayList<>();
        List<FieldDiff> diffs = new ArrayList<>();
        Set<String> allKeys = new LinkedHashSet<>();
        allKeys.addAll(safeBefore.keySet());
        allKeys.addAll(safeAfter.keySet());

        for (String key : allKeys) {
            Object b = safeBefore.get(key);
            Object a = safeAfter.get(key);
            if ("INSERT".equals(normOp)) {
                if (a != null) {
                    changed.add(key);
                    diffs.add(new FieldDiff(key, null, a));
                }
            } else if ("DELETE".equals(normOp)) {
                if (b != null) {
                    changed.add(key);
                    diffs.add(new FieldDiff(key, b, null));
                }
            } else {
                if (!valueEquals(b, a)) {
                    changed.add(key);
                    diffs.add(new FieldDiff(key, b, a));
                }
            }
        }

        return new DataChangeEvent(
                sourceId,
                sourceCode,
                dsId,
                schemaName == null ? "" : schemaName,
                tableName == null ? "" : tableName,
                captureMode == null ? "" : captureMode,
                normOp,
                pk,
                safeBefore,
                safeAfter,
                changed,
                diffs,
                eventTime == null ? LocalDateTime.now() : eventTime
        );
    }

    private static Map<String, Object> sanitizeMap(Map<String, Object> raw) {
        if (raw == null || raw.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, Object> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : raw.entrySet()) {
            if (entry.getKey() == null) continue;
            String k = entry.getKey();
            if (MASKED_FIELDS.contains(k.toLowerCase(Locale.ROOT))) {
                copy.put(k, "***");
            } else {
                copy.put(k, entry.getValue());
            }
        }
        return copy;
    }

    private static boolean valueEquals(Object a, Object b) {
        if (a == b) return true;
        if (a == null || b == null) return false;
        if (a instanceof Number na && b instanceof Number nb) {
            return Double.compare(na.doubleValue(), nb.doubleValue()) == 0;
        }
        return String.valueOf(a).equals(String.valueOf(b));
    }
}
