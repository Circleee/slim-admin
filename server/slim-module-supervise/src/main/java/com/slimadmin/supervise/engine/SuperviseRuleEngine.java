package com.slimadmin.supervise.engine;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.supervise.domain.SupAlertLevelEntity;
import com.slimadmin.supervise.domain.SupRuleEntity;
import com.slimadmin.supervise.mapper.SupAlertLevelMapper;
import com.slimadmin.supervise.mapper.SupRuleMapper;
import com.slimadmin.supervise.model.DataChangeEvent;
import com.slimadmin.system.service.DynamicDataSourceManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.expression.MapAccessor;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.DataBindingPropertyAccessor;
import org.springframework.expression.spel.support.SimpleEvaluationContext;
import org.springframework.stereotype.Service;

import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 动态流式数据监督规则引擎
 * 支持 4 类规则：可视化条件组（CDC_CONDITION）、安全沙箱表达式（CDC_EXPR）、滑动时间窗 CEP（CDC_WINDOW）、定时只读 SQL 巡检（SQL_SCHEDULE）
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SuperviseRuleEngine {

    private static final Pattern TEMPLATE_VAR = Pattern.compile("\\$\\{([a-zA-Z0-9_.]+)}");
    private static final Pattern DANGEROUS_EXPR = Pattern.compile(
            "(?i)(\\bT\\s*\\(|\\bnew\\s+|getClass|forName|Runtime|ProcessBuilder|System\\.|Thread\\.|ScriptEngine|ClassLoader)"
    );

    private static final ThreadLocal<DataChangeEvent> CURRENT_EVENT = new ThreadLocal<>();
    private static final MapAccessor READ_ONLY_MAP_ACCESSOR = new MapAccessor() {
        @Override
        public boolean canWrite(EvaluationContext context, Object target, String name) {
            return false;
        }
    };

    private final SupRuleMapper ruleMapper;
    private final SupAlertLevelMapper alertLevelMapper;
    private final DynamicDataSourceManager dsManager;
    private final ObjectMapper objectMapper;
    private final ExpressionParser spelParser = new SpelExpressionParser();

    /** 热加载的已启用 CDC 规则缓存 */
    private final AtomicReference<List<SupRuleEntity>> cachedCdcRules = new AtomicReference<>(List.of());
    /** 滑动时间窗内存计数器：key = ruleId:groupValue */
    private final Map<String, Deque<Long>> slidingWindows = new ConcurrentHashMap<>();

    public record RuleEvalResult(
            boolean matched,
            List<String> hitTrace,
            String renderedTitle,
            String renderedSummary,
            List<Map<String, Object>> sqlSnapshotRows
    ) {}

    /** 热加载全部已启用 CDC 规则到内存 */
    public void reloadCdcRules() {
        List<SupRuleEntity> rules = ruleMapper.selectList(
                new LambdaQueryWrapper<SupRuleEntity>()
                        .eq(SupRuleEntity::getEnabled, true)
                        .in(SupRuleEntity::getRuleType, List.of("CDC_CONDITION", "CDC_EXPR", "CDC_WINDOW"))
                        .orderByAsc(SupRuleEntity::getCreateTime)
        );
        cachedCdcRules.set(List.copyOf(rules));
        log.debug("动态监督规则缓存已热刷新：活跃 CDC 规则 {} 条", rules.size());
    }

    public List<SupRuleEntity> getActiveCdcRulesForSource(String sourceId) {
        if (sourceId == null || sourceId.isBlank()) return List.of();
        return cachedCdcRules.get().stream()
                .filter(r -> sourceId.equals(r.getSourceId()))
                .toList();
    }

    public void validateRuleConfig(String ruleType, String configJson) {
        if (ruleType == null || ruleType.isBlank()) {
            throw new BusinessException(400, "请选择规则类型");
        }
        JsonNode cfg = parseJson(configJson);
        switch (ruleType.toUpperCase(Locale.ROOT)) {
            case "CDC_CONDITION" -> {
                JsonNode conds = cfg.path("conditions");
                if (!conds.isArray() || conds.isEmpty()) {
                    throw new BusinessException(400, "可视化条件组规则至少需要配置 1 条条件");
                }
            }
            case "CDC_EXPR" -> {
                String expr = cfg.path("expression").asText("").trim();
                if (expr.isEmpty()) {
                    throw new BusinessException(400, "表达式规则不能为空");
                }
                assertSafeExpression(expr);
                try {
                    spelParser.parseExpression(expr);
                } catch (Exception e) {
                    throw new BusinessException(400, "表达式语法错误：" + e.getMessage());
                }
            }
            case "CDC_WINDOW" -> {
                int winSec = cfg.path("windowSeconds").asInt(0);
                int threshold = cfg.path("thresholdCount").asInt(0);
                if (winSec < 5 || winSec > 86400) {
                    throw new BusinessException(400, "滑动窗口时长需在 5 ~ 86400 秒之间");
                }
                if (threshold < 1 || threshold > 100000) {
                    throw new BusinessException(400, "触发次数阈值需在 1 ~ 100000 之间");
                }
            }
            case "SQL_SCHEDULE" -> {
                String sql = cfg.path("sql").asText("").trim();
                dsManager.validateReadOnlySql(sql);
            }
            default -> throw new BusinessException(400, "不支持的规则类型：" + ruleType);
        }
    }

    public void validateResolveExpression(String resolveExpr) {
        if (resolveExpr == null || resolveExpr.isBlank()) {
            return;
        }
        String expr = resolveExpr.trim();
        assertSafeExpression(expr);
        try {
            spelParser.parseExpression(expr);
        } catch (Exception e) {
            throw new BusinessException(400, "自动解除表达式语法错误：" + e.getMessage());
        }
    }

    /**
     * 针对单个 CDC 变更事件判定是否满足自动解除条件
     *
     * @param triggerMatched 本次事件是否命中了触发条件（若仍在触发则不允许解除）
     */
    public boolean evaluateAutoResolve(SupRuleEntity rule, DataChangeEvent event, boolean triggerMatched) {
        if (rule == null || event == null || triggerMatched) {
            return false;
        }
        if (!Boolean.TRUE.equals(rule.getAutoResolve())) {
            return false;
        }
        String type = rule.getRuleType() == null ? "" : rule.getRuleType().toUpperCase(Locale.ROOT);
        if (!"CDC_CONDITION".equals(type) && !"CDC_EXPR".equals(type)) {
            return false;
        }
        String customExpr = rule.getResolveExpr() == null ? "" : rule.getResolveExpr().trim();
        if (!customExpr.isEmpty()) {
            return evalExpressionText(customExpr, event, new ArrayList<>());
        }
        // 默认恢复策略：目标记录已被删除，或同主键发生监听范围内的更新但不再命中触发条件
        return "DELETE".equalsIgnoreCase(event.opType()) || matchesOpType(rule.getOpTypes(), event.opType());
    }

    /**
     * 针对单个 CDC 变更事件评估规则
     *
     * @param dryRun true=试跑沙箱模式（不污染真实滑动时间窗）
     */
    public RuleEvalResult evaluateCdcRule(SupRuleEntity rule, DataChangeEvent event, boolean dryRun) {
        List<String> trace = new ArrayList<>();
        // 1. 先检查操作类型过滤
        if (!matchesOpType(rule.getOpTypes(), event.opType())) {
            trace.add("✗ 事件操作类型 " + event.opType() + " 不在监听范围 [" + (rule.getOpTypes() == null ? "ALL" : rule.getOpTypes()) + "]");
            return new RuleEvalResult(false, trace, "", "", List.of());
        }
        trace.add("✓ 事件操作类型匹配：" + event.opType());

        JsonNode cfg = parseJson(rule.getConfigJson());
        boolean matched = switch (rule.getRuleType().toUpperCase(Locale.ROOT)) {
            case "CDC_CONDITION" -> evalConditionGroup(cfg, event, trace);
            case "CDC_EXPR" -> evalSafeExpression(cfg, event, trace);
            case "CDC_WINDOW" -> evalSlidingWindow(rule.getId(), cfg, event, dryRun, trace);
            default -> false;
        };

        if (!matched) {
            return new RuleEvalResult(false, trace, "", "", List.of());
        }

        String title = "[" + severityLabel(rule.getSeverity()) + "] " + rule.getRuleName();
        String summary = renderTemplate(rule, event, Map.of());
        return new RuleEvalResult(true, trace, title, summary, List.of());
    }

    /**
     * 执行定时只读 SQL 巡检规则
     */
    public RuleEvalResult evaluateSqlRule(SupRuleEntity rule) {
        List<String> trace = new ArrayList<>();
        JsonNode cfg = parseJson(rule.getConfigJson());
        String rawSql = cfg.path("sql").asText("").trim();
        String safeSql = dsManager.validateReadOnlySql(rawSql);
        String mode = cfg.path("thresholdMode").asText("ROW_COUNT_GT").toUpperCase(Locale.ROOT);
        double threshold = cfg.path("thresholdValue").asDouble(0.0);

        DynamicDataSourceManager.DsMeta dsMeta = dsManager.resolve(rule.getDsId());
        List<Map<String, Object>> rows = dsMeta.jdbcTemplate().getJdbcTemplate().queryForList(safeSql);
        int rowCount = rows.size();
        double firstVal = 0.0;
        if (!rows.isEmpty() && !rows.get(0).isEmpty()) {
            Object firstCell = rows.get(0).values().iterator().next();
            firstVal = toDouble(firstCell, 0.0);
        }

        boolean matched = switch (mode) {
            case "ROW_COUNT_GTE" -> rowCount >= threshold;
            case "FIRST_VALUE_GT" -> !rows.isEmpty() && firstVal > threshold;
            case "FIRST_VALUE_LT" -> !rows.isEmpty() && firstVal < threshold;
            default -> rowCount > threshold; // ROW_COUNT_GT
        };

        trace.add((matched ? "✓ " : "✗ ") + "SQL 巡检返回 " + rowCount + " 行，首单元格数值=" + firstVal
                + "，判定策略=" + mode + "，阈值=" + threshold);

        List<Map<String, Object>> snapshot = rows.size() > 20 ? rows.subList(0, 20) : rows;
        if (!matched) {
            return new RuleEvalResult(false, trace, "", "", snapshot);
        }

        String title = "[" + severityLabel(rule.getSeverity()) + "] " + rule.getRuleName();
        Map<String, Object> extra = Map.of("rowCount", rowCount, "metricValue", firstVal);
        String summary = renderTemplate(rule, null, extra);
        if (summary.isBlank()) {
            summary = "定时巡检命中异常：共检出 " + rowCount + " 条异常记录";
        }
        return new RuleEvalResult(true, trace, title, summary, snapshot);
    }

    private boolean evalConditionGroup(JsonNode cfg, DataChangeEvent event, List<String> trace) {
        String logic = cfg.path("logic").asText("AND").toUpperCase(Locale.ROOT);
        JsonNode conditions = cfg.path("conditions");
        if (!conditions.isArray() || conditions.isEmpty()) {
            trace.add("✗ 未配置任何判定条件");
            return false;
        }
        boolean isOr = "OR".equals(logic);
        boolean groupResult = !isOr;

        for (JsonNode cond : conditions) {
            String field = cond.path("field").asText("").trim();
            String op = cond.path("operator").asText("EQ").trim().toUpperCase(Locale.ROOT);
            String target = cond.path("value").asText("");
            String fromVal = cond.path("fromValue").asText("");

            Object beforeVal = event.before().get(field);
            Object afterVal = event.after().get(field);
            Object effectiveVal = "DELETE".equals(event.opType()) ? beforeVal : afterVal;

            boolean ok = switch (op) {
                case "CHANGED" -> event.changedFields().contains(field);
                case "FROM_TO" -> strEquals(beforeVal, fromVal) && strEquals(afterVal, target);
                case "EQ" -> strEquals(effectiveVal, target);
                case "NE" -> !strEquals(effectiveVal, target);
                case "GT" -> compareNum(effectiveVal, target) > 0;
                case "GTE" -> compareNum(effectiveVal, target) >= 0;
                case "LT" -> compareNum(effectiveVal, target) < 0;
                case "LTE" -> compareNum(effectiveVal, target) <= 0;
                case "CONTAINS" -> effectiveVal != null && String.valueOf(effectiveVal).contains(target);
                case "NOT_CONTAINS" -> effectiveVal == null || !String.valueOf(effectiveVal).contains(target);
                case "IS_NULL" -> effectiveVal == null || String.valueOf(effectiveVal).isBlank();
                case "NOT_NULL" -> effectiveVal != null && !String.valueOf(effectiveVal).isBlank();
                case "IN" -> Arrays.stream(target.split("[,，]")).map(String::trim).anyMatch(t -> strEquals(effectiveVal, t));
                case "REGEX" -> effectiveVal != null && safeRegexMatch(target, String.valueOf(effectiveVal));
                case "DELTA_ABS_GT" -> {
                    Double b = tryDouble(beforeVal);
                    Double a = tryDouble(afterVal);
                    Double th = tryDouble(target);
                    yield b != null && a != null && th != null && Math.abs(a - b) > th;
                }
                case "DELTA_PCT_GT" -> {
                    Double b = tryDouble(beforeVal);
                    Double a = tryDouble(afterVal);
                    Double th = tryDouble(target);
                    yield b != null && a != null && th != null && Math.abs(b) > 1e-9
                            && (Math.abs(a - b) / Math.abs(b) * 100.0) > th;
                }
                default -> false;
            };

            trace.add((ok ? "✓ " : "✗ ") + describeCondition(field, op, fromVal, target, beforeVal, afterVal));
            if (isOr) {
                groupResult = groupResult || ok;
            } else {
                groupResult = groupResult && ok;
            }
        }
        trace.add("逻辑组合（" + logic + "）最终结果：" + (groupResult ? "命中" : "未命中"));
        return groupResult;
    }

    private boolean evalSafeExpression(JsonNode cfg, DataChangeEvent event, List<String> trace) {
        String exprText = cfg.path("expression").asText("").trim();
        return evalExpressionText(exprText, event, trace);
    }

    private boolean evalExpressionText(String exprText, DataChangeEvent event, List<String> trace) {
        if (exprText == null || exprText.isBlank()) {
            trace.add("✗ 表达式为空");
            return false;
        }
        assertSafeExpression(exprText);
        try {
            CURRENT_EVENT.set(event);
            Map<String, Object> root = new LinkedHashMap<>();
            root.put("op", event.opType());
            root.put("table", event.tableName());
            root.put("pk", event.pkValue());
            root.put("before", event.before());
            root.put("after", event.after());
            root.put("changedFields", event.changedFields());
            root.put("changedCount", event.changedFields().size());

            SimpleEvaluationContext ctx = SimpleEvaluationContext
                    .forPropertyAccessors(DataBindingPropertyAccessor.forReadOnlyAccess(), READ_ONLY_MAP_ACCESSOR)
                    .withRootObject(root)
                    .build();
            ctx.setVariable("op", event.opType());
            ctx.setVariable("table", event.tableName());
            ctx.setVariable("pk", event.pkValue());
            ctx.setVariable("before", event.before());
            ctx.setVariable("after", event.after());
            ctx.setVariable("changedFields", event.changedFields());
            ctx.setVariable("changedCount", event.changedFields().size());
            ctx.setVariable("changed", FN_CHANGED);
            ctx.setVariable("num", FN_NUM);
            ctx.setVariable("abs", FN_ABS);
            ctx.setVariable("deltaPct", FN_DELTA_PCT);

            Expression parsed = spelParser.parseExpression(exprText);
            Boolean result = parsed.getValue(ctx, Boolean.class);
            boolean ok = Boolean.TRUE.equals(result);
            trace.add((ok ? "✓ " : "✗ ") + "安全表达式 [" + exprText + "] 求值结果=" + ok);
            return ok;
        } catch (Exception e) {
            trace.add("✗ 表达式求值异常：" + e.getMessage());
            return false;
        } finally {
            CURRENT_EVENT.remove();
        }
    }

    private boolean evalSlidingWindow(String ruleId, JsonNode cfg, DataChangeEvent event, boolean dryRun, List<String> trace) {
        int winSec = Math.max(5, cfg.path("windowSeconds").asInt(300));
        int threshold = Math.max(1, cfg.path("thresholdCount").asInt(5));
        String groupField = cfg.path("groupByField").asText("").trim();

        String groupKey = "__ALL__";
        if (!groupField.isEmpty()) {
            Object g = event.after().containsKey(groupField) ? event.after().get(groupField) : event.before().get(groupField);
            groupKey = g == null ? "__NULL__" : String.valueOf(g);
        }
        String bucketKey = (ruleId == null ? "sim" : ruleId) + ":" + groupKey;
        long now = System.currentTimeMillis();
        long cutoff = now - winSec * 1000L;

        int count;
        if (dryRun) {
            Deque<Long> existing = slidingWindows.get(bucketKey);
            int cur = 0;
            if (existing != null) {
                synchronized (existing) {
                    for (Long ts : existing) {
                        if (ts >= cutoff) cur++;
                    }
                }
            }
            count = cur + 1;
        } else {
            Deque<Long> deque = slidingWindows.computeIfAbsent(bucketKey, k -> new ArrayDeque<>());
            synchronized (deque) {
                while (!deque.isEmpty() && deque.peekFirst() < cutoff) {
                    deque.pollFirst();
                }
                deque.addLast(now);
                count = deque.size();
            }
        }

        boolean ok = count >= threshold;
        String scopeDesc = groupField.isEmpty() ? "全表" : ("分组 " + groupField + "=" + groupKey);
        trace.add((ok ? "✓ " : "✗ ") + "滑动时间窗（" + winSec + "s，" + scopeDesc + "）当前累计 " + count + " / 阈值 " + threshold);
        return ok;
    }

    private void assertSafeExpression(String expr) {
        if (DANGEROUS_EXPR.matcher(expr).find()) {
            throw new BusinessException(400, "表达式包含受限危险语法，已被安全沙箱拦截");
        }
    }

    private boolean matchesOpType(String opTypes, String eventOp) {
        if (opTypes == null || opTypes.isBlank()) return true;
        for (String t : opTypes.split("[,，]")) {
            if (t.trim().equalsIgnoreCase(eventOp)) return true;
        }
        return false;
    }

    private String renderTemplate(SupRuleEntity rule, DataChangeEvent event, Map<String, Object> extra) {
        String tpl = rule.getMessageTemplate();
        if (tpl == null || tpl.isBlank()) {
            if (event != null) {
                return "表 " + event.tableName() + "（主键 " + event.pkValue() + "）发生 " + event.opType()
                        + "，涉及变更字段：" + String.join("、", event.changedFields());
            }
            return rule.getRuleName();
        }
        Matcher m = TEMPLATE_VAR.matcher(tpl);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String key = m.group(1);
            String val = resolveTemplateVar(key, rule, event, extra);
            m.appendReplacement(sb, Matcher.quoteReplacement(val));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private String resolveTemplateVar(String key, SupRuleEntity rule, DataChangeEvent event, Map<String, Object> extra) {
        if (extra != null && extra.containsKey(key)) {
            return String.valueOf(extra.get(key));
        }
        if ("ruleName".equals(key)) return rule.getRuleName() == null ? "" : rule.getRuleName();
        if (event == null) return "";
        if ("table".equals(key)) return event.tableName();
        if ("pk".equals(key)) return event.pkValue();
        if ("op".equals(key)) return event.opType();
        if ("changedFields".equals(key)) return String.join("、", event.changedFields());
        if (key.startsWith("after.")) {
            Object v = event.after().get(key.substring(6));
            return v == null ? "" : String.valueOf(v);
        }
        if (key.startsWith("before.")) {
            Object v = event.before().get(key.substring(7));
            return v == null ? "" : String.valueOf(v);
        }
        return "";
    }

    private String describeCondition(String field, String op, String fromVal, String target, Object b, Object a) {
        return switch (op) {
            case "CHANGED" -> "字段 " + field + " 发生变更（旧=" + b + " → 新=" + a + "）";
            case "FROM_TO" -> "字段 " + field + " 期望 [" + fromVal + " → " + target + "]，实际 [" + b + " → " + a + "]";
            case "DELTA_ABS_GT" -> "字段 " + field + " 绝对变动 > " + target + "（旧=" + b + " → 新=" + a + "）";
            case "DELTA_PCT_GT" -> "字段 " + field + " 变动幅度 > " + target + "%（旧=" + b + " → 新=" + a + "）";
            default -> "字段 " + field + " " + op + " " + target + "（当前值=" + a + "）";
        };
    }

    private JsonNode parseJson(String json) {
        if (json == null || json.isBlank()) {
            return objectMapper.createObjectNode();
        }
        try {
            return objectMapper.readTree(json);
        } catch (Exception e) {
            throw new BusinessException(400, "规则配置 JSON 格式非法：" + e.getMessage());
        }
    }

    private boolean strEquals(Object actual, String expected) {
        if (actual == null) return expected == null || expected.isEmpty();
        return String.valueOf(actual).trim().equals(expected == null ? "" : expected.trim());
    }

    private int compareNum(Object actual, String expected) {
        Double a = tryDouble(actual);
        Double b = tryDouble(expected);
        if (a == null || b == null) return -1;
        return Double.compare(a, b);
    }

    private Double tryDouble(Object val) {
        if (val == null) return null;
        if (val instanceof Number n) return n.doubleValue();
        try {
            String s = String.valueOf(val).trim();
            return s.isEmpty() ? null : Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private double toDouble(Object val, double def) {
        Double d = tryDouble(val);
        return d == null ? def : d;
    }

    private boolean safeRegexMatch(String pattern, String value) {
        try {
            return Pattern.compile(pattern).matcher(value).find();
        } catch (Exception e) {
            return false;
        }
    }

    private String severityLabel(String severity) {
        String code = severity == null || severity.isBlank() ? "ORANGE" : severity.trim().toUpperCase(Locale.ROOT);
        code = switch (code) {
            case "CRITICAL" -> "RED";
            case "WARN", "WARNING" -> "ORANGE";
            case "INFO" -> "BLUE";
            default -> code;
        };
        try {
            SupAlertLevelEntity lv = alertLevelMapper.selectOne(
                    new LambdaQueryWrapper<SupAlertLevelEntity>()
                            .eq(SupAlertLevelEntity::getLevelCode, code)
                            .last("LIMIT 1")
            );
            if (lv != null && lv.getLevelName() != null && !lv.getLevelName().isBlank()) {
                return lv.getLevelName();
            }
        } catch (Exception ignored) {
        }
        return switch (code) {
            case "RED" -> "红色预警";
            case "ORANGE" -> "橙色预警";
            case "YELLOW" -> "黄色预警";
            case "BLUE" -> "蓝色预警";
            default -> code;
        };
    }

    // ===================== SpEL 安全沙箱白名单辅助函数 =====================

    private static final Method FN_CHANGED = lookupFn("exprChanged", String.class);
    private static final Method FN_NUM = lookupFn("exprNum", Object.class);
    private static final Method FN_ABS = lookupFn("exprAbs", Object.class);
    private static final Method FN_DELTA_PCT = lookupFn("exprDeltaPct", String.class);

    private static Method lookupFn(String name, Class<?>... args) {
        try {
            return SuperviseRuleEngine.class.getDeclaredMethod(name, args);
        } catch (NoSuchMethodException e) {
            throw new IllegalStateException(e);
        }
    }

    public static boolean exprChanged(String field) {
        DataChangeEvent evt = CURRENT_EVENT.get();
        return evt != null && field != null && evt.changedFields().contains(field);
    }

    public static double exprNum(Object val) {
        if (val == null) return 0.0;
        if (val instanceof Number n) return n.doubleValue();
        try {
            return Double.parseDouble(String.valueOf(val).trim());
        } catch (Exception e) {
            return 0.0;
        }
    }

    public static double exprAbs(Object val) {
        return Math.abs(exprNum(val));
    }

    public static double exprDeltaPct(String field) {
        DataChangeEvent evt = CURRENT_EVENT.get();
        if (evt == null || field == null) return 0.0;
        double b = exprNum(evt.before().get(field));
        double a = exprNum(evt.after().get(field));
        if (Math.abs(b) < 1e-9) return 0.0;
        return Math.abs(a - b) / Math.abs(b) * 100.0;
    }
}
