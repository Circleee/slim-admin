package com.slimadmin.flow.service;

import cn.dev33.satoken.stp.StpUtil;
import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.flow.domain.SlimFlowDefExtEntity;
import com.slimadmin.flow.domain.SlimFlowInstanceExtEntity;
import com.slimadmin.flow.engine.FlowTreeCompiler;
import com.slimadmin.flow.engine.SlimApproverResolver;
import com.slimadmin.flow.engine.SlimConditionEvaluator;
import com.slimadmin.flow.engine.SlimFlowExtHelper;
import com.slimadmin.flow.mapper.SlimFlowInstanceExtMapper;
import com.slimadmin.flow.model.FlowTreeModels.FlowTreeNode;
import com.slimadmin.flow.model.FlowTreeModels.FlowVarSchema;
import com.slimadmin.flow.model.FlowTreeModels.NodeExtConfig;
import com.slimadmin.flow.service.SlimFlowRuntimeService.FlowStartRequest;
import com.slimadmin.flow.service.SlimFlowRuntimeService.FlowStartResult;
import com.slimadmin.flow.service.SlimFlowRuntimeService.PreviewNextRequest;
import com.slimadmin.flow.service.SlimFlowRuntimeService.PreviewNextResult;
import com.slimadmin.framework.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.dromara.warm.flow.core.dto.FlowParams;
import org.dromara.warm.flow.core.dto.NodeJson;
import org.dromara.warm.flow.core.dto.SkipJson;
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

