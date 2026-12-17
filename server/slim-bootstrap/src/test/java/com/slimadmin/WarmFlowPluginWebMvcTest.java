package com.slimadmin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 审批工作流插件默认启用验证测试（复用主测试上下文，避免 Warm-Flow 静态上下文冲突）
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WarmFlowPluginWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String loginAs(String username, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/user/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        JsonNode root = objectMapper.readTree(res.getResponse().getContentAsString());
        String token = root.path("data").path("token").asText();
        assertNotNull(token);
        return token;
    }

    @Test
    void shouldSupportWarmFlowApprovalLifecycleWhenPluginEnabled() throws Exception {
        String adminToken = loginAs("admin", "1");
        String opsToken = loginAs("admin_sz", "1");

        String flowCode = "test_leave_" + (System.currentTimeMillis() % 1000000);
        String saveDefBody = """
                {
                  "flowCode": "%s",
                  "flowName": "插件集成测试请假流程",
                  "catCode": "fc_hr",
                  "icon": "Calendar",
                  "themeColor": "#165DFF",
                  "titleTmpl": "{starterName}的测试请假申请",
                  "bizType": "SUMMARY",
                  "varSchema": [
                    {"key": "days", "label": "请假天数", "type": "number", "required": true},
                    {"key": "leaveType", "label": "请假类型", "type": "text", "required": true}
                  ],
                  "uiTree": {
                    "nodeCode": "start",
                    "nodeName": "发起请假申请",
                    "type": "START",
                    "childNode": {
                      "nodeCode": "n_dept_mgr",
                      "nodeName": "主管审批",
                      "type": "APPROVE",
                      "approveMode": "OR",
                      "selectMode": "AUTO",
                      "emptyStrategy": "ADMIN_FALLBACK",
                      "approverRules": [{"op": "OR", "type": "USER", "userIds": ["10001"]}],
                      "childNode": {
                        "nodeCode": "n_cc_hr",
                        "nodeName": "抄送行政",
                        "type": "CC",
                        "ccRules": [{"op": "OR", "type": "USER", "userIds": ["10001"]}],
                        "childNode": {
                          "nodeCode": "end",
                          "nodeName": "流程结束",
                          "type": "END"
                        }
                      }
                    }
                  },
                  "starterScope": {"type": "ALL"},
                  "remark": "测试自建审批流"
                }
                """.formatted(flowCode);

        MvcResult defSaveRes = mockMvc.perform(post("/flow/def/save")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(saveDefBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        long defId = objectMapper.readTree(defSaveRes.getResponse().getContentAsString()).path("data").path("defId").asLong();

        mockMvc.perform(post("/flow/def/" + defId + "/publish").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/flow/center/startable").header("satoken", opsToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[?(@.flowCode=='" + flowCode + "')]").isNotEmpty());

        MvcResult shortStart = mockMvc.perform(post("/flow/runtime/start")
                        .header("satoken", opsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"flowCode\":\"" + flowCode + "\",\"title\":\"插件测试短期请假\",\"bizSummary\":{\"请假天数\":\"2天\"},\"variables\":{\"days\":2,\"leaveType\":\"事假\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.bizStatus").value("RUNNING"))
                .andReturn();
        long shortInsId = objectMapper.readTree(shortStart.getResponse().getContentAsString()).path("data").path("instanceId").asLong();

        MvcResult adminDetail1 = mockMvc.perform(get("/flow/runtime/instance/" + shortInsId).header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.myActiveTask.nodeCode").value("n_dept_mgr"))
                .andReturn();
        long task1Id = objectMapper.readTree(adminDetail1.getResponse().getContentAsString()).path("data").path("myActiveTask").path("taskId").asLong();

        mockMvc.perform(post("/flow/runtime/action")
                        .header("satoken", opsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"taskId\":" + task1Id + ",\"action\":\"AGREE\",\"comment\":\"越权测试\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));

        mockMvc.perform(post("/flow/runtime/action")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"taskId\":" + task1Id + ",\"action\":\"AGREE\",\"comment\":\"同意短期请假\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.bizStatus").value("APPROVED"));

        mockMvc.perform(get("/flow/runtime/track/" + shortInsId).header("satoken", opsToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.bizStatus").value("APPROVED"))
                .andExpect(jsonPath("$.data.highlightMap.n_dept_mgr.status").value("DONE"))
                .andExpect(jsonPath("$.data.highlightMap.n_cc_hr.status").value("DONE"))
                .andExpect(jsonPath("$.data.highlightMap.end.status").value("DONE"));

        // 验证复制草稿模型与删除流程模型（覆盖 Warm-Flow Date 类型 updateTime 逻辑删除填充）
        MvcResult copyRes = mockMvc.perform(post("/flow/def/" + defId + "/copy").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        long copyDefId = objectMapper.readTree(copyRes.getResponse().getContentAsString()).path("data").path("defId").asLong();
        mockMvc.perform(delete("/flow/def/" + copyDefId).header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(post("/user/logout").header("satoken", opsToken)).andExpect(status().isOk());
        mockMvc.perform(post("/user/logout").header("satoken", adminToken)).andExpect(status().isOk());
    }
}
