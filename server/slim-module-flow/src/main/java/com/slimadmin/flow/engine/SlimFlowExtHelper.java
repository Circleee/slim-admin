package com.slimadmin.flow.engine;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.slimadmin.flow.domain.SlimFlowDefExtEntity;
import com.slimadmin.flow.mapper.SlimFlowDefExtMapper;
import com.slimadmin.flow.model.FlowTreeModels.*;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * 流程定义扩展配置解析辅助类
 */
@ConditionalOnProperty(prefix = "warm-flow", name = "enabled", havingValue = "true")
@Component
@RequiredArgsConstructor
public class SlimFlowExtHelper {

    public static final String VAR_DEF_ID = "_faDefId";
    public static final String VAR_STARTER_ID = "_faStarterId";
    public static final String VAR_STARTER_ORG_ID = "_faStarterOrgId";
    public static final String VAR_PREV_ORG_ID = "_faPrevOrgId";
    public static final String VAR_SELECTED_PREFIX = "_faSelected_";

    private final SlimFlowDefExtMapper defExtMapper;
    private final ObjectMapper objectMapper;

    public SlimFlowDefExtEntity getByDefId(Long defId) {
        if (defId == null) return null;
        return defExtMapper.selectOne(new LambdaQueryWrapper<SlimFlowDefExtEntity>()
                .eq(SlimFlowDefExtEntity::getDefId, defId)
                .last("LIMIT 1"));
    }

    public Map<String, NodeExtConfig> parseNodeExtMap(SlimFlowDefExtEntity ext) {
        if (ext == null || ext.getNodeExtJson() == null || ext.getNodeExtJson().isBlank()) {
            return Collections.emptyMap();
        }
        try {
            return objectMapper.readValue(ext.getNodeExtJson(), new TypeReference<>() {});
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    public Map<String, EdgeConditionMeta> parseEdgeCondMap(SlimFlowDefExtEntity ext) {
        if (ext == null || ext.getEdgeCondJson() == null || ext.getEdgeCondJson().isBlank()) {
            return Collections.emptyMap();
        }
        try {
            return objectMapper.readValue(ext.getEdgeCondJson(), new TypeReference<>() {});
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    public FlowTreeNode parseUiTree(SlimFlowDefExtEntity ext) {
        if (ext == null || ext.getUiJson() == null || ext.getUiJson().isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(ext.getUiJson(), FlowTreeNode.class);
        } catch (Exception e) {
            return null;
        }
    }

    public List<FlowVarSchema> parseVarSchema(SlimFlowDefExtEntity ext) {
        if (ext == null || ext.getVarSchemaJson() == null || ext.getVarSchemaJson().isBlank()) {
            return Collections.emptyList();
        }
        try {
            return objectMapper.readValue(ext.getVarSchemaJson(), new TypeReference<>() {});
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    public Map<String, Object> parseJsonMap(String json) {
        if (json == null || json.isBlank()) return new LinkedHashMap<>();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    public List<String> parseStringList(String json) {
        if (json == null || json.isBlank()) return Collections.emptyList();
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    public String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "{}";
        }
    }

    public Long extractDefId(Map<String, Object> variables) {
        if (variables == null) return null;
        Object v = variables.get(VAR_DEF_ID);
        if (v == null) return null;
        if (v instanceof Number n) return n.longValue();
        try {
            return Long.parseLong(String.valueOf(v).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
