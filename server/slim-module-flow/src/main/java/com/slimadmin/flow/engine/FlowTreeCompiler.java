package com.slimadmin.flow.engine;

import com.slimadmin.flow.model.FlowTreeModels;
import com.slimadmin.flow.model.FlowTreeModels.*;
import org.dromara.warm.flow.core.dto.DefJson;
import org.dromara.warm.flow.core.dto.NodeJson;
import org.dromara.warm.flow.core.dto.SkipJson;
import org.dromara.warm.flow.core.enums.NodeType;
import org.dromara.warm.flow.core.enums.SkipType;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * 钉钉/飞书卡片树 (ui_json) -> Warm-Flow 标准 DefJson 权威编译器与合法性校验器
 */
@ConditionalOnProperty(prefix = "warm-flow", name = "enabled", havingValue = "true")
@Component
public class FlowTreeCompiler {

    public static final String COND_PREFIX = "@@slim_cond@@|";
    public static final String RULE_PREFIX = "slim_rule:";

    public record CompiledFlow(
            DefJson defJson,
            Map<String, NodeExtConfig> nodeExtMap,
            Map<String, EdgeConditionMeta> edgeCondMap
    ) {}

    /**
     * 发布前 7 项强校验
     */
    public List<ValidationError> validate(FlowTreeNode root) {
        List<ValidationError> errors = new ArrayList<>();
        if (root == null) {
            errors.add(new ValidationError("root", "根节点", "流程设计内容不能为空"));
            return errors;
        }
        if ("GRAPH".equalsIgnoreCase(root.getMode())) {
            validateGraph(root, errors);
            return errors;
        }
        if (!"START".equals(root.getType())) {
            errors.add(new ValidationError(safe(root.getNodeCode()), safe(root.getNodeName()), "流程必须以发起人节点(START)开头"));
        }
        Set<String> seenCodes = new HashSet<>();
        validateNode(root, seenCodes, errors);
        return errors;
    }

