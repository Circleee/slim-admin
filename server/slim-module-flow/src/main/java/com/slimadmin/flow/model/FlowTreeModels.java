package com.slimadmin.flow.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 钉钉/飞书式卡片流程树与扩展配置契约模型
 */
public final class FlowTreeModels {

    private FlowTreeModels() {
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ApproverRuleItem implements Serializable {
        /** 集合运算符：OR / AND / NOT */
        private String op = "OR";
        /** USER / ROLE / ORG / STARTER / STARTER_ORG / PREV_ORG / VAR_USER / SELF_SELECT */
        private String type = "USER";
        private List<String> userIds = new ArrayList<>();
        private List<String> roleIds = new ArrayList<>();
        private List<String> orgIds = new ArrayList<>();
        /** SAME / UP / DOWN */
        private String relation = "SAME";
        private Integer level = 0;
        private String varKey;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ConditionRule implements Serializable {
        private String field;
        /** EQ / NEQ / GT / GTE / LT / LTE / IN / NOT_IN / CONTAINS / IS_EMPTY / IS_NOT_EMPTY */
        private String op = "EQ";
        private Object value;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ConditionGroup implements Serializable {
        /** AND / OR */
        private String logic = "AND";
        private List<ConditionRule> rules = new ArrayList<>();
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class EdgeConditionMeta implements Serializable {
        private String condKey;
        private String groupKey;
        private Integer priority;
        private Boolean isDefault;
        private ConditionGroup condition;
        /** 默认分支评估用：同组更高优先级兄弟条件列表 */
        private List<ConditionGroup> higherConditions = new ArrayList<>();
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class NodeButtonConfig implements Serializable {
        /** AGREE / RETURN / REJECT_END / TRANSFER / ADD_SIGN / AGREE_END */
        private String code;
        private String label;
        private Boolean visible = true;
        private String defaultComment;
        /** PREV / START / ANY_HISTORY */
        private String returnTarget = "PREV";
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class FlowVarSchema implements Serializable {
        private String key;
        private String label;
        /** text / number / dict / boolean */
        private String type = "text";
        private String dictType;
        /** 默认必填，显式设置为 false 时允许留空 */
        private Boolean required = true;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class FlowTreeNode implements Serializable {
        private String nodeCode;
        private String nodeName;
        /** START / APPROVE / CC / CONDITION_GROUP / CONDITION_BRANCH / PARALLEL_GROUP / PARALLEL_BRANCH / END */
        private String type;

        // APPROVE 专属
        /** OR / AND / RATIO / SEQ */
        private String approveMode = "OR";
        private Integer passRatio = 100;
        /** AUTO / PRE_SELECT */
        private String selectMode = "AUTO";
        /** AUTO_PASS / ADMIN_FALLBACK / BLOCK_ERROR */
        private String emptyStrategy = "ADMIN_FALLBACK";
        private List<String> fallbackUserIds = new ArrayList<>();
        private Boolean autoSkipSameApprover = false;
        private List<ApproverRuleItem> approverRules = new ArrayList<>();
        private List<NodeButtonConfig> buttons = new ArrayList<>();
        /** 预留给未来动态表单的节点字段权限 */
        private Map<String, String> fieldPerms = new LinkedHashMap<>();

        // CC 专属
        private List<ApproverRuleItem> ccRules = new ArrayList<>();
        private Boolean sendNotice = true;

        // CONDITION_BRANCH 专属
        private Integer priority = 1;
        private Boolean isDefault = false;
        private ConditionGroup condition;

        // 树形拓扑（兼容旧 TREE 模式）
        private List<FlowTreeNode> branches = new ArrayList<>();
        private FlowTreeNode childNode;

        // 自由连线画布模式（mode = "GRAPH"）
        private String mode;
        private List<GraphNode> graphNodes = new ArrayList<>();
        private List<GraphEdge> graphEdges = new ArrayList<>();
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class GraphNode implements Serializable {
        private String nodeCode;
        private String nodeName;
        /** START / APPROVE / CC / GATEWAY_EXCLUSIVE / GATEWAY_PARALLEL / END */
        private String type;
        private Double x = 200.0;
        private Double y = 120.0;

        // APPROVE 专属
        private String approveMode = "OR";
        private Integer passRatio = 100;
        private String selectMode = "AUTO";
        private String emptyStrategy = "ADMIN_FALLBACK";
        private List<String> fallbackUserIds = new ArrayList<>();
        private Boolean autoSkipSameApprover = false;
        private List<ApproverRuleItem> approverRules = new ArrayList<>();
        private List<NodeButtonConfig> buttons = new ArrayList<>();
        private Map<String, String> fieldPerms = new LinkedHashMap<>();

        // CC 专属
        private List<ApproverRuleItem> ccRules = new ArrayList<>();
        private Boolean sendNotice = true;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class GraphEdge implements Serializable {
        private String id;
        private String source;
        private String target;
        private String sourceHandle;
        private String targetHandle;
        private String label;
        private Integer priority = 1;
        private Boolean isDefault = false;
        private ConditionGroup condition;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class NodeExtConfig implements Serializable {
        private String nodeCode;
        private String nodeName;
        private String nodeKind; // START / APPROVE / CC / END
        private String approveMode;
        private Integer passRatio;
        private String selectMode;
        private String emptyStrategy;
        private List<String> fallbackUserIds = new ArrayList<>();
        private Boolean autoSkipSameApprover;
        private List<ApproverRuleItem> approverRules = new ArrayList<>();
        private List<NodeButtonConfig> buttons = new ArrayList<>();
        private Map<String, String> fieldPerms = new LinkedHashMap<>();
        private List<ApproverRuleItem> ccRules = new ArrayList<>();
        private Boolean sendNotice = true;
    }

    public record ValidationError(String nodeCode, String nodeName, String message) {}

    public static List<NodeButtonConfig> defaultButtons() {
        List<NodeButtonConfig> list = new ArrayList<>();
        list.add(btn("AGREE", "同意", true, "同意，请按规定办理", "PREV"));
        list.add(btn("RETURN", "退回", true, "请修改后重新提交", "PREV"));
        list.add(btn("REJECT_END", "拒绝并终止", true, "不同意", "PREV"));
        list.add(btn("TRANSFER", "转办", true, "", "PREV"));
        list.add(btn("ADD_SIGN", "加签", false, "", "PREV"));
        list.add(btn("AGREE_END", "直接办结", false, "同意并办结", "PREV"));
        return list;
    }

    private static NodeButtonConfig btn(String code, String label, boolean visible, String comment, String target) {
        NodeButtonConfig b = new NodeButtonConfig();
        b.setCode(code);
        b.setLabel(label);
        b.setVisible(visible);
        b.setDefaultComment(comment);
        b.setReturnTarget(target);
        return b;
    }
}
