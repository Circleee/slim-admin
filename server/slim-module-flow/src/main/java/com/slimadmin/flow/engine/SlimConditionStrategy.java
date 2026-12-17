package com.slimadmin.flow.engine;

import com.slimadmin.flow.domain.SlimFlowDefExtEntity;
import com.slimadmin.flow.model.FlowTreeModels.EdgeConditionMeta;
import lombok.RequiredArgsConstructor;
import org.dromara.warm.flow.core.strategy.ConditionStrategy;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Warm-Flow 安全白名单条件策略实现（前缀：@@slim_cond@@|）
 */
@ConditionalOnProperty(prefix = "warm-flow", name = "enabled", havingValue = "true")
@Component
@RequiredArgsConstructor
public class SlimConditionStrategy implements ConditionStrategy {

    private final SlimFlowExtHelper extHelper;
    private final SlimConditionEvaluator evaluator;

    @Override
    public String getType() {
        return FlowTreeCompiler.COND_PREFIX;
    }

    @Override
    public String interceptStr() {
        return "";
    }

    @Override
    public Boolean eval(String expression, Map<String, Object> variable) {
        if (expression == null || !expression.startsWith(FlowTreeCompiler.COND_PREFIX)) {
            return false;
        }
        String condKey = expression.substring(FlowTreeCompiler.COND_PREFIX.length()).trim();
        Long defId = extHelper.extractDefId(variable);
        if (defId == null) {
            return false;
        }
        SlimFlowDefExtEntity ext = extHelper.getByDefId(defId);
        Map<String, EdgeConditionMeta> condMap = extHelper.parseEdgeCondMap(ext);
        EdgeConditionMeta meta = condMap.get(condKey);
        return evaluator.evaluateMeta(meta, variable);
    }
}
