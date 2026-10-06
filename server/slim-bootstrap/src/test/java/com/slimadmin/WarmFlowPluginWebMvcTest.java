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

        mockMvc.perform(get("/flow/center/startable").header("satoken", opsToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[?(@.flowCode=='demo_leave_apply')]").isNotEmpty());

        MvcResult shortStart = mockMvc.perform(post("/flow/runtime/start")
                        .header("satoken", opsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"flowCode\":\"demo_leave_apply\",\"title\":\"插件测试短期请假\",\"bizSummary\":{\"请假天数\":\"2天\"},\"variables\":{\"days\":2,\"leaveType\":\"事假\"}}"))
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

        mockMvc.perform(post("/user/logout").header("satoken", opsToken)).andExpect(status().isOk());
        mockMvc.perform(post("/user/logout").header("satoken", adminToken)).andExpect(status().isOk());
    }
}