    private void validateGraph(FlowTreeNode root, List<ValidationError> errors) {
        List<GraphNode> nodes = root.getGraphNodes() == null ? List.of() : root.getGraphNodes();
        List<GraphEdge> edges = root.getGraphEdges() == null ? List.of() : root.getGraphEdges();
        if (nodes.isEmpty()) {
            errors.add(new ValidationError("root", "画布", "请至少添加开始、审批和结束节点"));
            return;
        }
        Set<String> seen = new HashSet<>();
        int startCount = 0;
        int endCount = 0;
        Map<String, GraphNode> nodeMap = new LinkedHashMap<>();
        for (GraphNode n : nodes) {
            String code = safe(n.getNodeCode());
            String name = safe(n.getNodeName());
            if (code.isBlank()) {
                errors.add(new ValidationError("", name, "存在缺少编码的节点"));
                continue;
            }
            if (!seen.add(code)) {
                errors.add(new ValidationError(code, name, "节点编码重复：" + code));
            }
            nodeMap.put(code, n);
            String type = safe(n.getType());
            if ("START".equals(type)) startCount++;
            if ("END".equals(type)) endCount++;
            if ("APPROVE".equals(type)) {
                boolean hasValidRule = n.getApproverRules() != null
                        && n.getApproverRules().stream().anyMatch(this::isValidApproverRule);
                if (!hasValidRule) {
                    errors.add(new ValidationError(code, name, "审批节点至少需要配置 1 条有效审批人规则"));
                }
                if ("RATIO".equals(n.getApproveMode())) {
                    int ratio = n.getPassRatio() == null ? 0 : n.getPassRatio();
                    if (ratio < 1 || ratio > 100) {
                        errors.add(new ValidationError(code, name, "比例票签通过比例必须在 1~100 之间"));
                    }
                }
            } else if ("CC".equals(type)) {
                boolean hasCc = n.getCcRules() != null
                        && n.getCcRules().stream().anyMatch(this::isValidApproverRule);
                if (!hasCc) {
                    errors.add(new ValidationError(code, name, "抄送节点至少需要配置 1 条有效抄送人规则"));
                }
            }
        }
        if (startCount != 1) {
            errors.add(new ValidationError("start", "开始节点", "流程图必须且只能包含 1 个开始节点"));
        }
        if (endCount < 1) {
            errors.add(new ValidationError("end", "结束节点", "流程图至少需要包含 1 个结束节点"));
        }

        Map<String, List<GraphEdge>> outMap = new HashMap<>();
        Map<String, List<GraphEdge>> inMap = new HashMap<>();
        for (GraphEdge e : edges) {
            if (!nodeMap.containsKey(safe(e.getSource())) || !nodeMap.containsKey(safe(e.getTarget()))) continue;
            outMap.computeIfAbsent(e.getSource(), k -> new ArrayList<>()).add(e);
            inMap.computeIfAbsent(e.getTarget(), k -> new ArrayList<>()).add(e);
        }

        for (GraphNode n : nodes) {
            String code = safe(n.getNodeCode());
            String name = safe(n.getNodeName());
            String type = safe(n.getType());
            List<GraphEdge> outs = outMap.getOrDefault(code, List.of());
            List<GraphEdge> ins = inMap.getOrDefault(code, List.of());
            if (!"END".equals(type) && outs.isEmpty()) {
                errors.add(new ValidationError(code, name, "节点「" + name + "」没有向下的出线连接"));
            }
            if ("END".equals(type) && !outs.isEmpty()) {
                errors.add(new ValidationError(code, name, "结束节点「" + name + "」不允许再连出下游连线"));
            }
            if (!"START".equals(type) && ins.isEmpty()) {
                errors.add(new ValidationError(code, name, "节点「" + name + "」没有连入的上游连线"));
            }
            if ("START".equals(type) && !ins.isEmpty()) {
                errors.add(new ValidationError(code, name, "开始节点「" + name + "」不允许被其他节点连入"));
            }
            if ("GATEWAY_PARALLEL".equals(type) && outs.size() < 2 && ins.size() < 2) {
                errors.add(new ValidationError(code, name, "并行网关至少需要 2 条出线分叉或 2 条入线汇聚"));
            }
            if ("GATEWAY_EXCLUSIVE".equals(type)) {
                if (outs.size() < 2) {
                    errors.add(new ValidationError(code, name, "条件网关至少需要连接 2 条出线分支"));
                } else {
                    long defCnt = outs.stream().filter(e -> Boolean.TRUE.equals(e.getIsDefault())).count();
                    if (defCnt != 1) {
                        errors.add(new ValidationError(code, name, "条件网关的出线必须且只能有 1 条设为默认兜底分支"));
                    }
                    for (GraphEdge e : outs) {
                        if (!Boolean.TRUE.equals(e.getIsDefault())) {
                            ConditionGroup cg = e.getCondition();
                            if (cg == null || cg.getRules() == null || cg.getRules().isEmpty()) {
                                errors.add(new ValidationError(code, safe(e.getLabel()), "非默认条件连线「" + nonBlank(e.getLabel(), e.getId()) + "」缺少条件规则"));
                            }
                        }
                    }
                }
            }
        }

        if (hasDirectedCycle(nodeMap.keySet(), outMap)) {
            errors.add(new ValidationError("root", "画布", "流程连线存在闭环，请检查节点连接方向"));
        }
    }

    private boolean hasDirectedCycle(Set<String> nodeCodes, Map<String, List<GraphEdge>> outMap) {
        // 0=未访问, 1=访问中, 2=已完成
        Map<String, Integer> state = new HashMap<>();
        for (String code : nodeCodes) {
            if (state.getOrDefault(code, 0) == 0 && dfsCycle(code, outMap, state)) {
                return true;
            }
        }
        return false;
    }

