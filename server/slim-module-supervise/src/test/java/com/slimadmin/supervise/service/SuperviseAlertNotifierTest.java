package com.slimadmin.supervise.service;

import com.slimadmin.supervise.domain.SupAlertEntity;
import com.slimadmin.supervise.domain.SupRuleEntity;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SuperviseAlertNotifierTest {

    @Test
    void buildAlertWebhookBodyShouldHandleNullFieldsWithoutNpe() {
        SupAlertEntity alert = new SupAlertEntity();
        alert.setId("alert-1");
        alert.setRuleCode("rule_sql_check");
        alert.setRuleName("定时 SQL 巡检");
        alert.setSeverity("YELLOW");
        // SQL_SCHEDULE 预警可能不含 tableName / opType / pkValue
        alert.setTableName(null);
        alert.setOpType(null);
        alert.setPkValue(null);
        alert.setTitle(null);
        alert.setSummary(null);

        Map<String, Object> body = SuperviseAlertNotifier.buildAlertWebhookBody(alert);
        assertEquals("text", body.get("msgtype"));
        @SuppressWarnings("unchecked")
        Map<String, Object> alertData = (Map<String, Object>) body.get("alert");
        assertNotNull(alertData);
        assertEquals("", alertData.get("tableName"));
        assertEquals("", alertData.get("opType"));
        assertEquals("", alertData.get("pkValue"));
        assertEquals("", alertData.get("summary"));
    }

    @Test
    void buildResolvedWebhookBodyShouldHandleNullFieldsWithoutNpe() {
        SupRuleEntity rule = new SupRuleEntity();
        rule.setId("r-1");
        rule.setRuleCode(null);
        rule.setRuleName(null);

        Map<String, Object> body = SuperviseAlertNotifier.buildResolvedWebhookBody(rule, null, 2, null, null);
        @SuppressWarnings("unchecked")
        Map<String, Object> resolved = (Map<String, Object>) body.get("resolved");
        assertEquals("r-1", resolved.get("ruleId"));
        assertEquals("", resolved.get("pkValue"));
        assertEquals(2, resolved.get("resolvedCount"));
    }

    @Test
    void isSafeWebhookUrlShouldBlockLoopbackAndMetadataAndAllowNormalUrls() {
        assertFalse(SuperviseAlertNotifier.isSafeWebhookUrl(null));
        assertFalse(SuperviseAlertNotifier.isSafeWebhookUrl("ftp://example.com/hook"));
        assertFalse(SuperviseAlertNotifier.isSafeWebhookUrl("http://localhost:8080/hook"));
        assertFalse(SuperviseAlertNotifier.isSafeWebhookUrl("http://127.0.0.1:2929/actuator"));
        assertFalse(SuperviseAlertNotifier.isSafeWebhookUrl("http://169.254.169.254/latest/meta-data/"));
        assertFalse(SuperviseAlertNotifier.isSafeWebhookUrl("http://metadata.google.internal/computeMetadata/v1/"));
        assertFalse(SuperviseAlertNotifier.isSafeWebhookUrl("http://[::1]:8080/hook"));
        assertFalse(SuperviseAlertNotifier.isSafeWebhookUrl("http://0.0.0.0/hook"));
        assertFalse(SuperviseAlertNotifier.isSafeWebhookUrl("http://0x7f000001/hook"));
        assertFalse(SuperviseAlertNotifier.isSafeWebhookUrl("http://2130706433/hook"));
        assertFalse(SuperviseAlertNotifier.isSafeWebhookUrl("http://0177.0.0.1/hook"));

        assertTrue(SuperviseAlertNotifier.isSafeWebhookUrl("https://oapi.dingtalk.com/robot/send?access_token=abc"));
        assertTrue(SuperviseAlertNotifier.isSafeWebhookUrl("https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=123"));
        assertTrue(SuperviseAlertNotifier.isSafeWebhookUrl("http://192.168.50.10:9000/webhook"));
    }
}
