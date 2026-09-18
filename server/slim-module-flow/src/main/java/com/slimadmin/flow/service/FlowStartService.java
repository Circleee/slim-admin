package com.slimadmin.flow.service;

import cn.dev33.satoken.stp.StpUtil;
import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.flow.domain.FaFlowDefExtEntity;
import com.slimadmin.flow.domain.FaFlowInstanceExtEntity;
import com.slimadmin.flow.engine.FaApproverResolver;
import com.slimadmin.flow.engine.FaConditionEvaluator;
import com.slimadmin.flow.engine.FaFlowExtHelper;
import com.slimadmin.flow.mapper.FaFlowInstanceExtMapper;
import com.slimadmin.flow.model.FlowTreeModels.FlowTreeNode;
import com.slimadmin.flow.model.FlowTreeModels.GraphEdge;
import com.slimadmin.flow.model.FlowTreeModels.GraphNode;
import com.slimadmin.flow.model.FlowTreeModels.NodeExtConfig;
import com.slimadmin.flow.service.FaFlowRuntimeService.FlowStartRequest;
import com.slimadmin.flow.service.FaFlowRuntimeService.FlowStartResult;
import com.slimadmin.flow.service.FaFlowRuntimeService.PreviewNextRequest;
import com.slimadmin.flow.service.FaFlowRuntimeService.PreviewNextResult;
import com.slimadmin.framework.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.dromara.warm.flow.core.dto.FlowParams;
import org.dromara.warm.flow.core.entity.Definition;
import org.dromara.warm.flow.core.entity.Instance;
import org.dromara.warm.flow.core.entity.Task;
import org.dromara.warm.flow.core.enums.ActivityStatus;
import org.dromara.warm.flow.core.enums.NodeType;
import org.dromara.warm.flow.core.enums.SkipType;
import org.dromara.warm.flow.core.service.DefService;
import org.dromara.warm.flow.core.service.InsService;
import org.dromara.warm.flow.core.service.TaskService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 流程发起与下一节点预判服务
 */
@ConditionalOnProperty(prefix = "warm-flow", name = "enabled", havingValue = "true")
@Service
@RequiredArgsConstructor
public class FlowStartService {

    private final DefService defService;
    private final InsService insService;
    private final TaskService taskService;
    private final FaFlowInstanceExtMapper instanceExtMapper;
    private final SysUserMapper sysUserMapper;
    private final FaFlowExtHelper extHelper;
    private final FaApproverResolver approverResolver;
    private final FaConditionEvaluator conditionEvaluator;
    private final FlowRuntimeSupport support;