    private boolean dfsCycle(String code, Map<String, List<GraphEdge>> outMap, Map<String, Integer> state) {
        state.put(code, 1);
        for (GraphEdge edge : outMap.getOrDefault(code, List.of())) {
            String next = safe(edge.getTarget());
            int nextState = state.getOrDefault(next, 0);
            if (nextState == 1) {
                return true;
            }
            if (nextState == 0 && dfsCycle(next, outMap, state)) {
                return true;
            }
        }
        state.put(code, 2);
        return false;
    }

    private void validateNode(FlowTreeNode node, Set<String> seenCodes, List<ValidationError> errors) {
        if (node == null) return;
        String code = safe(node.getNodeCode());
        String name = safe(node.getNodeName());
        if (code.isBlank()) {
            errors.add(new ValidationError("", name, "存在缺少 nodeCode 的节点"));
        } else if (!seenCodes.add(code)) {
            errors.add(new ValidationError(code, name, "节点编码重复：" + code));
        }

        String type = safe(node.getType());
        switch (type) {
            case "APPROVE" -> {
                List<ApproverRuleItem> rules = node.getApproverRules();
                boolean hasValidRule = rules != null && rules.stream().anyMatch(this::isValidApproverRule);
                if (!hasValidRule) {
                    errors.add(new ValidationError(code, name, "审批节点至少需要配置 1 条有效审批人规则"));
                }
                if ("RATIO".equals(node.getApproveMode())) {
                    int ratio = node.getPassRatio() == null ? 0 : node.getPassRatio();
                    if (ratio < 1 || ratio > 100) {
                        errors.add(new ValidationError(code, name, "比例票签通过比例必须在 1~100 之间"));
                    }
                }
            }
            case "CC" -> {
                List<ApproverRuleItem> ccRules = node.getCcRules();
                boolean hasCc = ccRules != null && ccRules.stream().anyMatch(this::isValidApproverRule);
                if (!hasCc) {
                    errors.add(new ValidationError(code, name, "抄送节点至少需要配置 1 条有效抄送人规则"));
                }
            }
            case "CONDITION_GROUP" -> {
                List<FlowTreeNode> branches = node.getBranches();
                if (branches == null || branches.size() < 2) {
                    errors.add(new ValidationError(code, name, "条件分支组至少需要包含 2 条分支"));
                } else {
                    long defaultCount = branches.stream().filter(b -> Boolean.TRUE.equals(b.getIsDefault())).count();
                    if (defaultCount != 1) {
                        errors.add(new ValidationError(code, name, "条件分支组必须且只能保留 1 条默认兜底分支"));
                    }
                    for (FlowTreeNode br : branches) {
                        if (!Boolean.TRUE.equals(br.getIsDefault())) {
                            ConditionGroup cg = br.getCondition();
                            if (cg == null || cg.getRules() == null || cg.getRules().isEmpty()) {
                                errors.add(new ValidationError(safe(br.getNodeCode()), safe(br.getNodeName()), "非默认条件分支至少需要配置 1 条条件规则"));
                            } else {
                                for (ConditionRule r : cg.getRules()) {
                                    if (r.getField() == null || r.getField().isBlank()) {
                                        errors.add(new ValidationError(safe(br.getNodeCode()), safe(br.getNodeName()), "条件规则缺少字段名"));
                                    }
                                    boolean unary = "IS_EMPTY".equals(r.getOp()) || "IS_NOT_EMPTY".equals(r.getOp());
                                    if (!unary && (r.getValue() == null || String.valueOf(r.getValue()).isBlank())) {
                                        errors.add(new ValidationError(safe(br.getNodeCode()), safe(br.getNodeName()), "条件规则缺少比较值"));
                                    }
                                }
                            }
                        }
                        if (br.getNodeCode() != null && !br.getNodeCode().isBlank()) {
                            seenCodes.add(br.getNodeCode());
                        }
                        validateNode(br.getChildNode(), seenCodes, errors);
                    }
                }
            }
            case "PARALLEL_GROUP" -> {
                List<FlowTreeNode> branches = node.getBranches();
                if (branches == null || branches.size() < 2) {
                    errors.add(new ValidationError(code, name, "并行分支组至少需要包含 2 条分支"));
                } else {
                    for (FlowTreeNode br : branches) {
                        if (br.getChildNode() == null) {
                            errors.add(new ValidationError(safe(br.getNodeCode()), safe(br.getNodeName()), "并行分支内至少包含 1 个有效节点"));
                        } else {
                            validateNode(br.getChildNode(), seenCodes, errors);
                        }
                    }
                }
            }
            default -> {
                // START / END
            }
        }
        validateNode(node.getChildNode(), seenCodes, errors);
    }

