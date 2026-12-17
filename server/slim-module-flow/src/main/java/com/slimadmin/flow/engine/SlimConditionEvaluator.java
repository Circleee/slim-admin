package com.slimadmin.flow.engine;

import com.slimadmin.flow.model.FlowTreeModels.ConditionGroup;
import com.slimadmin.flow.model.FlowTreeModels.ConditionRule;
import com.slimadmin.flow.model.FlowTreeModels.EdgeConditionMeta;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.*;

/**
 * 安全白名单条件规则求值器（严禁执行任意脚本）
 */
@ConditionalOnProperty(prefix = "warm-flow", name = "enabled", havingValue = "true")
@Component
public class SlimConditionEvaluator {

    public boolean evaluateMeta(EdgeConditionMeta meta, Map<String, Object> variables) {
        if (meta == null) return false;
        Map<String, Object> vars = variables == null ? Collections.emptyMap() : variables;
        // 保证按优先级排他：只要有任何更高优先级的兄弟条件成立，当前分支必须返回 false
        if (meta.getHigherConditions() != null) {
            for (ConditionGroup higher : meta.getHigherConditions()) {
                if (evaluateGroup(higher, vars)) {
                    return false;
                }
            }
        }
        if (Boolean.TRUE.equals(meta.getIsDefault())) {
            return true;
        }
        return evaluateGroup(meta.getCondition(), vars);
    }

    public boolean evaluateGroup(ConditionGroup group, Map<String, Object> variables) {
        if (group == null || group.getRules() == null || group.getRules().isEmpty()) {
            return true;
        }
        boolean isOr = "OR".equalsIgnoreCase(group.getLogic());
        for (ConditionRule rule : group.getRules()) {
            boolean matched = evaluateRule(rule, variables);
            if (isOr && matched) return true;
            if (!isOr && !matched) return false;
        }
        return !isOr;
    }

    public boolean evaluateRule(ConditionRule rule, Map<String, Object> variables) {
        if (rule == null || rule.getField() == null || rule.getField().isBlank()) return false;
        Object actual = variables == null ? null : variables.get(rule.getField());
        Object expected = rule.getValue();
        String op = rule.getOp() == null ? "EQ" : rule.getOp().toUpperCase(Locale.ROOT);

        return switch (op) {
            case "IS_EMPTY" -> isEmpty(actual);
            case "IS_NOT_EMPTY" -> !isEmpty(actual);
            case "EQ" -> equalsFlex(actual, expected);
            case "NEQ" -> !equalsFlex(actual, expected);
            case "GT" -> compareNumbers(actual, expected) > 0;
            case "GTE" -> compareNumbers(actual, expected) >= 0;
            case "LT" -> compareNumbers(actual, expected) < 0;
            case "LTE" -> compareNumbers(actual, expected) <= 0;
            case "CONTAINS" -> actual != null && expected != null
                    && String.valueOf(actual).contains(String.valueOf(expected));
            case "IN" -> inList(actual, expected);
            case "NOT_IN" -> !inList(actual, expected);
            default -> false;
        };
    }

    private boolean isEmpty(Object val) {
        if (val == null) return true;
        if (val instanceof CharSequence cs) return cs.toString().trim().isEmpty();
        if (val instanceof Collection<?> col) return col.isEmpty();
        return false;
    }

    private boolean equalsFlex(Object a, Object b) {
        if (a == null && b == null) return true;
        if (a == null || b == null) return false;
        BigDecimal na = toNumber(a);
        BigDecimal nb = toNumber(b);
        if (na != null && nb != null) {
            return na.compareTo(nb) == 0;
        }
        return String.valueOf(a).trim().equals(String.valueOf(b).trim());
    }

    private int compareNumbers(Object a, Object b) {
        BigDecimal na = toNumber(a);
        BigDecimal nb = toNumber(b);
        if (na != null && nb != null) {
            return na.compareTo(nb);
        }
        if (a == null || b == null) {
            return -1;
        }
        return String.valueOf(a).compareTo(String.valueOf(b));
    }

    private BigDecimal toNumber(Object v) {
        if (v instanceof BigDecimal bd) return bd;
        if (v instanceof Number n) return new BigDecimal(n.toString());
        if (v instanceof String s) {
            String t = s.trim();
            if (t.isEmpty()) return null;
            try {
                return new BigDecimal(t);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private boolean inList(Object actual, Object expected) {
        if (actual == null || expected == null) return false;
        String actStr = String.valueOf(actual).trim();
        if (expected instanceof Collection<?> col) {
            for (Object item : col) {
                if (item != null && actStr.equals(String.valueOf(item).trim())) return true;
            }
            return false;
        }
        String[] parts = String.valueOf(expected).split(",");
        for (String p : parts) {
            if (actStr.equals(p.trim())) return true;
        }
        return false;
    }
}