    public PreviewNextResult previewNext(PreviewNextRequest req) {
        String userId = StpUtil.getLoginIdAsString();
        SysUserEntity currentUser = sysUserMapper.selectById(userId);
        Long defId;
        String fromNodeCode;
        String starterId = userId;
        String starterOrgId = currentUser == null ? "" : support.safe(currentUser.getOrgId());
        String prevOrgId = starterOrgId;
        Map<String, Object> vars = new LinkedHashMap<>(req.variables() == null ? Map.of() : req.variables());

        if (req.taskId() != null) {
            Task task = taskService.getById(req.taskId());
            if (task == null) throw new BusinessException(404, "待办任务不存在");
            defId = task.getDefinitionId();
            fromNodeCode = task.getNodeCode();
            FaFlowInstanceExtEntity insExt = support.getInsExt(task.getInstanceId());
            if (insExt != null) {
                starterId = insExt.getStarterId();
                starterOrgId = insExt.getStarterOrgId();
            }
            Instance ins = insService.getById(task.getInstanceId());
            if (ins != null) {
                Map<String, Object> merged = new LinkedHashMap<>(extHelper.parseJsonMap(ins.getVariable()));
                merged.putAll(vars);
                vars = merged;
            }
        } else {
            Definition pub = defService.getPublishByFlowCode(req.flowCode());
            if (pub == null) throw new BusinessException(404, "流程未发布或不存在：" + req.flowCode());
            defId = pub.getId();
            fromNodeCode = "start";
        }

        FaFlowDefExtEntity ext = extHelper.getByDefId(defId);
        FlowTreeNode tree = extHelper.parseUiTree(ext);
        Map<String, NodeExtConfig> nodeExtMap = extHelper.parseNodeExtMap(ext);
        FlowTreeNode nextNode = findNextPreviewNode(tree, fromNodeCode, vars);
        if (nextNode == null || "END".equals(nextNode.getType())) {
            return new PreviewNextResult("end", "流程结束", "END", "OR", "AUTO", List.of());
        }
        NodeExtConfig nextExt = nodeExtMap.get(nextNode.getNodeCode());
        List<String> candidateIds = nextExt == null ? List.of()
                : approverResolver.resolveRules(nextExt.getApproverRules(),
                new FaApproverResolver.ResolveContext(starterId, starterOrgId, prevOrgId, vars, List.of()));
        return new PreviewNextResult(
                nextNode.getNodeCode(),
                nextNode.getNodeName(),
                nextNode.getType(),
                nextExt == null ? "OR" : support.safe(nextExt.getApproveMode()),
                nextExt == null ? "AUTO" : support.safe(nextExt.getSelectMode()),
                support.toUserBriefs(candidateIds)
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public FlowStartResult start(FlowStartRequest req) {
        if (req.flowCode() == null || req.flowCode().isBlank()) {
            throw new BusinessException(400, "流程编码不能为空");
        }
        Definition pubDef = defService.getPublishByFlowCode(req.flowCode().trim());
        if (pubDef == null) {
            throw new BusinessException(400, "流程未发布或不存在：" + req.flowCode());
        }
        if (Objects.equals(pubDef.getActivityStatus(), ActivityStatus.SUSPENDED.getKey())) {
            throw new BusinessException(400, "该流程已停用挂起，暂不可发起");
        }
        FaFlowDefExtEntity defExt = extHelper.getByDefId(pubDef.getId());
        if (defExt == null) {
            throw new BusinessException(400, "流程扩展配置缺失");
        }

        String starterId = StpUtil.getLoginIdAsString();
        SysUserEntity starter = sysUserMapper.selectById(starterId);
        String starterName = starter != null ? support.safe(starter.getRealName(), starter.getUsername()) : starterId;
        String starterOrgId = starter != null ? support.safe(starter.getOrgId()) : "";
        String starterOrgName = starter != null ? support.safe(starter.getOrgName()) : "";

        String bizType = support.nonBlank(req.bizType(), support.nonBlank(defExt.getBizType(), "SUMMARY"));
        String bizKey = support.nonBlank(req.bizKey(), "BIZ" + System.currentTimeMillis());
        String bizRef = support.nonBlank(req.bizRef(), support.safe(defExt.getBizRef()));
        String title = support.nonBlank(req.title(), renderTitle(defExt.getTitleTmpl(), starterName, defExt.getFlowName(), starterOrgName));

        Map<String, Object> vars = new LinkedHashMap<>();
        if (req.variables() != null) vars.putAll(req.variables());
        vars.put(FaFlowExtHelper.VAR_DEF_ID, pubDef.getId());
        vars.put(FaFlowExtHelper.VAR_STARTER_ID, starterId);
        vars.put(FaFlowExtHelper.VAR_STARTER_ORG_ID, starterOrgId);
        vars.put(FaFlowExtHelper.VAR_PREV_ORG_ID, starterOrgId);
        if (req.selectedNextAssignees() != null && !req.selectedNextAssignees().isEmpty()) {
            vars.put(FaFlowExtHelper.VAR_SELECTED_PREFIX + "next", req.selectedNextAssignees());
        }

        FlowParams startParams = FlowParams.build()
                .flowCode(pubDef.getFlowCode())
                .handler(starterId)
                .message(support.nonBlank(req.comment(), "发起审批申请"))
                .variable(vars);

        Instance ins = insService.start(bizKey, startParams);
        List<Task> initTasks = taskService.getByInsId(ins.getId());
        for (Task t : initTasks) {
            if (NodeType.isStart(t.getNodeType())) {
                FlowParams passStart = FlowParams.build()
                        .handler(starterId)
                        .ignore(true)
                        .skipType(SkipType.PASS.getKey())
                        .message(support.nonBlank(req.comment(), "发起审批申请"))
                        .variable(vars);
                ins = taskService.skip(t.getId(), passStart);
            }
        }

        String instanceNo = "FL" + LocalDateTime.now().format(FlowRuntimeSupport.NO_FMT) + ThreadLocalRandom.current().nextInt(100, 999);
        FaFlowInstanceExtEntity insExt = new FaFlowInstanceExtEntity();
        insExt.setInstanceId(ins.getId());
        insExt.setInstanceNo(instanceNo);
        insExt.setDefId(pubDef.getId());
        insExt.setFlowCode(defExt.getFlowCode());
        insExt.setFlowName(defExt.getFlowName());
        insExt.setTitle(title);
        insExt.setBizType(bizType);
        insExt.setBizKey(bizKey);
        insExt.setBizRef(bizRef);
        insExt.setBizSummary(extHelper.toJson(req.bizSummary() == null ? Map.of() : req.bizSummary()));
        insExt.setAttachmentsJson(extHelper.toJson(req.attachments() == null ? List.of() : req.attachments()));
        insExt.setStarterId(starterId);
        insExt.setStarterName(starterName);
        insExt.setStarterOrgId(starterOrgId);
        insExt.setStarterOrgName(starterOrgName);
        insExt.setBizStatus("RUNNING");
        insExt.setStartTime(LocalDateTime.now());
        instanceExtMapper.insert(insExt);

        support.advanceAutoNodes(insExt, defExt, vars, starterId);
        support.syncFinalStatusAndNotify(insExt, starterId, starterName, "START", support.nonBlank(req.comment(), "发起审批"), vars);

        List<Task> activeTasks = taskService.getByInsId(ins.getId());
        return new FlowStartResult(
                ins.getId(),
                instanceNo,
                title,
                insExt.getBizStatus(),
                activeTasks.stream().map(Task::getNodeName).distinct().toList()
        );
    }

    private FlowTreeNode findNextPreviewNode(FlowTreeNode root, String fromNodeCode, Map<String, Object> vars) {
        if (root == null) return null;
        if ("GRAPH".equalsIgnoreCase(root.getMode())) {
            return findNextPreviewInGraph(root, fromNodeCode, vars);
        }
        FlowTreeNode target = findNodeInTree(root, fromNodeCode);
        if (target == null) return null;
        return resolveNextActionable(target.getChildNode(), vars);
    }

    private FlowTreeNode findNextPreviewInGraph(FlowTreeNode root, String fromNodeCode, Map<String, Object> vars) {
        List<GraphNode> nodes = root.getGraphNodes() == null ? List.of() : root.getGraphNodes();
        List<GraphEdge> edges = root.getGraphEdges() == null ? List.of() : root.getGraphEdges();
        Map<String, GraphNode> nodeMap = new HashMap<>();
        for (GraphNode n : nodes) nodeMap.put(n.getNodeCode(), n);
        Map<String, List<GraphEdge>> outMap = new HashMap<>();
        for (GraphEdge e : edges) outMap.computeIfAbsent(e.getSource(), k -> new ArrayList<>()).add(e);

        String cur = fromNodeCode;
        Set<String> visited = new HashSet<>();
        for (int guard = 0; guard < 20 && cur != null && visited.add(cur); guard++) {
            List<GraphEdge> outs = new ArrayList<>(outMap.getOrDefault(cur, List.of()));
            if (outs.isEmpty()) return null;
            GraphNode curNode = nodeMap.get(cur);
            GraphEdge chosen = outs.get(0);
            if (curNode != null && "GATEWAY_EXCLUSIVE".equals(curNode.getType())) {
                outs.sort(Comparator
                        .comparing((GraphEdge e) -> Boolean.TRUE.equals(e.getIsDefault()) ? 1 : 0)
                        .thenComparingInt(e -> e.getPriority() == null ? 99 : e.getPriority()));
                chosen = null;
                for (GraphEdge e : outs) {
                    if (Boolean.TRUE.equals(e.getIsDefault()) || conditionEvaluator.evaluateGroup(e.getCondition(), vars)) {
                        chosen = e;
                        break;
                    }
                }
            }
            if (chosen == null) return null;
            GraphNode next = nodeMap.get(chosen.getTarget());
            if (next == null) return null;
            if ("APPROVE".equals(next.getType()) || "END".equals(next.getType())) {
                FlowTreeNode proxy = new FlowTreeNode();
                proxy.setNodeCode(next.getNodeCode());
                proxy.setNodeName(next.getNodeName());
                proxy.setType(next.getType());
                return proxy;
            }
            cur = next.getNodeCode();
        }
        return null;
    }

    private FlowTreeNode findNodeInTree(FlowTreeNode node, String code) {
        if (node == null) return null;
        if (Objects.equals(node.getNodeCode(), code)) return node;
        if (node.getBranches() != null) {
            for (FlowTreeNode br : node.getBranches()) {
                FlowTreeNode found = findNodeInTree(br.getChildNode(), code);
                if (found != null) return found;
            }
        }
        return findNodeInTree(node.getChildNode(), code);
    }

    private FlowTreeNode resolveNextActionable(FlowTreeNode node, Map<String, Object> vars) {
        FlowTreeNode cur = node;
        while (cur != null) {
            String type = support.safe(cur.getType());
            if ("APPROVE".equals(type) || "END".equals(type)) return cur;
            if ("CC".equals(type)) {
                cur = cur.getChildNode();
                continue;
            }
            if ("CONDITION_GROUP".equals(type)) {
                List<FlowTreeNode> branches = new ArrayList<>(cur.getBranches() == null ? List.of() : cur.getBranches());
                branches.sort(Comparator
                        .comparing((FlowTreeNode b) -> Boolean.TRUE.equals(b.getIsDefault()) ? 1 : 0)
                        .thenComparingInt(b -> b.getPriority() == null ? 99 : b.getPriority()));
                FlowTreeNode matchedBranch = null;
                for (FlowTreeNode br : branches) {
                    if (Boolean.TRUE.equals(br.getIsDefault()) || conditionEvaluator.evaluateGroup(br.getCondition(), vars)) {
                        matchedBranch = br;
                        break;
                    }
                }
                if (matchedBranch != null && matchedBranch.getChildNode() != null) {
                    FlowTreeNode inBranch = resolveNextActionable(matchedBranch.getChildNode(), vars);
                    if (inBranch != null && !"END".equals(inBranch.getType())) return inBranch;
                }
                cur = cur.getChildNode();
                continue;
            }
            if ("PARALLEL_GROUP".equals(type)) {
                if (cur.getBranches() != null && !cur.getBranches().isEmpty()) {
                    FlowTreeNode first = resolveNextActionable(cur.getBranches().get(0).getChildNode(), vars);
                    if (first != null) return first;
                }
                cur = cur.getChildNode();
                continue;
            }
            cur = cur.getChildNode();
        }
        return null;
    }

    private String renderTitle(String tmpl, String starterName, String flowName, String orgName) {
        String base = (tmpl == null || tmpl.isBlank()) ? "{starterName}发起的{flowName}" : tmpl;
        return base.replace("{starterName}", starterName)
                .replace("{flowName}", flowName)
                .replace("{orgName}", orgName);
    }
}
