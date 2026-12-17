package com.slimadmin.flow.engine;

import com.slimadmin.flow.engine.FlowTreeCompiler.CompiledFlow;
import com.slimadmin.flow.model.FlowTreeModels.ApproverRuleItem;
import com.slimadmin.flow.model.FlowTreeModels.ConditionGroup;
import com.slimadmin.flow.model.FlowTreeModels.ConditionRule;
import com.slimadmin.flow.model.FlowTreeModels.EdgeConditionMeta;
import com.slimadmin.flow.model.FlowTreeModels.FlowTreeNode;
import com.slimadmin.flow.model.FlowTreeModels.GraphEdge;
import com.slimadmin.flow.model.FlowTreeModels.GraphNode;
import com.slimadmin.flow.model.FlowTreeModels.ValidationError;
import org.dromara.warm.flow.core.dto.NodeJson;
import org.dromara.warm.flow.core.enums.NodeType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlowTreeCompilerTest {

    private final FlowTreeCompiler compiler = new FlowTreeCompiler();

    @Test
    void validateShouldRejectNullOrNonStartRootAndDuplicateCodes() {
        List<ValidationError> nullErrors = compiler.validate(null);
        assertEquals(1, nullErrors.size());

        FlowTreeNode badRoot = approveNode("ap_1", "部门审批", userRule("u1"));
        FlowTreeNode dupChild = approveNode("ap_1", "重复编码节点", userRule("u2"));
        badRoot.setChildNode(dupChild);

        List<ValidationError> errors = compiler.validate(badRoot);
        assertTrue(errors.stream().anyMatch(e -> e.message().contains("START")));
        assertTrue(errors.stream().anyMatch(e -> e.message().contains("节点编码重复")));
    }

    @Test
    void validateShouldCheckApproverRuleRatioAndConditionBranches() {
        FlowTreeNode root = startNode("start");

        FlowTreeNode invalidApprove = new FlowTreeNode();
        invalidApprove.setNodeCode("ap_bad");
        invalidApprove.setNodeName("无效比例审批");
        invalidApprove.setType("APPROVE");
        invalidApprove.setApproveMode("RATIO");
        invalidApprove.setPassRatio(120);

        FlowTreeNode condGroup = new FlowTreeNode();
        condGroup.setNodeCode("cg_1");
        condGroup.setNodeName("条件路由");
        condGroup.setType("CONDITION_GROUP");

        FlowTreeNode br1 = new FlowTreeNode();
        br1.setNodeCode("br_1");
        br1.setNodeName("大额分支");
        br1.setType("CONDITION_BRANCH");
        br1.setIsDefault(false);
        // 故意不配 condition 规则

        FlowTreeNode br2 = new FlowTreeNode();
        br2.setNodeCode("br_2");
        br2.setNodeName("非空分支");
        br2.setType("CONDITION_BRANCH");
        br2.setIsDefault(false);
        ConditionRule unaryRule = new ConditionRule();
        unaryRule.setField("attachment");
        unaryRule.setOp("IS_NOT_EMPTY");
        ConditionGroup unaryGroup = new ConditionGroup();
        unaryGroup.setRules(List.of(unaryRule));
        br2.setCondition(unaryGroup);

        condGroup.setBranches(List.of(br1, br2));
        invalidApprove.setChildNode(condGroup);
        root.setChildNode(invalidApprove);

        List<ValidationError> errors = compiler.validate(root);
        assertTrue(errors.stream().anyMatch(e -> e.message().contains("有效审批人规则")));
        assertTrue(errors.stream().anyMatch(e -> e.message().contains("1~100")));
        assertTrue(errors.stream().anyMatch(e -> e.message().contains("1 条默认兜底分支")));
        assertTrue(errors.stream().anyMatch(e -> e.message().contains("至少需要配置 1 条条件规则")));
        // IS_NOT_EMPTY 一元操作符不应报缺少比较值
        assertFalse(errors.stream().anyMatch(e -> "br_2".equals(e.nodeCode()) && e.message().contains("缺少比较值")));
    }

    @Test
    void compileTreeShouldBuildWarmFlowNodesConditionsAndSequentialApprovers() {
        FlowTreeNode root = startNode("start");

        // 条件组：金额 > 10000 走总监会签，默认走主管依次审批
        FlowTreeNode condGroup = new FlowTreeNode();
        condGroup.setNodeCode("cg_amount");
        condGroup.setNodeName("金额分流");
        condGroup.setType("CONDITION_GROUP");

        FlowTreeNode highBranch = new FlowTreeNode();
        highBranch.setNodeCode("br_high");
        highBranch.setNodeName("大额");
        highBranch.setType("CONDITION_BRANCH");
        highBranch.setPriority(1);
        highBranch.setIsDefault(false);
        ConditionRule gtRule = new ConditionRule();
        gtRule.setField("amount");
        gtRule.setOp("GT");
        gtRule.setValue(10000);
        ConditionGroup highCond = new ConditionGroup();
        highCond.setRules(List.of(gtRule));
        highBranch.setCondition(highCond);
        FlowTreeNode directorApprove = approveNode("ap_director", "总监会签", userRule("u_dir1", "u_dir2"));
        directorApprove.setApproveMode("AND");
        highBranch.setChildNode(directorApprove);

        FlowTreeNode defaultBranch = new FlowTreeNode();
        defaultBranch.setNodeCode("br_def");
        defaultBranch.setNodeName("常规默认");
        defaultBranch.setType("CONDITION_BRANCH");
        defaultBranch.setPriority(2);
        defaultBranch.setIsDefault(true);

        FlowTreeNode parallelGroup = new FlowTreeNode();
        parallelGroup.setNodeCode("pg_review");
        parallelGroup.setNodeName("并行联审");
        parallelGroup.setType("PARALLEL_GROUP");
        FlowTreeNode pBr1 = new FlowTreeNode();
        pBr1.setNodeCode("p_br1");
        pBr1.setNodeName("法务分支");
        pBr1.setType("PARALLEL_BRANCH");
        FlowTreeNode seqApprove = approveNode("ap_seq", "法务依次审批", userRule("u_lead1", "u_lead2"));
        seqApprove.setApproveMode("SEQ");
        pBr1.setChildNode(seqApprove);
        FlowTreeNode pBr2 = new FlowTreeNode();
        pBr2.setNodeCode("p_br2");
        pBr2.setNodeName("财务分支");
        pBr2.setType("PARALLEL_BRANCH");
        pBr2.setChildNode(approveNode("ap_fin", "财务初审", userRule("u_fin1")));
        parallelGroup.setBranches(List.of(pBr1, pBr2));
        defaultBranch.setChildNode(parallelGroup);

        condGroup.setBranches(List.of(highBranch, defaultBranch));

        FlowTreeNode cc = new FlowTreeNode();
        cc.setNodeCode("cc_archive");
        cc.setNodeName("归档抄送");
        cc.setType("CC");
        cc.setCcRules(List.of(starterRule()));

        FlowTreeNode end = new FlowTreeNode();
        end.setNodeCode("end_main");
        end.setNodeName("结束");
        end.setType("END");

        cc.setChildNode(end);
        condGroup.setChildNode(cc);
        root.setChildNode(condGroup);

        assertTrue(compiler.validate(root).isEmpty());

        CompiledFlow compiled = compiler.compile("expense_flow", "费用报销", "FINANCE", root);
        assertNotNull(compiled.defJson());
        assertEquals("expense_flow", compiled.defJson().getFlowCode());

        // 总监会签应映射为 nodeRatio = 100
        NodeJson dirNode = findNode(compiled, "ap_director");
        assertNotNull(dirNode);
        assertEquals("100", dirNode.getNodeRatio());
        assertEquals(FlowTreeCompiler.RULE_PREFIX + "ap_director", dirNode.getPermissionFlag());

        // PARALLEL_GROUP 应编译为 fork -> 各分支节点 -> join -> cc_archive，且 SEQ 模式保存在 nodeExtMap
        NodeJson fork = findNode(compiled, "pg_review_fork");
        NodeJson join = findNode(compiled, "pg_review_join");
        NodeJson seqNode = findNode(compiled, "ap_seq");
        assertNotNull(fork);
        assertNotNull(join);
        assertNotNull(seqNode);
        assertEquals(NodeType.PARALLEL.getKey(), fork.getNodeType());
        assertEquals(2, fork.getSkipList().size());
        assertEquals("pg_review_join", seqNode.getSkipList().get(0).getNextNodeCode());
        assertEquals("cc_archive", join.getSkipList().get(0).getNextNodeCode());
        assertEquals("SEQ", compiled.nodeExtMap().get("ap_seq").getApproveMode());

        // 默认分支的 higherConditions 应包含优先级更高的 highCond
        EdgeConditionMeta defMeta = compiled.edgeCondMap().values().stream()
                .filter(m -> Boolean.TRUE.equals(m.getIsDefault()))
                .findFirst()
                .orElseThrow();
        assertEquals(1, defMeta.getHigherConditions().size());
    }

    @Test
    void compileGraphShouldSortExclusiveGatewayEdgesAndValidateTopology() {
        FlowTreeNode graphRoot = new FlowTreeNode();
        graphRoot.setMode("GRAPH");

        GraphNode start = new GraphNode();
        start.setNodeCode("g_start");
        start.setNodeName("开始");
        start.setType("START");

        GraphNode gw = new GraphNode();
        gw.setNodeCode("g_gw");
        gw.setNodeName("排他网关");
        gw.setType("GATEWAY_EXCLUSIVE");

        GraphNode approve = new GraphNode();
        approve.setNodeCode("g_ap");
        approve.setNodeName("比例审批");
        approve.setType("APPROVE");
        approve.setApproveMode("RATIO");
        approve.setPassRatio(60);
        approve.setApproverRules(List.of(starterRule()));

        GraphNode end = new GraphNode();
        end.setNodeCode("g_end");
        end.setNodeName("结束");
        end.setType("END");

        GraphEdge e1 = edge("e1", "g_start", "g_gw", false, 1, null);
        // 故意先放默认边，再放高优条件边，验证编译器自动按非默认优先排序
        GraphEdge eDef = edge("e2", "g_gw", "g_end", true, 1, null);
        ConditionRule rule = new ConditionRule();
        rule.setField("days");
        rule.setOp("GTE");
        rule.setValue(3);
        ConditionGroup cg = new ConditionGroup();
        cg.setRules(List.of(rule));
        GraphEdge eCond = edge("e3", "g_gw", "g_ap", false, 1, cg);
        GraphEdge e4 = edge("e4", "g_ap", "g_end", false, 1, null);

        graphRoot.setGraphNodes(List.of(start, gw, approve, end));
        graphRoot.setGraphEdges(List.of(e1, eDef, eCond, e4));

        assertTrue(compiler.validate(graphRoot).isEmpty());

        CompiledFlow compiled = compiler.compile("leave_graph", "请假画布流", "HR", graphRoot);
        NodeJson gwNode = findNode(compiled, "g_gw");
        assertNotNull(gwNode);
        assertEquals(NodeType.SERIAL.getKey(), gwNode.getNodeType());
        assertEquals(2, gwNode.getSkipList().size());
        // 第一条出线应是非默认的 g_ap，第二条才是默认的 g_end
        assertEquals("g_ap", gwNode.getSkipList().get(0).getNextNodeCode());
        assertEquals("g_end", gwNode.getSkipList().get(1).getNextNodeCode());

        NodeJson apNode = findNode(compiled, "g_ap");
        assertEquals("60", apNode.getNodeRatio());
        assertEquals(1, compiled.edgeCondMap().get("g_gw_e2").getHigherConditions().size());
    }

    @Test
    void validateGraphShouldRejectCyclesAndInvalidStartEndEdges() {
        FlowTreeNode graphRoot = new FlowTreeNode();
        graphRoot.setMode("GRAPH");

        GraphNode start = new GraphNode();
        start.setNodeCode("g_start");
        start.setNodeName("开始");
        start.setType("START");

        GraphNode ap1 = new GraphNode();
        ap1.setNodeCode("g_ap1");
        ap1.setNodeName("审批1");
        ap1.setType("APPROVE");
        ap1.setApproverRules(List.of(starterRule()));

        GraphNode end = new GraphNode();
        end.setNodeCode("g_end");
        end.setNodeName("结束");
        end.setType("END");

        graphRoot.setGraphNodes(List.of(start, ap1, end));
        graphRoot.setGraphEdges(List.of(
                edge("e1", "g_start", "g_ap1", false, 1, null),
                edge("e2", "g_ap1", "g_start", false, 1, null),
                edge("e3", "g_ap1", "g_end", false, 1, null),
                edge("e4", "g_end", "g_ap1", false, 1, null)
        ));

        List<ValidationError> errors = compiler.validate(graphRoot);
        assertTrue(errors.stream().anyMatch(e -> e.message().contains("闭环")));
        assertTrue(errors.stream().anyMatch(e -> e.message().contains("开始节点") && e.message().contains("连入")));
        assertTrue(errors.stream().anyMatch(e -> e.message().contains("结束节点") && e.message().contains("连出")));
    }

    private static NodeJson findNode(CompiledFlow flow, String code) {
        return flow.defJson().getNodeList().stream()
                .filter(n -> code.equals(n.getNodeCode()))
                .findFirst()
                .orElse(null);
    }

    private static FlowTreeNode startNode(String code) {
        FlowTreeNode n = new FlowTreeNode();
        n.setNodeCode(code);
        n.setNodeName("发起人");
        n.setType("START");
        return n;
    }

    private static FlowTreeNode approveNode(String code, String name, ApproverRuleItem rule) {
        FlowTreeNode n = new FlowTreeNode();
        n.setNodeCode(code);
        n.setNodeName(name);
        n.setType("APPROVE");
        n.setApproverRules(List.of(rule));
        return n;
    }

    private static ApproverRuleItem userRule(String... userIds) {
        ApproverRuleItem r = new ApproverRuleItem();
        r.setType("USER");
        r.setUserIds(List.of(userIds));
        return r;
    }

    private static ApproverRuleItem starterRule() {
        ApproverRuleItem r = new ApproverRuleItem();
        r.setType("STARTER");
        return r;
    }

    private static GraphEdge edge(String id, String src, String dst, boolean isDef, int prio, ConditionGroup cond) {
        GraphEdge e = new GraphEdge();
        e.setId(id);
        e.setSource(src);
        e.setTarget(dst);
        e.setIsDefault(isDef);
        e.setPriority(prio);
        e.setCondition(cond);
        return e;
    }
}
