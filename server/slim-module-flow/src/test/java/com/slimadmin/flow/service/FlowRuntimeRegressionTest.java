package com.slimadmin.flow.service;

import cn.dev33.satoken.stp.StpUtil;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.flow.domain.SlimFlowInstanceExtEntity;
import com.slimadmin.flow.engine.FlowTreeCompiler;
import com.slimadmin.flow.engine.SlimApproverResolver;
import com.slimadmin.flow.engine.SlimConditionEvaluator;
import com.slimadmin.flow.engine.SlimFlowExtHelper;
import com.slimadmin.flow.engine.SlimFlowNotifier;
import com.slimadmin.flow.engine.SlimHandlerStrategy;
import com.slimadmin.flow.mapper.SlimFlowInstanceExtMapper;
import com.slimadmin.flow.model.FlowTreeModels.ConditionGroup;
import com.slimadmin.flow.model.FlowTreeModels.ConditionRule;
import com.slimadmin.flow.model.FlowTreeModels.FlowTreeNode;
import com.slimadmin.flow.model.FlowTreeModels.GraphEdge;
import com.slimadmin.flow.model.FlowTreeModels.GraphNode;
import com.slimadmin.flow.model.FlowTreeModels.NodeExtConfig;
import com.slimadmin.flow.service.SlimFlowRuntimeService.FlowActionRequest;
import com.slimadmin.flow.service.SlimFlowRuntimeService.PreviewNextRequest;
import com.slimadmin.framework.exception.BusinessException;
import org.dromara.warm.flow.core.dto.FlowParams;
import org.dromara.warm.flow.core.entity.HisTask;
import org.dromara.warm.flow.core.entity.Instance;
import org.dromara.warm.flow.core.entity.Task;
import org.dromara.warm.flow.core.enums.NodeType;
import org.dromara.warm.flow.core.enums.SkipType;
import org.dromara.warm.flow.core.service.HisTaskService;
import org.dromara.warm.flow.core.service.InsService;
import org.dromara.warm.flow.core.service.TaskService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FlowRuntimeRegressionTest {
    private final MockedStatic<StpUtil> session = mockStatic(StpUtil.class);
    private final TaskService tasks = mock(TaskService.class);
    private final HisTaskService history = mock(HisTaskService.class);
    private final SlimFlowExtHelper helper = mock(SlimFlowExtHelper.class);
    private final FlowRuntimeSupport support = spy(new FlowRuntimeSupport(null, tasks, history, null,
            null, null, helper, mock(SlimApproverResolver.class), null));
    private final FlowQueryService query = new FlowQueryService(null, tasks, history, null, null, null,
            null, null, helper, null, support);
    private final FlowTaskActionService actions = new FlowTaskActionService(tasks, null, null,
            null, mock(SlimFlowInstanceExtMapper.class), null, helper, null, mock(SlimFlowNotifier.class), support, mock(FlowQueryService.class));
    private final SlimFlowInstanceExtEntity instance = new SlimFlowInstanceExtEntity();

    FlowRuntimeRegressionTest() {
        session.when(StpUtil::getLoginIdAsString).thenReturn("user");
        instance.setInstanceId(1L);
        instance.setStarterId("user");
        instance.setBizStatus("RUNNING");
        doReturn(instance).when(support).getInsExt(1L);
        doReturn(List.of("user")).when(support).getTaskAssigneeIds(anyLong());
    }

    @AfterEach
    void close() {
        session.close();
    }

    private Task task(long id, String code) {
        Task task = mock(Task.class);
        when(task.getId()).thenReturn(id);
        when(task.getNodeCode()).thenReturn(code);
        return task;
    }

    private FlowTreeNode node(String code, String type, FlowTreeNode child) {
        FlowTreeNode node = new FlowTreeNode();
        node.setNodeCode(code);
        node.setType(type);
        node.setChildNode(child);
        return node;
    }

    @Test
    void agreeRequiresActiveSelectionOnlyOnTheRoutedSuccessorOfTheExactTask() {
        InsService engine = mock(InsService.class);
        SysUserMapper users = mock(SysUserMapper.class);
        SlimApproverResolver resolver = mock(SlimApproverResolver.class);
        FlowStartService start = new FlowStartService(null, engine, tasks, null, users, helper,
                resolver, new SlimConditionEvaluator(), support, new FlowTreeCompiler());
        FlowTaskActionService service = new FlowTaskActionService(tasks, start, null,
                null, null, users, helper, resolver, null, support, mock(FlowQueryService.class));
        instance.setDefId(9L);
        Task current = task(102L, "second");
        when(current.getInstanceId()).thenReturn(1L);
        when(tasks.getById(102L)).thenReturn(current);
        Instance running = mock(Instance.class);
        when(engine.getById(1L)).thenReturn(running);
        when(running.getVariable()).thenReturn("stored");
        when(helper.parseJsonMap("stored")).thenReturn(Map.of("manual", true, "_faSelected_other", List.of("old")));
        doNothing().when(support).syncFinalStatusAndNotify(any(), any(), any(), any(), any(), any());
        when(resolver.filterActiveUserIds(List.of("valid"))).thenReturn(List.of("valid"));

        FlowTreeNode gate = node("route", "CONDITION_GROUP", null);
        FlowTreeNode fallback = node("default", "CONDITION_BRANCH", node("auto", "APPROVE", null));
        fallback.setIsDefault(true);
        FlowTreeNode matched = node("match", "CONDITION_BRANCH", node("cc", "CC", node("chosen", "APPROVE", null)));
        ConditionRule rule = new ConditionRule();
        rule.setField("manual");
        rule.setValue(true);
        ConditionGroup condition = new ConditionGroup();
        condition.setRules(List.of(rule));
        matched.setCondition(condition);
        gate.setBranches(List.of(fallback, matched));
        FlowTreeNode parallel = node("parallel", "PARALLEL_GROUP", null);
        parallel.setBranches(List.of(node("left", "PARALLEL_BRANCH", node("first", "APPROVE", null)),
                node("right", "PARALLEL_BRANCH", node("second", "APPROVE", gate))));
        when(helper.parseUiTree(null)).thenReturn(node("start", "START", parallel));
        NodeExtConfig manual = new NodeExtConfig();
        manual.setNodeCode("chosen");
        manual.setSelectMode("PRE_SELECT");
        when(helper.parseNodeExtMap(null)).thenReturn(Map.of("chosen", manual));
        assertThrows(BusinessException.class, () -> start.previewNext(new PreviewNextRequest(null, 2L, 102L, null)));
        assertEquals("chosen", start.previewNext(new PreviewNextRequest(null, 1L, 102L, null)).nextNodeCode());
        assertEquals("auto", start.previewNext(new PreviewNextRequest(null, 1L, 102L, Map.of("manual", false))).nextNodeCode());
        assertThrows(BusinessException.class, () -> service.executeAction(
                new FlowActionRequest(102L, "AGREE", "", null, null, null, Map.of("_faSelected_chosen", List.of("valid")))));
        assertThrows(BusinessException.class, () -> service.executeAction(
                new FlowActionRequest(102L, "AGREE", "", null, null, List.of("disabled"), null)));
        verify(tasks, never()).skip(anyLong(), any());
        List<Map<String, Object>> transitions = new ArrayList<>();
        when(tasks.skip(eq(102L), any(FlowParams.class))).thenAnswer(call -> {
            transitions.add(new HashMap<>(call.getArgument(1, FlowParams.class).getVariable()));
            return running;
        });
        service.executeAction(new FlowActionRequest(102L, "AGREE", "", null, null, List.of("valid"), null));
        assertEquals(List.of("valid"), transitions.get(0).get("_faSelected_chosen"));
        assertFalse(transitions.get(0).containsKey("_faSelected_other"));
        verify(engine).removeVariables(1L, "_faSelected_chosen");
        service.executeAction(new FlowActionRequest(102L, "AGREE", "", null, null, List.of("old"), Map.of("manual", false)));
        assertFalse(transitions.get(1).keySet().stream().anyMatch(key -> key.startsWith("_faSelected_")));
    }

    @Test
    void graphForkFindsManualBranchAfterAutoBranchWithoutOverridingIt() {
        FlowStartService start = new FlowStartService(null, null, tasks, null, null, helper,
                null, new SlimConditionEvaluator(), support, new FlowTreeCompiler());
        FlowTreeNode graph = new FlowTreeNode();
        graph.setMode("GRAPH");
        for (String code : List.of("current", "fork", "auto", "manual")) {
            GraphNode node = new GraphNode();
            node.setNodeCode(code);
            node.setType("fork".equals(code) ? "GATEWAY_PARALLEL" : "APPROVE");
            if ("manual".equals(code)) node.setSelectMode("PRE_SELECT");
            graph.getGraphNodes().add(node);
            if (!"current".equals(code)) {
                GraphEdge edge = new GraphEdge();
                edge.setSource("fork".equals(code) ? "current" : "fork");
                edge.setTarget(code);
                graph.getGraphEdges().add(edge);
            }
        }
        when(helper.parseUiTree(null)).thenReturn(graph);
        Map<String, Object> vars = new HashMap<>();
        NodeExtConfig next = start.findNextPreviewNode(null, "current", vars, Map.of());
        assertEquals("manual", next.getNodeCode());
        start.bindSelection(next, vars, List.of("user"));
        assertEquals(Map.of("_faSelected_manual", List.of("user")), vars);
    }

    @Test
    void parallelTasksAreMatchedByIdAndAssignee() {
        Task first = task(101L, "first");
        Task second = task(102L, "second");
        when(tasks.getByInsId(1L)).thenReturn(List.of(first, second));
        assertEquals(101L, query.getInstanceDetail(1L).myActiveTask().taskId());
        assertEquals(102L, query.getInstanceDetail(1L, 102L).myActiveTask().taskId());
        doReturn(List.of("someone")).when(support).getTaskAssigneeIds(102L);
        assertThrows(BusinessException.class, () -> query.getInstanceDetail(1L, 102L));
        assertThrows(BusinessException.class, () -> query.getInstanceDetail(1L, 103L));
    }

    @Test
    void manualSelectionIsClearedAfterOneTransition() {
        InsService engine = mock(InsService.class);
        FlowStartService start = new FlowStartService(null, engine, tasks, null, null, helper, null, null, support, new FlowTreeCompiler());
        FlowTreeNode root = new FlowTreeNode();
        root.setType("START");
        root.setNodeCode("start");
        FlowTreeNode first = new FlowTreeNode();
        first.setType("APPROVE");
        first.setNodeCode("A");
        root.setChildNode(first);
        when(helper.parseUiTree(null)).thenReturn(root);
        Map<String, Object> vars = new HashMap<>();
        String key = start.bindSelection(null, "start", vars, List.of("chosen"));
        assertEquals(Map.of("_faSelected_A", List.of("chosen")), vars);
        start.clearSelection(1L, vars, key);
        verify(engine).removeVariables(1L, "_faSelected_A");
        assertTrue(vars.isEmpty());
    }

    @Test
    void legacySelectionDoesNotOverrideAnotherNode() {
        SlimApproverResolver resolver = mock(SlimApproverResolver.class);
        when(helper.extractDefId(any())).thenReturn(1L);
        when(helper.parseNodeExtMap(any())).thenReturn(Map.of("A", new NodeExtConfig(), "B", new NodeExtConfig()));
        when(resolver.resolveForApproveNode(any(), any())).thenAnswer(call ->
                call.getArgument(1, SlimApproverResolver.ResolveContext.class).selectedUserIds());
        SlimHandlerStrategy strategy = new SlimHandlerStrategy(helper, resolver);
        Map<String, Object> variables = Map.of("_faSelected_A", List.of("chosen"), "_faSelected_next", List.of("legacy"));
        assertEquals(List.of("chosen"), strategy.preEval("slim_rule:A", variables));
        assertEquals(List.of(), strategy.preEval("slim_rule:B", variables));
    }

    @Test
    void takesBackOnlyTheNextUnprocessedTask() {
        HisTask previous = mock(HisTask.class);
        when(previous.getId()).thenReturn(10L);
        when(previous.getNodeCode()).thenReturn("A");
        when(previous.getApprover()).thenReturn("user");
        when(previous.getSkipType()).thenReturn(SkipType.PASS.getKey());
        when(previous.getTargetNodeCode()).thenReturn("B");
        when(history.getByInsId(1L)).thenReturn(new ArrayList<>(List.of(previous)));
        Task next = task(102L, "B");
        when(tasks.getByInsId(1L)).thenReturn(List.of(next));
        actions.withdraw(1L, "");
        verify(tasks).taskBack(eq(102L), any(FlowParams.class));
        verify(tasks, never()).revoke(anyLong(), any());
        assertEquals("RUNNING", instance.getBizStatus());
        when(previous.getSkipType()).thenReturn(SkipType.REJECT.getKey());
        assertThrows(BusinessException.class, () -> actions.withdraw(1L, ""));
        when(previous.getSkipType()).thenReturn(SkipType.PASS.getKey());
        Task parallel = task(103L, "C");
        when(tasks.getByInsId(1L)).thenReturn(List.of(next, parallel));
        assertThrows(BusinessException.class, () -> actions.withdraw(1L, ""));
        when(tasks.getByInsId(1L)).thenReturn(List.of(next));
        when(previous.getTargetNodeCode()).thenReturn("C");
        assertThrows(BusinessException.class, () -> actions.withdraw(1L, ""));
    }

    @Test
    void starterCancellationStillTerminatesWholeInstance() {
        HisTask start = mock(HisTask.class);
        when(start.getNodeType()).thenReturn(NodeType.START.getKey());
        when(history.getByInsId(1L)).thenReturn(List.of(start));
        actions.cancel(1L, "");
        verify(tasks).terminationByInsId(eq(1L), any());
        assertEquals("CANCELED", instance.getBizStatus());
    }
}
