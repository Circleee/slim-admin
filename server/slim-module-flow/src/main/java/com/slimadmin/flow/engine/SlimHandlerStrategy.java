package com.slimadmin.flow.engine;

import com.slimadmin.flow.domain.SlimFlowDefExtEntity;
import com.slimadmin.flow.model.FlowTreeModels.NodeExtConfig;
import lombok.RequiredArgsConstructor;
import org.dromara.warm.flow.core.strategy.HandlerStrategy;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Warm-Flow 动态办理人策略实现（前缀：slim_rule:）
 * 将节点上的 permissionFlag="slim_rule:<nodeCode>" 实时解析为目标用户 ID 列表
 */
@ConditionalOnProperty(prefix = "warm-flow", name = "enabled", havingValue = "true")
@Component
@RequiredArgsConstructor
public class SlimHandlerStrategy implements HandlerStrategy {

    private final SlimFlowExtHelper extHelper;
    private final SlimApproverResolver approverResolver;

    @Override
    public String getType() {
        return FlowTreeCompiler.RULE_PREFIX;
    }

    @Override
    public String interceptStr() {
        return "";
    }

    @Override
    public Object preEval(String expression, Map<String, Object> variable) {
        if (expression == null || !expression.startsWith(FlowTreeCompiler.RULE_PREFIX)) {
            return List.of();
        }
        String nodeCode = expression.substring(FlowTreeCompiler.RULE_PREFIX.length()).trim();
        Long defId = extHelper.extractDefId(variable);
        if (defId == null) {
            return List.of();
        }
        SlimFlowDefExtEntity ext = extHelper.getByDefId(defId);
        Map<String, NodeExtConfig> nodeMap = extHelper.parseNodeExtMap(ext);
        NodeExtConfig nodeExt = nodeMap.get(nodeCode);
        if (nodeExt == null) {
            return List.of();
        }
        String starterId = variable == null ? null : str(variable.get(SlimFlowExtHelper.VAR_STARTER_ID));
        String starterOrgId = variable == null ? null : str(variable.get(SlimFlowExtHelper.VAR_STARTER_ORG_ID));
        String prevOrgId = variable == null ? null : str(variable.get(SlimFlowExtHelper.VAR_PREV_ORG_ID));
        List<String> selected = extractSelected(variable, nodeCode);

        return approverResolver.resolveForApproveNode(
                nodeExt,
                new SlimApproverResolver.ResolveContext(starterId, starterOrgId, prevOrgId, variable, selected)
        );
    }

    @Override
    public List<String> afterEval(Object o) {
        if (o instanceof List<?> list) {
            List<String> res = new ArrayList<>();
            for (Object item : list) {
                if (item != null && !String.valueOf(item).isBlank()) {
                    res.add(String.valueOf(item).trim());
                }
            }
            return res;
        }
        return List.of();
    }

    private List<String> extractSelected(Map<String, Object> variable, String nodeCode) {
        if (variable == null) return List.of();
        Object raw = variable.get(SlimFlowExtHelper.VAR_SELECTED_PREFIX + nodeCode);
        if (raw instanceof Collection<?> col) {
            List<String> res = new ArrayList<>();
            for (Object item : col) {
                if (item != null && !String.valueOf(item).isBlank()) {
                    res.add(String.valueOf(item).trim());
                }
            }
            return res;
        }
        if (raw instanceof String s && !s.isBlank()) {
            return Arrays.stream(s.split(",")).map(String::trim).filter(v -> !v.isEmpty()).toList();
        }
        return List.of();
    }

    private String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }
}
