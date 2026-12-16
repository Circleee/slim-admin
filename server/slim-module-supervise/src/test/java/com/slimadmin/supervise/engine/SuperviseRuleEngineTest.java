package com.slimadmin.supervise.engine;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.supervise.domain.SupRuleEntity;
import com.slimadmin.supervise.engine.SuperviseRuleEngine.RuleEvalResult;
import com.slimadmin.supervise.mapper.SupAlertLevelMapper;
import com.slimadmin.supervise.mapper.SupRuleMapper;
import com.slimadmin.supervise.model.DataChangeEvent;
import com.slimadmin.system.service.DynamicDataSourceManager;
import com.slimadmin.system.service.DynamicDataSourceManager.DsMeta;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import javax.sql.DataSource;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SuperviseRuleEngineTest {

    private SupRuleMapper ruleMapper;
    private SupAlertLevelMapper alertLevelMapper;
    private DynamicDataSourceManager dsManager;
    private SuperviseRuleEngine engine;

    @BeforeEach
    void setUp() {
        ruleMapper = mock(SupRuleMapper.class);
        alertLevelMapper = mock(SupAlertLevelMapper.class);
        dsManager = mock(DynamicDataSourceManager.class);
        engine = new SuperviseRuleEngine(ruleMapper, alertLevelMapper, dsManager, new ObjectMapper());
    }

    @Test
    void validateRuleConfigShouldBlockDangerousSandboxBreakoutExpressions() {
        List<String> dangerousPayloads = List.of(
                "T(java.lang.Runtime).getRuntime().exec('calc')",
                "new java.lang.ProcessBuilder('cmd').start()",
                "after.getClass().getClassLoader() != null",
                "System.exit(1)"
        );
        for (String expr : dangerousPayloads) {
            String cfg = "{\"expression\":\"" + expr.replace("\"", "\\\"") + "\"}";
            BusinessException ex = assertThrows(
                    BusinessException.class,
                    () -> engine.validateRuleConfig("CDC_EXPR", cfg)
            );
            assertTrue(ex.getMessage().contains("安全沙箱拦截"));
            assertThrows(BusinessException.class, () -> engine.validateResolveExpression(expr));
        }
    }

    @Test
    void evaluateCdcConditionShouldMatchDeltaAndRenderMaskedTemplate() {
        SupRuleEntity rule = new SupRuleEntity();
        rule.setId("r_cond_1");
        rule.setRuleName("合同金额骤增");
        rule.setRuleType("CDC_CONDITION");
        rule.setOpTypes("UPDATE");
        rule.setSeverity("CRITICAL");
        rule.setMessageTemplate("表 ${table} 主键 ${pk} 金额 ${before.amount} -> ${after.amount}，密码脱敏=${after.password}");
        rule.setConfigJson("""
                {
                  "logic": "AND",
                  "conditions": [
                    {"field": "amount", "operator": "DELTA_PCT_GT", "value": "50"},
                    {"field": "status", "operator": "FROM_TO", "fromValue": "DRAFT", "value": "APPROVED"}
                  ]
                }
                """);

        DataChangeEvent event = DataChangeEvent.build(
                "src_1", "cdc_contract", "DEFAULT", "slim_admin", "biz_contract",
                "PG_TRIGGER", "UPDATE", "id", null,
                Map.of("id", "C1001", "amount", 1000, "status", "DRAFT", "password", "raw123"),
                Map.of("id", "C1001", "amount", 1800, "status", "APPROVED", "password", "new456"),
                LocalDateTime.of(2026, 12, 16, 20, 0, 0)
        );

        RuleEvalResult res = engine.evaluateCdcRule(rule, event, false);
        assertTrue(res.matched());
        assertEquals("[红色预警] 合同金额骤增", res.renderedTitle());
        assertEquals("表 biz_contract 主键 C1001 金额 1000 -> 1800，密码脱敏=***", res.renderedSummary());

        // INSERT 操作不在 opTypes=UPDATE 监听范围内
        DataChangeEvent insertEvent = DataChangeEvent.build(
                "src_1", "cdc_contract", "DEFAULT", "slim_admin", "biz_contract",
                "PG_TRIGGER", "INSERT", "id", "C1002",
                Map.of(), Map.of("id", "C1002", "amount", 1800, "status", "APPROVED"), null
        );
        assertFalse(engine.evaluateCdcRule(rule, insertEvent, false).matched());
    }

    @Test
    void evaluateCdcExprShouldSupportHelperFunctionsInReadOnlySandbox() {
        SupRuleEntity rule = new SupRuleEntity();
        rule.setId("r_expr_1");
        rule.setRuleName("高敏参数变更");
        rule.setRuleType("CDC_EXPR");
        rule.setOpTypes("UPDATE,DELETE");
        rule.setSeverity("ORANGE");
        rule.setAutoResolve(true);
        rule.setResolveExpr("after['disabled'] == false");
        rule.setConfigJson("""
                {"expression": "#changed('quota') && #deltaPct('quota') >= 25.0 && after['disabled'] == true"}
                """);

        DataChangeEvent hitEvent = DataChangeEvent.build(
                "src_2", "cdc_cfg", "DEFAULT", "slim_admin", "sys_config",
                "SNAPSHOT_POLLING", "UPDATE", "id", "10",
                Map.of("id", "10", "quota", "100", "disabled", false),
                Map.of("id", "10", "quota", "150", "disabled", true),
                null
        );
        assertTrue(engine.evaluateCdcRule(rule, hitEvent, false).matched());
        assertFalse(engine.evaluateAutoResolve(rule, hitEvent, true));

        DataChangeEvent recoveredEvent = DataChangeEvent.build(
                "src_2", "cdc_cfg", "DEFAULT", "slim_admin", "sys_config",
                "SNAPSHOT_POLLING", "UPDATE", "id", "10",
                Map.of("id", "10", "quota", "150", "disabled", true),
                Map.of("id", "10", "quota", "150", "disabled", false),
                null
        );
        assertFalse(engine.evaluateCdcRule(rule, recoveredEvent, false).matched());
        assertTrue(engine.evaluateAutoResolve(rule, recoveredEvent, false));
    }

    @Test
    void evaluateSlidingWindowShouldIsolateDryRunFromLiveCounter() {
        SupRuleEntity rule = new SupRuleEntity();
        rule.setId("r_win_1");
        rule.setRuleName("短时批量删改");
        rule.setRuleType("CDC_WINDOW");
        rule.setOpTypes("DELETE");
        rule.setSeverity("RED");
        rule.setConfigJson("{\"windowSeconds\":60,\"thresholdCount\":2,\"groupByField\":\"org_id\"}");

        DataChangeEvent orgAEvent = DataChangeEvent.build(
                "src_3", "cdc_user", "DEFAULT", "slim_admin", "sys_user",
                "PG_TRIGGER", "DELETE", "id", "u1",
                Map.of("id", "u1", "org_id", "org_a"), Map.of(), null
        );
        DataChangeEvent orgBEvent = DataChangeEvent.build(
                "src_3", "cdc_user", "DEFAULT", "slim_admin", "sys_user",
                "PG_TRIGGER", "DELETE", "id", "u2",
                Map.of("id", "u2", "org_id", "org_b"), Map.of(), null
        );

        // dryRun 连续调用不应写入真实窗口队列
        assertFalse(engine.evaluateCdcRule(rule, orgAEvent, true).matched());
        assertFalse(engine.evaluateCdcRule(rule, orgAEvent, true).matched());

        // 真实模式下 org_a 第 1 次未达阈值 2，org_b 独立分组也不干扰，org_a 第 2 次命中阈值
        assertFalse(engine.evaluateCdcRule(rule, orgAEvent, false).matched());
        assertFalse(engine.evaluateCdcRule(rule, orgBEvent, false).matched());
        assertTrue(engine.evaluateCdcRule(rule, orgAEvent, false).matched());
    }

    @Test
    void evaluateSqlRuleShouldCheckThresholdModes() {
        SupRuleEntity rule = new SupRuleEntity();
        rule.setId("r_sql_1");
        rule.setRuleName("高频失败巡检");
        rule.setRuleType("SQL_SCHEDULE");
        rule.setDsId("DEFAULT");
        rule.setSeverity("YELLOW");
        rule.setMessageTemplate("共检出 ${rowCount} 个风险账号，最高失败 ${metricValue} 次");
        rule.setConfigJson("""
                {"sql":"SELECT fail_cnt, username FROM sys_login_log","thresholdMode":"FIRST_VALUE_GT","thresholdValue":5}
                """);

        when(dsManager.validateReadOnlySql(anyString())).thenAnswer(inv -> inv.getArgument(0));
        JdbcTemplate rawJdbc = mock(JdbcTemplate.class);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("fail_cnt", 8);
        row.put("username", "test_user");
        when(rawJdbc.queryForList(anyString())).thenReturn(List.of(row));
        NamedParameterJdbcTemplate namedJdbc = mock(NamedParameterJdbcTemplate.class);
        when(namedJdbc.getJdbcTemplate()).thenReturn(rawJdbc);
        when(dsManager.resolve("DEFAULT")).thenReturn(
                new DsMeta("DEFAULT", "POSTGRESQL", "slim_admin", mock(DataSource.class), namedJdbc)
        );

        RuleEvalResult res = engine.evaluateSqlRule(rule);
        assertTrue(res.matched());
        assertEquals("[黄色预警] 高频失败巡检", res.renderedTitle());
        assertEquals("共检出 1 个风险账号，最高失败 8.0 次", res.renderedSummary());
        assertEquals(1, res.sqlSnapshotRows().size());
    }
}
