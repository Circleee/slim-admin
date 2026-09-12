package com.slimadmin.flow.engine;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.slimadmin.flow.domain.FaFlowDefExtEntity;
import com.slimadmin.flow.mapper.FaFlowDefExtMapper;
import com.slimadmin.flow.model.FlowTreeModels.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * 流程定义扩展配置解析辅助类
 */
@ConditionalOnProperty(prefix = "warm-flow", name = "enabled", havingValue = "true")
@Component
@RequiredArgsConstructor
public class FaFlowExtHelper {

    public static final String VAR_DEF_ID = "_faDefId";
    public static final String VAR_STARTER_ID = "_faStarterId";
    public static final String VAR_STARTER_ORG_ID = "_faStarterOrgId";
    public static final String VAR_PREV_ORG_ID = "_faPrevOrgId";
    public static final String VAR_SELECTED_PREFIX = "_faSelected_";

    private final FaFlowDefExtMapper defExtMapper;
    private final ObjectMapper objectMapper;

    public FaFlowDefExtEntity getByDefId(Long defId) {
        if (defId == null) return null;
        return defExtMapper.selectOne(new LambdaQueryWrapper<FaFlowDefExtEntity>()
                .eq(FaFlowDefExtEntity::getDefId, defId)
                .last("LIMIT 1"));
    }

    public Map<String, NodeExtConfig> parseNodeExtMap(FaFlowDefExtEntity ext) {
        if (ext == null || ext.getNodeExtJson() == null || ext.getNodeExtJson().isBlank()) {
            return Collections.emptyMap();
        }
        try {
            return objectMapper.readValue(ext.getNodeExtJson(), new TypeReference<>() {});
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    public Map<String, EdgeConditionMeta> parseEdgeCondMap(FaFlowDefExtEntity ext) {
        if (ext == null || ext.getEdgeCondJson() == null || ext.getEdgeCondJson().isBlank()) {
            return Collections.emptyMap();
        }
        try {
            return objectMapper.readValue(ext.getEdgeCondJson(), new TypeReference<>() {});
        } catch (Exception e) {
            return Collections.emptyMap();
        }
    }

    public FlowTreeNode parseUiTree(FaFlowDefExtEntity ext) {
        if (ext == null || ext.getUiJson() == null || ext.getUiJson().isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(ext.getUiJson(), FlowTreeNode.class);
        } catch (Exception e) {
            return null;
        }
    }

    public List<FlowVarSchema> parseVarSchema(FaFlowDefExtEntity ext) {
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