    private boolean isValidApproverRule(ApproverRuleItem r) {
        if (r == null || r.getType() == null || r.getType().isBlank()) return false;
        return switch (r.getType()) {
            case "USER" -> r.getUserIds() != null && !r.getUserIds().isEmpty();
            case "ROLE" -> r.getRoleIds() != null && !r.getRoleIds().isEmpty();
            case "ORG" -> r.getOrgIds() != null && !r.getOrgIds().isEmpty();
            case "VAR_USER" -> r.getVarKey() != null && !r.getVarKey().isBlank();
            case "STARTER", "STARTER_ORG", "PREV_ORG", "SELF_SELECT" -> true;
            default -> false;
        };
    }

    /**
     * 将卡片树编译为 Warm-Flow DefJson + 扩展配置
     */
    public CompiledFlow compile(String flowCode, String flowName, String category, FlowTreeNode root) {
        if (root != null && "GRAPH".equalsIgnoreCase(root.getMode())) {
            return compileGraph(flowCode, flowName, category, root);
        }
        Map<String, NodeJson> nodeMap = new LinkedHashMap<>();
        Map<String, NodeExtConfig> nodeExtMap = new LinkedHashMap<>();
        Map<String, EdgeConditionMeta> edgeCondMap = new LinkedHashMap<>();

        String endCode = findEndCode(root);
        if (endCode == null) {
            endCode = "end";
        }
        NodeJson endNode = new NodeJson()
                .setNodeCode(endCode)
                .setNodeName("流程结束")
                .setNodeType(NodeType.END.getKey())
                .setSkipList(new ArrayList<>());

        NodeExtConfig endExt = new NodeExtConfig();
        endExt.setNodeCode(endCode);
        endExt.setNodeName("流程结束");
        endExt.setNodeKind("END");
        nodeExtMap.put(endCode, endExt);

        // 递归编译主链，末端指向 endCode
        compileChain(root, endCode, nodeMap, nodeExtMap, edgeCondMap);
        nodeMap.put(endCode, endNode);

        // 补充基础坐标，满足 Warm-Flow 结构要求
        int idx = 0;
        for (NodeJson n : nodeMap.values()) {
            n.setCoordinate((120 + idx * 140) + ",160");
            if (n.getSkipList() == null) {
                n.setSkipList(new ArrayList<>());
            }
            idx++;
        }

        DefJson defJson = new DefJson()
                .setFlowCode(flowCode)
                .setFlowName(flowName)
                .setCategory(category == null ? "" : category)
                .setModelValue("CLASSICS")
                .setNodeList(new ArrayList<>(nodeMap.values()));

        return new CompiledFlow(defJson, nodeExtMap, edgeCondMap);
    }