import java.math.BigDecimal;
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
    private final SlimFlowInstanceExtMapper instanceExtMapper;
    private final SysUserMapper sysUserMapper;
    private final SlimFlowExtHelper extHelper;
    private final SlimApproverResolver approverResolver;
    private final SlimConditionEvaluator conditionEvaluator;
    private final FlowRuntimeSupport support;
    private final FlowTreeCompiler compiler;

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
            if ((req.instanceId() != null && !req.instanceId().equals(task.getInstanceId()))
                    || !support.getTaskAssigneeIds(task.getId()).contains(userId)) {
                throw new BusinessException(409, "该待办已失效，请刷新列表");
            }
            fromNodeCode = task.getNodeCode();
            SlimFlowInstanceExtEntity insExt = support.getInsExt(task.getInstanceId());
            if (insExt == null || !"RUNNING".equals(insExt.getBizStatus())) {
                throw new BusinessException(409, "该待办已失效，请刷新列表");
            }
            defId = insExt.getDefId();
            starterId = insExt.getStarterId();
            starterOrgId = insExt.getStarterOrgId();
            vars = taskVariables(insExt, prevOrgId, req.variables());
        } else {
            Definition pub = defService.getPublishByFlowCode(req.flowCode());
            if (pub == null) throw new BusinessException(404, "流程未发布或不存在：" + req.flowCode());
            defId = pub.getId();
            fromNodeCode = "start";
        }

        SlimFlowDefExtEntity ext = extHelper.getByDefId(defId);
        if (req.taskId() == null) {
            validateAndNormalizeVariables(extHelper.parseVarSchema(ext), vars);
        }
        NodeExtConfig nextExt = findNextPreviewNode(ext, fromNodeCode, vars, extHelper.parseNodeExtMap(ext));
        if (nextExt == null) {
            return new PreviewNextResult("end", "流程结束", "END", "OR", "AUTO", List.of());
        }
        List<String> candidateIds = approverResolver.resolveRules(nextExt.getApproverRules(),
                new SlimApproverResolver.ResolveContext(starterId, starterOrgId, prevOrgId, vars, List.of()));
        return new PreviewNextResult(
                nextExt.getNodeCode(),
                nextExt.getNodeName(),
                "APPROVE",
                support.safe(nextExt.getApproveMode(), "OR"),
                support.safe(nextExt.getSelectMode(), "AUTO"),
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
        SlimFlowDefExtEntity defExt = extHelper.getByDefId(pubDef.getId());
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
        validateAndNormalizeVariables(extHelper.parseVarSchema(defExt), vars);
        vars.put(SlimFlowExtHelper.VAR_DEF_ID, pubDef.getId());
        vars.put(SlimFlowExtHelper.VAR_STARTER_ID, starterId);
        vars.put(SlimFlowExtHelper.VAR_STARTER_ORG_ID, starterOrgId);
        vars.put(SlimFlowExtHelper.VAR_PREV_ORG_ID, starterOrgId);
        vars.keySet().removeIf(key -> key.startsWith(SlimFlowExtHelper.VAR_SELECTED_PREFIX));
        String selection = bindSelection(defExt, "start", vars, req.selectedNextAssignees());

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
        SlimFlowInstanceExtEntity insExt = new SlimFlowInstanceExtEntity();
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
        clearSelection(ins.getId(), vars, selection);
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

    /**
     * 按流程变量定义统一校验必填项与基本类型（发起预演与正式发起共用）
     */
    public static void validateAndNormalizeVariables(List<FlowVarSchema> schemas, Map<String, Object> vars) {
        if (schemas == null || schemas.isEmpty()) {
            return;
        }
        for (FlowVarSchema schema : schemas) {
            if (schema == null || schema.getKey() == null || schema.getKey().isBlank()) {
                continue;
            }
            String key = schema.getKey().trim();
            String label = (schema.getLabel() == null || schema.getLabel().isBlank()) ? key : schema.getLabel().trim();
            boolean required = !Boolean.FALSE.equals(schema.getRequired());
            Object raw = vars.get(key);
            boolean empty = raw == null || (raw instanceof String s && s.isBlank());
            if (empty) {
                if (required) {
                    throw new BusinessException(400, "请填写必填项：" + label);
                }
                vars.remove(key);
                continue;
            }
            String type = schema.getType() == null ? "text" : schema.getType().trim().toLowerCase(Locale.ROOT);
            switch (type) {
                case "number" -> {
                    if (raw instanceof Number num) {
                        double d = num.doubleValue();
                        if (!Double.isFinite(d)) {
                            throw new BusinessException(400, "「" + label + "」必须为有效数字");
                        }
                    } else {
                        String text = String.valueOf(raw).trim();
                        try {
                            BigDecimal parsed = new BigDecimal(text);
                            vars.put(key, parsed);
                        } catch (NumberFormatException ex) {
                            throw new BusinessException(400, "「" + label + "」必须为有效数字");
                        }
                    }
                }
                case "boolean" -> {
                    if (!(raw instanceof Boolean)) {
                        String text = String.valueOf(raw).trim().toLowerCase(Locale.ROOT);
                        if ("true".equals(text) || "false".equals(text)) {
                            vars.put(key, Boolean.parseBoolean(text));
                        } else {
                            throw new BusinessException(400, "「" + label + "」必须为布尔值");
                        }
                    }
                }
                default -> {
                    if (raw instanceof String s) {
                        vars.put(key, s.trim());
                    }
                }
            }
        }
    }

    String bindSelection(SlimFlowDefExtEntity definition, String from, Map<String, Object> vars, List<String> selected) {
        if (selected == null || selected.isEmpty()) return null;
        NodeExtConfig next = findNextPreviewNode(definition, from, vars, extHelper.parseNodeExtMap(definition));
        if (next == null) {
            throw new BusinessException(400, "未找到可指定处理人的下一审批节点");
        }
        return bindSelection(next, vars, selected);
    }

    Map<String, Object> taskVariables(SlimFlowInstanceExtEntity instance, String operatorOrgId, Map<String, Object> input) {
        Instance running = insService.getById(instance.getInstanceId());
        Map<String, Object> vars = new LinkedHashMap<>(extHelper.parseJsonMap(running == null ? null : running.getVariable()));
        if (input != null) vars.putAll(input);
        vars.put(SlimFlowExtHelper.VAR_DEF_ID, instance.getDefId());
        vars.put(SlimFlowExtHelper.VAR_STARTER_ID, instance.getStarterId());
        vars.put(SlimFlowExtHelper.VAR_STARTER_ORG_ID, instance.getStarterOrgId());
        vars.put(SlimFlowExtHelper.VAR_PREV_ORG_ID, operatorOrgId);
        vars.keySet().removeIf(key -> key.startsWith(SlimFlowExtHelper.VAR_SELECTED_PREFIX));
        return vars;
    }

    String bindSelection(NodeExtConfig next, Map<String, Object> vars, List<String> selected) {
        String key = SlimFlowExtHelper.VAR_SELECTED_PREFIX + next.getNodeCode();
        vars.put(key, selected);
        return key;
    }

    void clearSelection(Long instanceId, Map<String, Object> vars, String key) {
        if (key == null) return;
        vars.remove(key);
        insService.removeVariables(instanceId, key);
    }

    NodeExtConfig findNextPreviewNode(SlimFlowDefExtEntity definition, String from, Map<String, Object> vars,
                                      Map<String, NodeExtConfig> configs) {
        FlowTreeNode root = extHelper.parseUiTree(definition);
        if (root == null) return null;
        FlowTreeCompiler.CompiledFlow flow = compiler.compile("", "", "", root);
        Map<String, NodeJson> nodes = new HashMap<>();
        for (NodeJson node : flow.defJson().getNodeList()) nodes.put(node.getNodeCode(), node);
        Deque<String> pending = new ArrayDeque<>();
        pending.add(from);
        Set<String> visited = new HashSet<>();
        NodeExtConfig first = null;
        while (!pending.isEmpty()) {
            String code = pending.removeFirst();
            NodeJson node = nodes.get(code);
            if (node == null || !visited.add(code)) continue;
            for (SkipJson edge : node.getSkipList()) {
                String condition = edge.getSkipCondition();
                if (condition != null && !conditionEvaluator.evaluateMeta(
                        flow.edgeCondMap().get(condition.substring(FlowTreeCompiler.COND_PREFIX.length())), vars)) continue;
                String target = edge.getNextNodeCode();
                NodeExtConfig compiled = flow.nodeExtMap().get(target);
                if (compiled == null || "CC".equals(compiled.getNodeKind())) {
                    pending.add(target);
                } else if ("APPROVE".equals(compiled.getNodeKind())) {
                    NodeExtConfig next = configs.getOrDefault(target, compiled);
                    if ("PRE_SELECT".equals(next.getSelectMode())) return next;
                    if (first == null) first = next;
                }
            }
        }
        return first;
    }

    private String renderTitle(String tmpl, String starterName, String flowName, String orgName) {
        String base = (tmpl == null || tmpl.isBlank()) ? "{starterName}发起的{flowName}" : tmpl;
        return base.replace("{starterName}", starterName)
                .replace("{flowName}", flowName)
                .replace("{orgName}", orgName);
    }
}
