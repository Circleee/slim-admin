package com.slimadmin.flow.service;

import com.slimadmin.flow.model.FlowTreeModels.FlowVarSchema;
import com.slimadmin.framework.exception.BusinessException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlowStartVariableValidationTest {

    private FlowVarSchema varDef(String key, String label, String type, Boolean required) {
        FlowVarSchema v = new FlowVarSchema();
        v.setKey(key);
        v.setLabel(label);
        v.setType(type);
        v.setRequired(required);
        return v;
    }

    @Test
    void shouldRejectMissingOrBlankRequiredVariables() {
        List<FlowVarSchema> schemas = List.of(
                varDef("days", "请假天数", "number", true),
                varDef("leaveType", "请假类型", "text", true)
        );

        Map<String, Object> missingText = new LinkedHashMap<>();
        missingText.put("days", 3);
        missingText.put("leaveType", "   ");

        BusinessException ex = assertThrows(BusinessException.class,
                () -> FlowStartService.validateAndNormalizeVariables(schemas, missingText));
        assertEquals(400, ex.getCode());
        assertTrue(ex.getMessage().contains("请假类型"));
    }

    @Test
    void shouldRejectInvalidNumberAndBooleanValues() {
        List<FlowVarSchema> numSchema = List.of(varDef("amount", "报销金额", "number", true));
        Map<String, Object> badNum = new LinkedHashMap<>();
        badNum.put("amount", "abc");
        BusinessException numEx = assertThrows(BusinessException.class,
                () -> FlowStartService.validateAndNormalizeVariables(numSchema, badNum));
        assertEquals(400, numEx.getCode());
        assertTrue(numEx.getMessage().contains("报销金额"));

        List<FlowVarSchema> boolSchema = List.of(varDef("urgent", "是否加急", "boolean", true));
        Map<String, Object> badBool = new LinkedHashMap<>();
        badBool.put("urgent", "maybe");
        BusinessException boolEx = assertThrows(BusinessException.class,
                () -> FlowStartService.validateAndNormalizeVariables(boolSchema, badBool));
        assertEquals(400, boolEx.getCode());
        assertTrue(boolEx.getMessage().contains("是否加急"));
    }

    @Test
    void shouldAllowOptionalBlankVariablesAndNormalizeValidValues() {
        List<FlowVarSchema> schemas = List.of(
                varDef("days", "请假天数", "number", true),
                varDef("urgent", "是否加急", "boolean", true),
                varDef("memo", "补充说明", "text", false)
        );

        Map<String, Object> vars = new LinkedHashMap<>();
        vars.put("days", "2.5");
        vars.put("urgent", "true");
        vars.put("memo", "   ");

        assertDoesNotThrow(() -> FlowStartService.validateAndNormalizeVariables(schemas, vars));
        assertEquals(new BigDecimal("2.5"), vars.get("days"));
        assertEquals(Boolean.TRUE, vars.get("urgent"));
        assertFalse(vars.containsKey("memo"));
    }
}