    private CompiledFlow compileGraph(String flowCode, String flowName, String category, FlowTreeNode root) {
        List<GraphNode> gNodes = root.getGraphNodes() == null ? List.of() : root.getGraphNodes();
        List<GraphEdge> gEdges = root.getGraphEdges() == null ? List.of() : root.getGraphEdges();

        Map<String, List<GraphEdge>> outMap = new HashMap<>();
        for (GraphEdge e : gEdges) {
            if (e.getSource() != null && e.getTarget() != null) {
                outMap.computeIfAbsent(e.getSource(), k -> new ArrayList<>()).add(e);
            }
        }

        Map<String, NodeJson> nodeMap = new LinkedHashMap<>();
        Map<String, NodeExtConfig> nodeExtMap = new LinkedHashMap<>();
        Map<String, EdgeConditionMeta> edgeCondMap = new LinkedHashMap<>();

        for (GraphNode gn : gNodes) {
            String code = safe(gn.getNodeCode());
            String name = nonBlank(gn.getNodeName(), code);
            String type = safe(gn.getType());
            int x = gn.getX() == null ? 200 : gn.getX().intValue();
            int y = gn.getY() == null ? 120 : gn.getY().intValue();

            List<GraphEdge> outs = new ArrayList<>(outMap.getOrDefault(code, List.of()));
            List<SkipJson> skips = new ArrayList<>();

            if ("GATEWAY_EXCLUSIVE".equals(type)) {
                outs.sort(Comparator
                        .comparing((GraphEdge e) -> Boolean.TRUE.equals(e.getIsDefault()) ? 1 : 0)
                        .thenComparingInt(e -> e.getPriority() == null ? 99 : e.getPriority()));
                List<ConditionGroup> higherConditions = new ArrayList<>();
                for (int i = 0; i < outs.size(); i++) {
                    GraphEdge ge = outs.get(i);
                    String condKey = code + "_e" + (i + 1);
                    EdgeConditionMeta meta = new EdgeConditionMeta();
                    meta.setCondKey(condKey);
                    meta.setGroupKey(code);
                    meta.setPriority(ge.getPriority() == null ? (i + 1) : ge.getPriority());
                    meta.setIsDefault(Boolean.TRUE.equals(ge.getIsDefault()));
                    meta.setCondition(ge.getCondition());
                    meta.setHigherConditions(new ArrayList<>(higherConditions));
                    edgeCondMap.put(condKey, meta);
                    if (!Boolean.TRUE.equals(ge.getIsDefault()) && ge.getCondition() != null) {
                        higherConditions.add(ge.getCondition());
                    }
                    skips.add(passSkip(code, ge.getTarget(), nonBlank(ge.getLabel(), "条件" + (i + 1)), COND_PREFIX + condKey));
                }
            } else {
                for (GraphEdge ge : outs) {
                    skips.add(passSkip(code, ge.getTarget(), nonBlank(ge.getLabel(), "流转"), null));
                }
            }

            NodeJson nj = new NodeJson()
                    .setNodeCode(code)
                    .setNodeName(name)
                    .setCoordinate(x + "," + y)
                    .setSkipList(skips);

            switch (type) {
                case "START" -> {
                    nj.setNodeType(NodeType.START.getKey());
                    NodeExtConfig ext = new NodeExtConfig();
                    ext.setNodeCode(code);
                    ext.setNodeName(name);
                    ext.setNodeKind("START");
                    nodeExtMap.put(code, ext);
                }
                case "END" -> {
                    nj.setNodeType(NodeType.END.getKey());
                    nj.setSkipList(new ArrayList<>());
                    NodeExtConfig ext = new NodeExtConfig();
                    ext.setNodeCode(code);
                    ext.setNodeName(name);
                    ext.setNodeKind("END");
                    nodeExtMap.put(code, ext);
                }
                case "APPROVE" -> {
                    String ratio = switch (safe(gn.getApproveMode())) {
                        case "AND" -> "100";
                        case "RATIO" -> String.valueOf(gn.getPassRatio() == null ? 100 : gn.getPassRatio());
                        default -> "0";
                    };
                    nj.setNodeType(NodeType.BETWEEN.getKey())
                            .setNodeRatio(ratio)
                            .setPermissionFlag(RULE_PREFIX + code);
                    NodeExtConfig ext = new NodeExtConfig();
                    ext.setNodeCode(code);
                    ext.setNodeName(name);
                    ext.setNodeKind("APPROVE");
                    ext.setApproveMode(nonBlank(gn.getApproveMode(), "OR"));
                    ext.setPassRatio(gn.getPassRatio() == null ? 100 : gn.getPassRatio());
                    ext.setSelectMode(nonBlank(gn.getSelectMode(), "AUTO"));
                    ext.setEmptyStrategy(nonBlank(gn.getEmptyStrategy(), "ADMIN_FALLBACK"));
                    ext.setFallbackUserIds(gn.getFallbackUserIds() == null ? new ArrayList<>() : gn.getFallbackUserIds());
                    ext.setAutoSkipSameApprover(Boolean.TRUE.equals(gn.getAutoSkipSameApprover()));
                    ext.setApproverRules(gn.getApproverRules() == null ? new ArrayList<>() : gn.getApproverRules());
                    ext.setButtons(gn.getButtons() == null || gn.getButtons().isEmpty()
                            ? FlowTreeModels.defaultButtons() : gn.getButtons());
                    ext.setFieldPerms(gn.getFieldPerms() == null ? new LinkedHashMap<>() : gn.getFieldPerms());
                    nodeExtMap.put(code, ext);
                }
                case "CC" -> {
                    nj.setNodeType(NodeType.BETWEEN.getKey())
                            .setNodeRatio("0")
                            .setPermissionFlag("SYSTEM_CC")
                            .setExt("AUTO_CC");
                    NodeExtConfig ext = new NodeExtConfig();
                    ext.setNodeCode(code);
                    ext.setNodeName(name);
                    ext.setNodeKind("CC");
                    ext.setCcRules(gn.getCcRules() == null ? new ArrayList<>() : gn.getCcRules());
                    ext.setSendNotice(gn.getSendNotice() == null || gn.getSendNotice());
                    nodeExtMap.put(code, ext);
                }
                case "GATEWAY_EXCLUSIVE" -> nj.setNodeType(NodeType.SERIAL.getKey());
                case "GATEWAY_PARALLEL" -> nj.setNodeType(NodeType.PARALLEL.getKey());
                default -> nj.setNodeType(NodeType.BETWEEN.getKey());
            }
            nodeMap.put(code, nj);
        }

        DefJson defJson = new DefJson()
                .setFlowCode(flowCode)
                .setFlowName(flowName)
                .setCategory(category == null ? "" : category)
                .setModelValue("CLASSICS")
                .setNodeList(new ArrayList<>(nodeMap.values()));

        return new CompiledFlow(defJson, nodeExtMap, edgeCondMap);
    }

    private String findEndCode(FlowTreeNode node) {
        FlowTreeNode cur = node;
        while (cur != null) {
            if ("END".equals(cur.getType())) {
                return cur.getNodeCode();
            }
            cur = cur.getChildNode();
        }
        return null;
    }

    /**
     * 编译一段顺序链，返回该链的入口节点 code（若整链为空或直接到 END，返回 nextTargetCode）
     */
    private String compileChain(
            FlowTreeNode node,
            String nextTargetCode,
            Map<String, NodeJson> nodeMap,
            Map<String, NodeExtConfig> nodeExtMap,
            Map<String, EdgeConditionMeta> edgeCondMap
    ) {
        if (node == null || "END".equals(node.getType())) {
            return nextTargetCode;
        }

        // 先编译后续链，得到紧邻本节点之后的入口节点 code
        String afterCode = compileChain(node.getChildNode(), nextTargetCode, nodeMap, nodeExtMap, edgeCondMap);
        String type = safe(node.getType());

        return switch (type) {
            case "START" -> {
                NodeJson start = new NodeJson()
                        .setNodeCode(node.getNodeCode())
                        .setNodeName(nonBlank(node.getNodeName(), "发起申请"))
                        .setNodeType(NodeType.START.getKey())
                        .setSkipList(new ArrayList<>(List.of(passSkip(node.getNodeCode(), afterCode, "发起", null))));
                nodeMap.put(start.getNodeCode(), start);

                NodeExtConfig ext = new NodeExtConfig();
                ext.setNodeCode(start.getNodeCode());
                ext.setNodeName(start.getNodeName());
                ext.setNodeKind("START");
                nodeExtMap.put(start.getNodeCode(), ext);
                yield start.getNodeCode();
            }
            case "APPROVE" -> {
                String ratio = switch (safe(node.getApproveMode())) {
                    case "AND" -> "100";
                    case "RATIO" -> String.valueOf(node.getPassRatio() == null ? 100 : node.getPassRatio());
                    default -> "0";
                };
                NodeJson approve = new NodeJson()
                        .setNodeCode(node.getNodeCode())
                        .setNodeName(nonBlank(node.getNodeName(), "审批节点"))
                        .setNodeType(NodeType.BETWEEN.getKey())
                        .setNodeRatio(ratio)
                        .setPermissionFlag(RULE_PREFIX + node.getNodeCode())
                        .setSkipList(new ArrayList<>(List.of(passSkip(node.getNodeCode(), afterCode, "同意", null))));
                nodeMap.put(approve.getNodeCode(), approve);

                NodeExtConfig ext = new NodeExtConfig();
                ext.setNodeCode(approve.getNodeCode());
                ext.setNodeName(approve.getNodeName());
                ext.setNodeKind("APPROVE");
                ext.setApproveMode(nonBlank(node.getApproveMode(), "OR"));
                ext.setPassRatio(node.getPassRatio() == null ? 100 : node.getPassRatio());
                ext.setSelectMode(nonBlank(node.getSelectMode(), "AUTO"));
                ext.setEmptyStrategy(nonBlank(node.getEmptyStrategy(), "ADMIN_FALLBACK"));
                ext.setFallbackUserIds(node.getFallbackUserIds() == null ? new ArrayList<>() : node.getFallbackUserIds());
                ext.setAutoSkipSameApprover(Boolean.TRUE.equals(node.getAutoSkipSameApprover()));
                ext.setApproverRules(node.getApproverRules() == null ? new ArrayList<>() : node.getApproverRules());
                ext.setButtons(node.getButtons() == null || node.getButtons().isEmpty()
                        ? FlowTreeModels.defaultButtons() : node.getButtons());
                ext.setFieldPerms(node.getFieldPerms() == null ? new LinkedHashMap<>() : node.getFieldPerms());
                nodeExtMap.put(approve.getNodeCode(), ext);
                yield approve.getNodeCode();
            }
            case "CC" -> {
                NodeJson cc = new NodeJson()
                        .setNodeCode(node.getNodeCode())
                        .setNodeName(nonBlank(node.getNodeName(), "抄送节点"))
                        .setNodeType(NodeType.BETWEEN.getKey())
                        .setNodeRatio("0")
                        .setPermissionFlag("SYSTEM_CC")
                        .setExt("AUTO_CC")
                        .setSkipList(new ArrayList<>(List.of(passSkip(node.getNodeCode(), afterCode, "抄送完成", null))));
                nodeMap.put(cc.getNodeCode(), cc);

                NodeExtConfig ext = new NodeExtConfig();
                ext.setNodeCode(cc.getNodeCode());
                ext.setNodeName(cc.getNodeName());
                ext.setNodeKind("CC");
                ext.setCcRules(node.getCcRules() == null ? new ArrayList<>() : node.getCcRules());
                ext.setSendNotice(node.getSendNotice() == null || node.getSendNotice());
                nodeExtMap.put(cc.getNodeCode(), ext);
                yield cc.getNodeCode();
            }
            case "CONDITION_GROUP" -> {
                String gwCode = node.getNodeCode();
                List<FlowTreeNode> branches = new ArrayList<>(node.getBranches() == null ? List.of() : node.getBranches());
                branches.sort(Comparator
                        .comparing((FlowTreeNode b) -> Boolean.TRUE.equals(b.getIsDefault()) ? 1 : 0)
                        .thenComparingInt(b -> b.getPriority() == null ? 99 : b.getPriority()));

                List<SkipJson> gwSkips = new ArrayList<>();
                List<ConditionGroup> higherConditions = new ArrayList<>();

                for (int i = 0; i < branches.size(); i++) {
                    FlowTreeNode br = branches.get(i);
                    String brTarget = compileChain(br.getChildNode(), afterCode, nodeMap, nodeExtMap, edgeCondMap);
                    String condKey = gwCode + "_b" + (i + 1);
                    EdgeConditionMeta meta = new EdgeConditionMeta();
                    meta.setCondKey(condKey);
                    meta.setGroupKey(gwCode);
                    meta.setPriority(br.getPriority() == null ? (i + 1) : br.getPriority());
                    meta.setIsDefault(Boolean.TRUE.equals(br.getIsDefault()));
                    meta.setCondition(br.getCondition());
                    meta.setHigherConditions(new ArrayList<>(higherConditions));
                    edgeCondMap.put(condKey, meta);

                    if (!Boolean.TRUE.equals(br.getIsDefault()) && br.getCondition() != null) {
                        higherConditions.add(br.getCondition());
                    }
                    gwSkips.add(passSkip(gwCode, brTarget, nonBlank(br.getNodeName(), "条件" + (i + 1)), COND_PREFIX + condKey));
                }

                NodeJson gw = new NodeJson()
                        .setNodeCode(gwCode)
                        .setNodeName(nonBlank(node.getNodeName(), "条件分支"))
                        .setNodeType(NodeType.SERIAL.getKey())
                        .setSkipList(gwSkips);
                nodeMap.put(gwCode, gw);
                yield gwCode;
            }
            case "PARALLEL_GROUP" -> {
                String forkCode = node.getNodeCode() + "_fork";
                String joinCode = node.getNodeCode() + "_join";
                List<FlowTreeNode> branches = node.getBranches() == null ? List.of() : node.getBranches();
                List<SkipJson> forkSkips = new ArrayList<>();
                for (int i = 0; i < branches.size(); i++) {
                    FlowTreeNode br = branches.get(i);
                    String brEntry = compileChain(br.getChildNode(), joinCode, nodeMap, nodeExtMap, edgeCondMap);
                    forkSkips.add(passSkip(forkCode, brEntry, nonBlank(br.getNodeName(), "并行分支" + (i + 1)), null));
                }
                NodeJson fork = new NodeJson()
                        .setNodeCode(forkCode)
                        .setNodeName(nonBlank(node.getNodeName(), "并行分叉"))
                        .setNodeType(NodeType.PARALLEL.getKey())
                        .setSkipList(forkSkips);
                NodeJson join = new NodeJson()
                        .setNodeCode(joinCode)
                        .setNodeName("并行汇聚")
                        .setNodeType(NodeType.PARALLEL.getKey())
                        .setSkipList(new ArrayList<>(List.of(passSkip(joinCode, afterCode, "汇聚完成", null))));
                nodeMap.put(forkCode, fork);
                nodeMap.put(joinCode, join);
                yield forkCode;
            }
            default -> afterCode;
        };
    }

    private SkipJson passSkip(String from, String to, String name, String condition) {
        SkipJson s = new SkipJson()
                .setNowNodeCode(from)
                .setNextNodeCode(to)
                .setSkipName(name)
                .setSkipType(SkipType.PASS.getKey());
        if (condition != null && !condition.isBlank()) {
            s.setSkipCondition(condition);
        }
        return s;
    }

    private String safe(String s) {
        return s == null ? "" : s.trim();
    }

    private String nonBlank(String s, String def) {
        return (s == null || s.isBlank()) ? def : s.trim();
    }
}
