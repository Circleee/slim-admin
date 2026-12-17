package com.slimadmin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.slimadmin.auth.external.ExternalAuthProperties;
import com.slimadmin.auth.external.SsoTokenAuthProvider;
import com.slimadmin.framework.excel.SlimExcelUtil;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayInputStream;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 主系统端到端集成测试：真实 PostgreSQL + BCrypt 登录 + Sa-Token RBAC 鉴权 + 用户/角色/多模块菜单/机构 CRUD
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SlimAdminWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ExternalAuthProperties externalAuthProperties;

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
    void shouldRejectUnauthenticatedRequestWith401() throws Exception {
        mockMvc.perform(get("/sys/user/page"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }

    @Test
    void shouldRejectWrongPassword() throws Exception {
        mockMvc.perform(post("/user/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"wrong_pwd\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("用户名或密码错误"));
    }

    @Test
    void shouldEnforceRbacPermissionsForOpsUser() throws Exception {
        // admin_sz 绑定 ROLE_OPS：可查看用户列表，但无权新增角色（期望返回 403）
        String opsToken = loginAs("admin_sz", "1");

        mockMvc.perform(get("/sys/user/page").header("satoken", opsToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(post("/sys/role/save")
                        .header("satoken", opsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleCode\":\"ROLE_ILLEGAL\",\"roleName\":\"越权测试\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        mockMvc.perform(post("/user/logout").header("satoken", opsToken))
                .andExpect(status().isOk());
    }

    @Test
    void shouldExecuteFullUserAndRoleRbacCrudAsAdmin() throws Exception {
        String token = loginAs("admin", "1");
        String suffix = String.valueOf(System.currentTimeMillis() % 100000);

        // 1. 查询当前用户角色与通配符权限 + 动态菜单树
        mockMvc.perform(get("/user/info").header("satoken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("admin"))
                .andExpect(jsonPath("$.data.permissions[0]").value("*"));

        mockMvc.perform(get("/sys/menu/user-tree").header("satoken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(greaterThanOrEqualTo(4)));

        // 2. 角色新增 -> 菜单授权 -> 读取授权 -> 删除
        String roleCode = "ROLE_TEST_" + suffix;
        MvcResult roleRes = mockMvc.perform(post("/sys/role/save")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleCode\":\"" + roleCode + "\",\"roleName\":\"测试角色\",\"sortNo\":99}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        String roleId = objectMapper.readTree(roleRes.getResponse().getContentAsString()).path("data").path("id").asText();

        mockMvc.perform(put("/sys/role/" + roleId + "/menus")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"menuIds\":[\"100\",\"200\",\"202\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/sys/role/" + roleId + "/menus").header("satoken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3));

        // 3. 用户新增（默认密码 1）-> 新用户真实登录验证 -> 重置密码 -> 删除用户
        String uname = "u_test_" + suffix;
        MvcResult userRes = mockMvc.perform(post("/sys/user/save")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + uname + "\",\"realName\":\"测试用户\",\"orgId\":\"100001\",\"roleIds\":[\"" + roleId + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        String newUserId = objectMapper.readTree(userRes.getResponse().getContentAsString()).path("data").asText();

        // 验证新用户可以用默认密码 1 登录
        String newUserToken = loginAs(uname, "1");
        mockMvc.perform(post("/user/logout").header("satoken", newUserToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/sys/user/" + newUserId + "/reset-password").header("satoken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(delete("/sys/user/" + newUserId).header("satoken", token))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/sys/role/" + roleId).header("satoken", token))
                .andExpect(status().isOk());

        // 4. 退出后旧 Token 失效
        mockMvc.perform(post("/user/logout").header("satoken", token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/user/info").header("satoken", token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldSupportMultiMenuModulesAndFrontendAccess() throws Exception {
        String adminToken = loginAs("admin", "1");
        String suffix = String.valueOf(System.currentTimeMillis() % 100000);
        String modCode = "portal_" + suffix;

        // 1. 查询菜单模块列表，确认内置 admin 模块存在且不可删除/停用
        mockMvc.perform(get("/sys/menu/modules").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[?(@.moduleCode=='admin')]").isNotEmpty());

        mockMvc.perform(delete("/sys/menu/module/1").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));

        // 2. 新增独立前台菜单模块
        MvcResult modRes = mockMvc.perform(post("/sys/menu/module/save")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"moduleCode\":\"" + modCode + "\",\"moduleName\":\"业务前台测试\",\"sortNo\":20,\"remark\":\"多前台菜单测试\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        String modId = objectMapper.readTree(modRes.getResponse().getContentAsString()).path("data").path("id").asText();

        // 3. 在该前台模块下新建 目录 -> 菜单(含 component/openMode) -> 按钮
        MvcResult dirRes = mockMvc.perform(post("/sys/menu/save")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"moduleCode\":\"" + modCode + "\",\"parentId\":\"0\",\"menuType\":\"M\",\"menuName\":\"工作台\",\"icon\":\"Monitor\",\"sortNo\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        String dirId = objectMapper.readTree(dirRes.getResponse().getContentAsString()).path("data").asText();

        String pagePerm = modCode + ":order:list";
        MvcResult pageRes = mockMvc.perform(post("/sys/menu/save")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"moduleCode\":\"" + modCode + "\",\"parentId\":\"" + dirId + "\",\"menuType\":\"C\",\"menuName\":\"订单中心\",\"path\":\"/portal/order\",\"component\":\"views/order/Index\",\"icon\":\"List\",\"openMode\":\"INTERNAL\",\"permCode\":\"" + pagePerm + "\",\"sortNo\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        String pageId = objectMapper.readTree(pageRes.getResponse().getContentAsString()).path("data").asText();

        String btnPerm = modCode + ":order:create";
        MvcResult btnRes = mockMvc.perform(post("/sys/menu/save")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"moduleCode\":\"" + modCode + "\",\"parentId\":\"" + pageId + "\",\"menuType\":\"F\",\"menuName\":\"新建订单\",\"permCode\":\"" + btnPerm + "\",\"sortNo\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        String btnId = objectMapper.readTree(btnRes.getResponse().getContentAsString()).path("data").asText();

        // 4. 校验主后台菜单树(admin)不包含新前台菜单，且存在菜单时删除模块被拦截
        String adminMenuJson = mockMvc.perform(get("/sys/menu/user-tree").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        org.junit.jupiter.api.Assertions.assertFalse(adminMenuJson.contains("/portal/order"));

        mockMvc.perform(delete("/sys/menu/module/" + modId).header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));

        // 5. 校验按模块分组菜单树接口（角色授权专用）
        mockMvc.perform(get("/sys/menu/tree-by-modules").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[?(@.moduleCode=='" + modCode + "')]").isNotEmpty());

        // 6. 新建角色与测试用户，仅授予新前台菜单和按钮，校验运行时接口 /sys/menu/user-access
        MvcResult roleRes = mockMvc.perform(post("/sys/role/save")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleCode\":\"ROLE_MOD_" + suffix + "\",\"roleName\":\"前台模块角色\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String roleId = objectMapper.readTree(roleRes.getResponse().getContentAsString()).path("data").path("id").asText();

        mockMvc.perform(put("/sys/role/" + roleId + "/menus")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"menuIds\":[\"" + dirId + "\",\"" + pageId + "\",\"" + btnId + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        String uname = "u_mod_" + suffix;
        MvcResult userRes = mockMvc.perform(post("/sys/user/save")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + uname + "\",\"realName\":\"前台测试员\",\"orgId\":\"100001\",\"roleIds\":[\"" + roleId + "\"]}"))
                .andExpect(status().isOk())
                .andReturn();
        String uid = objectMapper.readTree(userRes.getResponse().getContentAsString()).path("data").asText();

        String portalToken = loginAs(uname, "1");
        mockMvc.perform(get("/sys/menu/user-access").param("moduleCode", modCode).header("satoken", portalToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.moduleCode").value(modCode))
                .andExpect(jsonPath("$.data.menus.length()").value(1))
                .andExpect(jsonPath("$.data.menus[0].children[0].component").value("views/order/Index"))
                .andExpect(jsonPath("$.data.permissions.length()").value(2));

        // 未授权管理后台模块，admin 模块下返回空菜单
        mockMvc.perform(get("/sys/menu/user-tree").param("moduleCode", "admin").header("satoken", portalToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        // 停用该前台模块后，运行时拉取返回 403 且权限不再生效
        mockMvc.perform(put("/sys/menu/module/update")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"" + modId + "\",\"moduleCode\":\"" + modCode + "\",\"moduleName\":\"业务前台测试\",\"disabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/sys/menu/user-access").param("moduleCode", modCode).header("satoken", portalToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));

        mockMvc.perform(post("/user/logout").header("satoken", portalToken)).andExpect(status().isOk());

        // 7. 清理测试数据
        mockMvc.perform(delete("/sys/user/" + uid).header("satoken", adminToken)).andExpect(status().isOk());
        mockMvc.perform(delete("/sys/role/" + roleId).header("satoken", adminToken)).andExpect(status().isOk());
        mockMvc.perform(delete("/sys/menu/" + btnId).header("satoken", adminToken)).andExpect(status().isOk());
        mockMvc.perform(delete("/sys/menu/" + pageId).header("satoken", adminToken)).andExpect(status().isOk());
        mockMvc.perform(delete("/sys/menu/" + dirId).header("satoken", adminToken)).andExpect(status().isOk());
        mockMvc.perform(delete("/sys/menu/module/" + modId).header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(post("/user/logout").header("satoken", adminToken)).andExpect(status().isOk());
    }

    @Test
    void shouldSupportModularDemoRouting() throws Exception {
        // 1. 业务模块接口同样受主系统统一 Sa-Token 鉴权保护
        mockMvc.perform(get("/app/demo/ping"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));

        String adminToken = loginAs("admin", "1");

        // 2. 验证单端口下 /app/demo/** 路由、自动 AppContext 识别与示例业务接口
        mockMvc.perform(get("/app/demo/ping").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.appCode").value("demo"))
                .andExpect(jsonPath("$.data.contextAppCode").value("demo"))
                .andExpect(jsonPath("$.data.schemaName").value("app_demo"));

        mockMvc.perform(get("/app/demo/notices").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.length()").value(2));

        mockMvc.perform(post("/user/logout").header("satoken", adminToken)).andExpect(status().isOk());
    }

    @Test
    void shouldSupportDictConfigPostDataScopeFileNoticeLogsAndI18n() throws Exception {
        // 1. 验证后端国际化（Accept-Language: en-US）
        mockMvc.perform(get("/sys/user/page").header("Accept-Language", "en-US"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Not logged in or session expired, please sign in again"));

        String token = loginAs("admin", "1");
        String suffix = String.valueOf(System.currentTimeMillis() % 100000);

        // 2. 数据字典与系统参数
        String dictType = "test_dict_" + suffix;
        MvcResult dtRes = mockMvc.perform(post("/sys/dict/type/save")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dictName\":\"测试字典\",\"dictType\":\"" + dictType + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        String dtId = objectMapper.readTree(dtRes.getResponse().getContentAsString()).path("data").path("id").asText();

        mockMvc.perform(post("/sys/dict/data/save")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dictType\":\"" + dictType + "\",\"dictLabel\":\"选项A\",\"dictValue\":\"A\",\"tagType\":\"primary\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/sys/dict/data/by-type/" + dictType).header("satoken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].dictLabel").value("选项A"));

        mockMvc.perform(delete("/sys/dict/type/" + dtId).header("satoken", token))
                .andExpect(status().isOk());

        String cfgKey = "test.cfg." + suffix;
        MvcResult cfgRes = mockMvc.perform(post("/sys/config/save")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"configName\":\"测试参数\",\"configKey\":\"" + cfgKey + "\",\"configValue\":\"v1\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String cfgId = objectMapper.readTree(cfgRes.getResponse().getContentAsString()).path("data").path("id").asText();

        mockMvc.perform(get("/sys/config/value/" + cfgKey).header("satoken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value("v1"));

        mockMvc.perform(delete("/sys/config/" + cfgId).header("satoken", token))
                .andExpect(status().isOk());

        // 3. 数据权限验证：自建临时机构与「仅本机构(dataScope=3)」角色并绑定该机构用户，验证只能看到本机构用户
        MvcResult dsOrgRes = mockMvc.perform(post("/sys/org/save")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orgCode\":\"ORG_DS_" + suffix + "\",\"orgName\":\"数据权限测试机构\",\"parentId\":\"100001\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String dsOrgId = objectMapper.readTree(dsOrgRes.getResponse().getContentAsString()).path("data").path("id").asText();

        MvcResult dsRoleRes = mockMvc.perform(post("/sys/role/save")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleCode\":\"ROLE_DS_" + suffix + "\",\"roleName\":\"本机构数据测试\",\"dataScope\":\"3\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String dsRoleId = objectMapper.readTree(dsRoleRes.getResponse().getContentAsString()).path("data").path("id").asText();
        mockMvc.perform(put("/sys/role/" + dsRoleId + "/menus")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"menuIds\":[\"202\"]}"))
                .andExpect(status().isOk());

        String dsUser = "u_ds_" + suffix;
        MvcResult dsUserRes = mockMvc.perform(post("/sys/user/save")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + dsUser + "\",\"realName\":\"数据权限用户\",\"orgId\":\"" + dsOrgId + "\",\"roleIds\":[\"" + dsRoleId + "\"]}"))
                .andExpect(status().isOk())
                .andReturn();
        String dsUserId = objectMapper.readTree(dsUserRes.getResponse().getContentAsString()).path("data").asText();

        String dsToken = loginAs(dsUser, "1");
        MvcResult dsPageRes = mockMvc.perform(get("/sys/user/page").header("satoken", dsToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode dsRecords = objectMapper.readTree(dsPageRes.getResponse().getContentAsString()).path("data").path("records");
        assertTrue(dsRecords.size() >= 1);
        for (JsonNode rec : dsRecords) {
            assertEquals(dsOrgId, rec.path("orgId").asText());
        }
        mockMvc.perform(post("/user/logout").header("satoken", dsToken)).andExpect(status().isOk());
        mockMvc.perform(delete("/sys/user/" + dsUserId).header("satoken", token)).andExpect(status().isOk());
        mockMvc.perform(delete("/sys/role/" + dsRoleId).header("satoken", token)).andExpect(status().isOk());
        mockMvc.perform(delete("/sys/org/" + dsOrgId).header("satoken", token)).andExpect(status().isOk());

        // 5. 文件上传 + 公开预览 + 删除
        MockMultipartFile mockFile = new MockMultipartFile("file", "hello.txt", "text/plain", "slim-admin-file".getBytes());
        MvcResult fileRes = mockMvc.perform(multipart("/sys/file/upload")
                        .file(mockFile)
                        .param("category", "test")
                        .header("satoken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        JsonNode fileData = objectMapper.readTree(fileRes.getResponse().getContentAsString()).path("data");
        String fileId = fileData.path("id").asText();
        String objectKey = fileData.path("objectKey").asText();

        mockMvc.perform(get("/sys/file/raw/" + objectKey))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/sys/file/" + fileId).header("satoken", token))
                .andExpect(status().isOk());

        // 6. 通知公告发布与站内已读
        MvcResult noticeRes = mockMvc.perform(post("/sys/notice/save")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"集成测试公告_" + suffix + "\",\"noticeType\":\"2\",\"content\":\"内容测试\",\"publishNow\":true}"))
                .andExpect(status().isOk())
                .andReturn();
        String noticeId = objectMapper.readTree(noticeRes.getResponse().getContentAsString()).path("data").path("id").asText();

        mockMvc.perform(get("/sys/notice/my").header("satoken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(post("/sys/notice/" + noticeId + "/read").header("satoken", token))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/sys/notice/" + noticeId).header("satoken", token))
                .andExpect(status().isOk());

        // 7. 审计日志查询接口可用
        mockMvc.perform(get("/sys/log/oper/page").header("satoken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(get("/sys/log/login/page").header("satoken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(post("/user/logout").header("satoken", token)).andExpect(status().isOk());
    }

    @Test
    void shouldSupportLowcodeResourceAndLsTabRuntime() throws Exception {
        String token = loginAs("admin", "1");

        // 1. 数据源列表 + 默认主库连接测试
        mockMvc.perform(get("/cmpt/datasource/page").header("satoken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(1)));

        mockMvc.perform(post("/cmpt/datasource/test")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"DEFAULT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.ok").value(true));

        // 2. 资源分页查询 + 物理表浏览 + SQL 脚本测试解析 + 非只读 SQL 拦截
        mockMvc.perform(get("/cmpt/resource/page")
                        .param("resType", "TABLE")
                        .param("pageNum", "1")
                        .param("pageSize", "20")
                        .header("satoken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(1)));

        mockMvc.perform(get("/cmpt/resource/db-tables")
                        .param("dsId", "DEFAULT")
                        .param("keyword", "sys_user")
                        .header("satoken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.length()").value(greaterThanOrEqualTo(1)));

        mockMvc.perform(post("/cmpt/resource/test-sql")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dsId\":\"DEFAULT\",\"sqlText\":\"SELECT id, username, real_name FROM slim_admin.sys_user WHERE id = #{user.id}\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.columns.length()").value(3))
                .andExpect(jsonPath("$.data.rows.length()").value(1));

        mockMvc.perform(post("/cmpt/resource/test-sql")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dsId\":\"DEFAULT\",\"sqlText\":\"DELETE FROM slim_admin.sys_user\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));

        // 3. ls-tab 运行时配置 + 物理表模型动态查询 + 字典翻译 + SQL 模型动态查询
        mockMvc.perform(get("/cmpt/lstab/runtime/config/demo:user:list").header("satoken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.columns.length()").value(greaterThanOrEqualTo(5)))
                .andExpect(jsonPath("$.data.quickFilters.length()").value(3));

        mockMvc.perform(post("/cmpt/lstab/runtime/data")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"listCode\":\"demo:user:list\",\"pageNum\":1,\"pageSize\":10,\"queryParams\":{\"username\":\"admin\"},\"filterIds\":[\"flt_u_2\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.records[0].gender__label").exists());

        mockMvc.perform(post("/cmpt/lstab/runtime/data")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"listCode\":\"demo:org-user:sql\",\"pageNum\":1,\"pageSize\":10}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(1)));

        mockMvc.perform(post("/user/logout").header("satoken", token)).andExpect(status().isOk());
    }

    @Test
    void shouldSupportBatchRoleAuthorizationFromRoleAndUserViews() throws Exception {
        String token = loginAs("admin", "1");
        String suffix = String.valueOf(System.currentTimeMillis() % 100000);

        // 1. 创建临时测试角色
        MvcResult roleRes = mockMvc.perform(post("/sys/role/save")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roleCode\":\"ROLE_BATCH_" + suffix + "\",\"roleName\":\"批量授权测试角色\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        String roleId = objectMapper.readTree(roleRes.getResponse().getContentAsString()).path("data").path("id").asText();

        // 1.1 自建临时机构（父+子）与 3 名临时测试用户，不依赖演示数据 ID
        MvcResult parentOrgRes = mockMvc.perform(post("/sys/org/save")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orgCode\":\"ORG_BG_P_" + suffix + "\",\"orgName\":\"批量授权父机构\",\"parentId\":\"100001\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String batchParentOrgId = objectMapper.readTree(parentOrgRes.getResponse().getContentAsString()).path("data").path("id").asText();

        MvcResult childOrgRes = mockMvc.perform(post("/sys/org/save")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orgCode\":\"ORG_BG_C_" + suffix + "\",\"orgName\":\"批量授权子机构\",\"parentId\":\"" + batchParentOrgId + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String batchChildOrgId = objectMapper.readTree(childOrgRes.getResponse().getContentAsString()).path("data").path("id").asText();

        String uid1 = objectMapper.readTree(mockMvc.perform(post("/sys/user/save")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"u_bg1_" + suffix + "\",\"realName\":\"批量测试1\",\"orgId\":\"100001\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("data").asText();
        String uid2 = objectMapper.readTree(mockMvc.perform(post("/sys/user/save")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"u_bg2_" + suffix + "\",\"realName\":\"批量测试2\",\"orgId\":\"100001\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("data").asText();
        String uid3 = objectMapper.readTree(mockMvc.perform(post("/sys/user/save")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"u_bg3_" + suffix + "\",\"realName\":\"批量子机构测试3\",\"orgId\":\"" + batchChildOrgId + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("data").asText();

        // 2. 查询未授权用户并批量添加
        mockMvc.perform(get("/sys/role/" + roleId + "/users/unassigned")
                        .param("pageNum", "1")
                        .param("pageSize", "5")
                        .header("satoken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(2)));

        mockMvc.perform(post("/sys/role/" + roleId + "/users/grant")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userIds\":[\"" + uid1 + "\",\"" + uid2 + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value(2));

        mockMvc.perform(get("/sys/role/" + roleId + "/users/page")
                        .param("pageNum", "1")
                        .param("pageSize", "10")
                        .header("satoken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(2));

        // 3. 按机构（含子机构）一键批量授权
        mockMvc.perform(post("/sys/role/" + roleId + "/users/grant-by-org")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orgId\":\"" + batchParentOrgId + "\",\"includeChildren\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value(greaterThanOrEqualTo(1)));

        // 4. 批量移除角色成员
        mockMvc.perform(post("/sys/role/" + roleId + "/users/revoke")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userIds\":[\"" + uid1 + "\",\"" + uid2 + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value(2));

        // 5. 用户侧正向批量分配角色（追加 + 移除）
        mockMvc.perform(post("/sys/user/batch-assign-roles")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userIds\":[\"" + uid1 + "\",\"" + uid2 + "\"],\"roleIds\":[\"" + roleId + "\"],\"mode\":\"APPEND\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value(2));

        mockMvc.perform(post("/sys/user/batch-assign-roles")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userIds\":[\"" + uid1 + "\",\"" + uid2 + "\"],\"roleIds\":[\"" + roleId + "\"],\"mode\":\"REMOVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value(2));

        // 6. 清理临时测试角色、用户与机构
        mockMvc.perform(delete("/sys/user/" + uid1).header("satoken", token)).andExpect(status().isOk());
        mockMvc.perform(delete("/sys/user/" + uid2).header("satoken", token)).andExpect(status().isOk());
        mockMvc.perform(delete("/sys/user/" + uid3).header("satoken", token)).andExpect(status().isOk());
        mockMvc.perform(delete("/sys/org/" + batchChildOrgId).header("satoken", token)).andExpect(status().isOk());
        mockMvc.perform(delete("/sys/org/" + batchParentOrgId).header("satoken", token)).andExpect(status().isOk());
        mockMvc.perform(delete("/sys/role/" + roleId).header("satoken", token))
                .andExpect(status().isOk());
        mockMvc.perform(post("/user/logout").header("satoken", token)).andExpect(status().isOk());
    }

    @Test
    void shouldSupportDynamicTableDictDialogPickerLstabRulesAndCommonUpload() throws Exception {
        String token = loginAs("admin", "1");

        // 1. 动态表字典：实时读取 sys_org / sys_role 与表列名探测
        mockMvc.perform(get("/sys/dict/data/by-type/dyn_org_list").header("satoken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.length()").value(greaterThanOrEqualTo(5)));

        mockMvc.perform(get("/sys/dict/data/list").param("dictType", "dyn_role_list").header("satoken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.length()").value(greaterThanOrEqualTo(3)));

        mockMvc.perform(get("/sys/dict/table-columns")
                        .param("dsId", "DEFAULT")
                        .param("tableName", "sys_org")
                        .header("satoken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.length()").value(greaterThanOrEqualTo(5)));

        // 2. 自定义选择弹窗：管理列表 + 运行时配置 + 分页查询 + 主键批量反查名称
        mockMvc.perform(get("/cmpt/dialog/page").header("satoken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(3)));

        mockMvc.perform(get("/cmpt/dialog/runtime/config/picker:user").header("satoken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.selectionMode").value("SINGLE"))
                .andExpect(jsonPath("$.data.valueField").value("id"))
                .andExpect(jsonPath("$.data.labelField").value("real_name"));

        mockMvc.perform(post("/cmpt/dialog/runtime/data")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dialogCode\":\"picker:user\",\"pageNum\":1,\"pageSize\":10,\"queryParams\":{\"username\":\"admin\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.records[0].gender__label").exists());

        mockMvc.perform(post("/cmpt/dialog/runtime/resolve-labels")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dialogCode\":\"picker:user\",\"values\":[\"10001\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data['10001']").exists());

        // 3. 列表模型数据权限规则与模拟验权
        mockMvc.perform(get("/cmpt/lstab/lt_demo_user").header("satoken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.rules.length()").value(greaterThanOrEqualTo(4)));

        MvcResult adminSimRes = mockMvc.perform(post("/cmpt/lstab/lt_demo_user/rules/simulate")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"10001\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.bypassed").value(true))
                .andReturn();
        long adminTotal = objectMapper.readTree(adminSimRes.getResponse().getContentAsString())
                .path("data").path("visibleTotal").asLong();
        assertTrue(adminTotal >= 50);

        // 查询一个普通测试账号 u10001 进行模拟验权并与真实登录态列表查询比对
        MvcResult uPage = mockMvc.perform(get("/sys/user/page")
                        .param("username", "u10001")
                        .header("satoken", token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode uRecs = objectMapper.readTree(uPage.getResponse().getContentAsString()).path("data").path("records");
        if (uRecs.size() > 0) {
            String scopedUserId = uRecs.get(0).path("id").asText();
            MvcResult scopedSimRes = mockMvc.perform(post("/cmpt/lstab/lt_demo_user/rules/simulate")
                            .header("satoken", token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"userId\":\"" + scopedUserId + "\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andExpect(jsonPath("$.data.bypassed").value(false))
                    .andReturn();
            long scopedSimTotal = objectMapper.readTree(scopedSimRes.getResponse().getContentAsString())
                    .path("data").path("visibleTotal").asLong();
            assertTrue(scopedSimTotal < adminTotal);

            String scopedToken = loginAs("u10001", "1");
            MvcResult runtimeDataRes = mockMvc.perform(post("/cmpt/lstab/runtime/data")
                            .header("satoken", scopedToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"listCode\":\"demo:user:list\",\"pageNum\":1,\"pageSize\":10}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andReturn();
            long runtimeTotal = objectMapper.readTree(runtimeDataRes.getResponse().getContentAsString())
                    .path("data").path("total").asLong();
            assertEquals(scopedSimTotal, runtimeTotal);
            mockMvc.perform(post("/user/logout").header("satoken", scopedToken)).andExpect(status().isOk());
        }

        // 4. 通用表单上传（登录态通用）与 URL 元数据反查
        MockMultipartFile attach = new MockMultipartFile("file", "demo-attach.txt", "text/plain", "slim-upload-test".getBytes());
        MvcResult upRes = mockMvc.perform(multipart("/sys/file/common-upload")
                        .file(attach)
                        .param("category", "test_cmpt")
                        .param("imagesOnly", "false")
                        .header("satoken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        JsonNode upData = objectMapper.readTree(upRes.getResponse().getContentAsString()).path("data");
        String fileId = upData.path("id").asText();
        String fileUrl = upData.path("fileUrl").asText();

        mockMvc.perform(post("/sys/file/resolve-meta")
                        .header("satoken", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[\"" + fileUrl + "\"]"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[0].originalName").value("demo-attach.txt"));

        mockMvc.perform(delete("/sys/file/" + fileId).header("satoken", token))
                .andExpect(status().isOk());

        mockMvc.perform(post("/user/logout").header("satoken", token)).andExpect(status().isOk());
    }

    @Test
    void shouldEnforceP0P1SecurityHardening() throws Exception {
        String adminToken = loginAs("admin", "1");
        String opsToken = loginAs("admin_sz", "1");

        // 1. 普通角色调用 /cmpt/resource/test-sql 与 /cmpt/datasource/test 被拦截 (403)
        mockMvc.perform(post("/cmpt/resource/test-sql")
                        .header("satoken", opsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dsId\":\"DEFAULT\",\"sqlText\":\"SELECT 1\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        mockMvc.perform(post("/cmpt/datasource/test")
                        .header("satoken", opsToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"DEFAULT\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        // 2. 低代码列表与选择弹窗运行态严禁泄露 password_hash / id_card
        MvcResult lstabRes = mockMvc.perform(post("/cmpt/lstab/runtime/data")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"listCode\":\"demo:user:list\",\"pageNum\":1,\"pageSize\":5}"))
                .andExpect(status().isOk())
                .andReturn();
        String lstabBody = lstabRes.getResponse().getContentAsString();
        assertTrue(!lstabBody.contains("password_hash") && !lstabBody.contains("id_card"));

        MvcResult dlgRes = mockMvc.perform(post("/cmpt/dialog/runtime/data")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dialogCode\":\"picker:user\",\"pageNum\":1,\"pageSize\":5}"))
                .andExpect(status().isOk())
                .andReturn();
        String dlgBody = dlgRes.getResponse().getContentAsString();
        assertTrue(!dlgBody.contains("password_hash") && !dlgBody.contains("id_card"));

        // 3. 文件上传拒绝 .svg 与无扩展名，同时允许中文 category
        MockMultipartFile svgFile = new MockMultipartFile("file", "xss.svg", "image/svg+xml", "<svg></svg>".getBytes());
        mockMvc.perform(multipart("/sys/file/common-upload").file(svgFile).header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));

        MockMultipartFile noExtFile = new MockMultipartFile("file", "payload", "text/html", "<h1>x</h1>".getBytes());
        mockMvc.perform(multipart("/sys/file/common-upload").file(noExtFile).header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));

        MockMultipartFile zhCatFile = new MockMultipartFile("file", "note.txt", "text/plain", "ok".getBytes());
        MvcResult zhRes = mockMvc.perform(multipart("/sys/file/common-upload")
                        .file(zhCatFile)
                        .param("category", "合同附件")
                        .header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        String zhFileId = objectMapper.readTree(zhRes.getResponse().getContentAsString()).path("data").path("id").asText();
        mockMvc.perform(delete("/sys/file/" + zhFileId).header("satoken", adminToken)).andExpect(status().isOk());

        // 4. 危险 PG 函数被只读 SQL 校验拦截
        mockMvc.perform(post("/cmpt/resource/test-sql")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dsId\":\"DEFAULT\",\"sqlText\":\"SELECT pg_sleep(1)\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));

        // 5. 管理员重置密码后目标用户旧 Token 立即失效 (401)
        String suffix = String.valueOf(System.currentTimeMillis() % 100000);
        String uname = "u_kick_" + suffix;
        MvcResult uRes = mockMvc.perform(post("/sys/user/save")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + uname + "\",\"realName\":\"踢下线测试\",\"orgId\":\"100001\"}"))
                .andExpect(status().isOk())
                .andReturn();
        String uid = objectMapper.readTree(uRes.getResponse().getContentAsString()).path("data").asText();
        String userToken = loginAs(uname, "1");
        mockMvc.perform(post("/sys/user/" + uid + "/reset-password").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(get("/user/info").header("satoken", userToken))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/sys/user/" + uid).header("satoken", adminToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/user/logout").header("satoken", opsToken)).andExpect(status().isOk());
        mockMvc.perform(post("/user/logout").header("satoken", adminToken)).andExpect(status().isOk());
    }

    @Test
    void shouldSupportOrgUserStatsAndEnableFlowPluginByDefault() throws Exception {
        String adminToken = loginAs("admin", "1");

        // 1. 首页轻量机构人员分布统计接口
        mockMvc.perform(get("/sys/org/user-stats").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data.length()").value(greaterThanOrEqualTo(1)));

        // 2. 审批工作流插件默认开启（warm-flow.enabled=true），接口正常暴露
        mockMvc.perform(get("/flow/center/startable").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(post("/user/logout").header("satoken", adminToken)).andExpect(status().isOk());
    }

    @Test
    void shouldSupportTreeDictAndOnlineUserManagement() throws Exception {
        String adminToken = loginAs("admin", "1");
        String opsToken = loginAs("admin_sz", "1");

        // 1. 静态树形字典（biz_issue_category）返回含 parentId 层级的数据
        MvcResult staticTreeRes = mockMvc.perform(get("/sys/dict/data/by-type/biz_issue_category")
                        .header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        JsonNode staticItems = objectMapper.readTree(staticTreeRes.getResponse().getContentAsString()).path("data");
        assertTrue(staticItems.size() >= 10);
        boolean hasStaticChild = false;
        for (JsonNode n : staticItems) {
            String pid = n.path("parentId").asText("0");
            if (!pid.isEmpty() && !"0".equals(pid)) {
                hasStaticChild = true;
                break;
            }
        }
        assertTrue(hasStaticChild);

        // 2. 动态表树形字典（dyn_org_list）按 parent_id 返回树形关联
        MvcResult dynTreeRes = mockMvc.perform(get("/sys/dict/data/by-type/dyn_org_list")
                        .header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        JsonNode dynItems = objectMapper.readTree(dynTreeRes.getResponse().getContentAsString()).path("data");
        assertTrue(dynItems.size() >= 2);
        boolean hasDynChild = false;
        for (JsonNode n : dynItems) {
            String pid = n.path("parentId").asText("0");
            if (!pid.isEmpty() && !"0".equals(pid)) {
                hasDynChild = true;
                break;
            }
        }
        assertTrue(hasDynChild);

        // 3. 树形字典新增父子项、防成环校验与存在子项防误删校验
        String tag = String.valueOf(System.currentTimeMillis() % 100000);
        MvcResult pRes = mockMvc.perform(post("/sys/dict/data/save")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dictType\":\"biz_issue_category\",\"parentId\":\"0\",\"dictLabel\":\"测试父项" + tag + "\",\"dictValue\":\"test_p_" + tag + "\",\"sortNo\":990}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        String parentItemId = objectMapper.readTree(pRes.getResponse().getContentAsString()).path("data").path("id").asText();

        MvcResult cRes = mockMvc.perform(post("/sys/dict/data/save")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dictType\":\"biz_issue_category\",\"parentId\":\"" + parentItemId + "\",\"dictLabel\":\"测试子项" + tag + "\",\"dictValue\":\"test_c_" + tag + "\",\"sortNo\":991}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        String childItemId = objectMapper.readTree(cRes.getResponse().getContentAsString()).path("data").path("id").asText();

        // 存在子项时拒绝删除父项
        mockMvc.perform(delete("/sys/dict/data/" + parentItemId).header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));

        // 拒绝将父项上级改为自己的子项（防成环）
        mockMvc.perform(put("/sys/dict/data/update")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"" + parentItemId + "\",\"dictType\":\"biz_issue_category\",\"parentId\":\"" + childItemId + "\",\"dictLabel\":\"测试父项" + tag + "\",\"dictValue\":\"test_p_" + tag + "\",\"sortNo\":990}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));

        // 先删子项再删父项
        mockMvc.perform(delete("/sys/dict/data/" + childItemId).header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(delete("/sys/dict/data/" + parentItemId).header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        // 4. 在线用户分页查询（严禁泄露原始 Bearer Token）与强制下线
        MvcResult onlineRes = mockMvc.perform(get("/sys/online/page")
                        .param("username", "admin_sz")
                        .header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        String onlineBody = onlineRes.getResponse().getContentAsString();
        assertTrue(!onlineBody.contains(opsToken));
        JsonNode records = objectMapper.readTree(onlineBody).path("data").path("records");
        assertTrue(records.size() >= 1);
        String opsSessionId = records.get(0).path("sessionId").asText();
        assertTrue(!opsSessionId.isEmpty());
        assertTrue(!records.get(0).path("maskedToken").asText().isEmpty());

        // 管理员查询自身会话，验证禁止强踢当前会话
        MvcResult selfOnlineRes = mockMvc.perform(get("/sys/online/page")
                        .param("username", "admin")
                        .header("satoken", adminToken))
                .andExpect(status().isOk())
                .andReturn();
        String selfSessionId = "";
        for (JsonNode r : objectMapper.readTree(selfOnlineRes.getResponse().getContentAsString()).path("data").path("records")) {
            if (r.path("current").asBoolean()) {
                selfSessionId = r.path("sessionId").asText();
                break;
            }
        }
        assertTrue(!selfSessionId.isEmpty());
        mockMvc.perform(delete("/sys/online/" + selfSessionId).header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));

        // 强制下线 admin_sz 会话后，其 Token 立即失效 (401)
        mockMvc.perform(delete("/sys/online/" + opsSessionId).header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(get("/user/info").header("satoken", opsToken))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/user/logout").header("satoken", adminToken)).andExpect(status().isOk());
    }

    @Test
    void shouldSupportServerMonitorAndScheduledJobs() throws Exception {
        String adminToken = loginAs("admin", "1");
        String opsToken = loginAs("admin_sz", "1");

        // 1. 服务运行监控：超级管理员可读完整指标，普通运维员无权访问 (403)
        mockMvc.perform(get("/sys/monitor/server").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.cpu.processors").value(greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.jvm.javaVersion").isNotEmpty())
                .andExpect(jsonPath("$.data.pool.maxPoolSize").value(greaterThanOrEqualTo(1)));

        mockMvc.perform(get("/sys/monitor/server").header("satoken", opsToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(403));

        // 2. 定时任务：白名单处理器与预置任务查询
        mockMvc.perform(get("/sys/job/handlers").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.length()").value(greaterThanOrEqualTo(3)));

        mockMvc.perform(get("/sys/job/page").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(3)));

        // 3. 安全校验：拒绝未注册处理器与非法 Cron
        mockMvc.perform(post("/sys/job/save")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jobName\":\"非法处理器测试\",\"handlerCode\":\"evilBean\",\"cronExpression\":\"0 0 2 * * ?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));

        mockMvc.perform(post("/sys/job/save")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jobName\":\"非法Cron测试\",\"handlerCode\":\"cleanOrphanFileJob\",\"cronExpression\":\"bad-cron\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));

        // 4. 完整生命周期：新增 -> 启停 -> 手动执行一次 -> 查日志 -> 清空该任务日志 -> 删除
        String tag = String.valueOf(System.currentTimeMillis() % 100000);
        MvcResult createRes = mockMvc.perform(post("/sys/job/save")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jobName\":\"集成测试任务" + tag + "\",\"jobGroup\":\"SYSTEM\",\"handlerCode\":\"cleanOrphanFileJob\",\"cronExpression\":\"0 0 4 * * ?\",\"jobParam\":\"{\\\"category\\\":\\\"__test_none__\\\",\\\"retainDays\\\":3650}\",\"concurrent\":false,\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        String jobId = objectMapper.readTree(createRes.getResponse().getContentAsString()).path("data").path("id").asText();
        assertTrue(!jobId.isEmpty());

        mockMvc.perform(put("/sys/job/" + jobId + "/status")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.enabled").value(true))
                .andExpect(jsonPath("$.data.nextRunTime").isNotEmpty());

        mockMvc.perform(post("/sys/job/" + jobId + "/run").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.status").value(1))
                .andExpect(jsonPath("$.data.triggerType").value("MANUAL"));

        mockMvc.perform(get("/sys/job/log/page").param("jobId", jobId).header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(1)));

        mockMvc.perform(delete("/sys/job/log/clean").param("jobId", jobId).header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(delete("/sys/job/" + jobId).header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(post("/user/logout").header("satoken", opsToken)).andExpect(status().isOk());
        mockMvc.perform(post("/user/logout").header("satoken", adminToken)).andExpect(status().isOk());
    }

    @Test
    void shouldSupportExcelImportExportAndLstabXlsx() throws Exception {
        String adminToken = loginAs("admin", "1");
        String tag = String.valueOf(System.currentTimeMillis() % 100000);

        // 1. 导出用户列表（.xlsx）并解析校验包含 admin
        MvcResult userExportRes = mockMvc.perform(get("/sys/user/export").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(userExportRes.getResponse().getContentType().contains("spreadsheetml"));
        SlimExcelUtil.ExcelReadData exportedUsers = SlimExcelUtil.readXlsx(
                new ByteArrayInputStream(userExportRes.getResponse().getContentAsByteArray())
        );
        assertTrue(exportedUsers.rows().stream().anyMatch(r -> "admin".equals(r.get("登录账号"))));

        // 2. 下载用户导入模板
        MvcResult userTplRes = mockMvc.perform(get("/sys/user/import-template").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(userTplRes.getResponse().getContentType().contains("spreadsheetml"));
        assertTrue(userTplRes.getResponse().getContentAsByteArray().length > 1000);

        // 3. 批量导入用户（含 1 条新用户 + 1 条受保护 admin 行）
        String impUsername = "imp_u_" + tag;
        byte[] userImportBytes = SlimExcelUtil.writeXlsx(
                "用户导入模板",
                List.of("*登录账号", "*姓名", "工号", "手机号", "性别(男/女)", "状态(正常/禁用)", "备注"),
                List.of(
                        Arrays.asList(impUsername, "导入测试员", "E" + tag, "13900001111", "男", "正常", "批次导入"),
                        Arrays.asList("admin", "试图覆盖超管", "", "", "男", "正常", "")
                )
        );
        MockMultipartFile userFile = new MockMultipartFile(
                "file", "users.xlsx", SlimExcelUtil.XLSX_CONTENT_TYPE, userImportBytes
        );
        mockMvc.perform(multipart("/sys/user/import").file(userFile).header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.createdCount").value(1))
                .andExpect(jsonPath("$.data.failedCount").value(1));

        // 再次导入（不覆盖 -> 跳过；覆盖 -> 更新）
        mockMvc.perform(multipart("/sys/user/import").file(userFile)
                        .param("updateExisting", "false")
                        .header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.skippedCount").value(1));

        mockMvc.perform(multipart("/sys/user/import").file(userFile)
                        .param("updateExisting", "true")
                        .header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updatedCount").value(1));

        // 清理导入测试用户
        MvcResult findImpUser = mockMvc.perform(get("/sys/user/page")
                        .param("username", impUsername)
                        .header("satoken", adminToken))
                .andExpect(status().isOk())
                .andReturn();
        String impUserId = objectMapper.readTree(findImpUser.getResponse().getContentAsString())
                .path("data").path("records").get(0).path("id").asText();
        mockMvc.perform(delete("/sys/user/" + impUserId).header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        // 4. 组织机构导出、模板下载与父子同表批量导入
        MvcResult orgExportRes = mockMvc.perform(get("/sys/org/export").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(orgExportRes.getResponse().getContentType().contains("spreadsheetml"));

        MvcResult orgTplRes = mockMvc.perform(get("/sys/org/import-template").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(orgTplRes.getResponse().getContentType().contains("spreadsheetml"));

        String pCode = "IMP_P_" + tag;
        String cCode = "IMP_C_" + tag;
        byte[] orgImportBytes = SlimExcelUtil.writeXlsx(
                "机构导入模板",
                List.of("*机构编号", "*机构名称", "上级机构编号", "机构简称", "机构类型"),
                List.of(
                        Arrays.asList(pCode, "导入父部门" + tag, "", "父部门", "部门"),
                        Arrays.asList(cCode, "导入子小组" + tag, pCode, "子小组", "科室")
                )
        );
        MockMultipartFile orgFile = new MockMultipartFile(
                "file", "orgs.xlsx", SlimExcelUtil.XLSX_CONTENT_TYPE, orgImportBytes
        );
        mockMvc.perform(multipart("/sys/org/import").file(orgFile).header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.createdCount").value(2))
                .andExpect(jsonPath("$.data.failedCount").value(0));

        // 先删子机构再删父机构，验证层级建立正确且清理干净
        MvcResult findChildOrg = mockMvc.perform(get("/sys/org/page").param("orgCode", cCode).header("satoken", adminToken))
                .andExpect(status().isOk()).andReturn();
        String childOrgId = objectMapper.readTree(findChildOrg.getResponse().getContentAsString())
                .path("data").path("records").get(0).path("id").asText();
        MvcResult findParentOrg = mockMvc.perform(get("/sys/org/page").param("orgCode", pCode).header("satoken", adminToken))
                .andExpect(status().isOk()).andReturn();
        String parentOrgId = objectMapper.readTree(findParentOrg.getResponse().getContentAsString())
                .path("data").path("records").get(0).path("id").asText();

        mockMvc.perform(delete("/sys/org/" + parentOrgId).header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
        mockMvc.perform(delete("/sys/org/" + childOrgId).header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        mockMvc.perform(delete("/sys/org/" + parentOrgId).header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        // 5. 操作日志 / 登录日志导出（.xlsx）
        MvcResult operExportRes = mockMvc.perform(get("/sys/log/oper/export").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(operExportRes.getResponse().getContentType().contains("spreadsheetml"));

        MvcResult loginExportRes = mockMvc.perform(get("/sys/log/login/export").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(loginExportRes.getResponse().getContentType().contains("spreadsheetml"));

        // 6. LsTab 运行时导出已升级为真 Excel（.xlsx）
        MvcResult lstabExportRes = mockMvc.perform(post("/cmpt/lstab/runtime/export")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"listCode\":\"demo:user:list\",\"pageNum\":1,\"pageSize\":20}"))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(lstabExportRes.getResponse().getContentType().contains("spreadsheetml"));
        SlimExcelUtil.ExcelReadData lstabXlsx = SlimExcelUtil.readXlsx(
                new ByteArrayInputStream(lstabExportRes.getResponse().getContentAsByteArray())
        );
        assertTrue(lstabXlsx.headers().size() >= 1);

        mockMvc.perform(post("/user/logout").header("satoken", adminToken)).andExpect(status().isOk());
    }

    @Test
    void shouldSupportCrossDbCdcSuperviseRulesSandboxAndAlerts() throws Exception {
        String adminToken = loginAs("admin", "1");
        String tag = String.valueOf(System.currentTimeMillis() % 100000);

        // 1. 概览与预置四色报警等级 / 采集源 / 预置规则查询
        mockMvc.perform(get("/sup/overview").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.totalSources").value(greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.data.levelStats.length()").value(greaterThanOrEqualTo(4)));

        mockMvc.perform(get("/sup/level/list").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.length()").value(greaterThanOrEqualTo(4)));

        // 内置四色核心等级禁止删除；自定义等级可增改删并自动同步独立子菜单
        mockMvc.perform(delete("/sup/level/sup_lvl_red").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));

        String customLvlCode = "PURPLE_" + tag;
        MvcResult customLvlRes = mockMvc.perform(post("/sup/level/save")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"levelCode\":\"" + customLvlCode + "\",\"levelName\":\"紫色专项预警\",\"colorHex\":\"#7c3aed\",\"tagType\":\"primary\",\"sortNo\":5,\"defaultSilenceMinutes\":10,\"slaMinutes\":120,\"notifyInApp\":true,\"handlerRoleIds\":[\"1\"],\"handlerUserIds\":[],\"description\":\"专项监测\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.levelCode").value(customLvlCode))
                .andReturn();
        String customLvlId = objectMapper.readTree(customLvlRes.getResponse().getContentAsString()).path("data").path("id").asText();
        mockMvc.perform(delete("/sup/level/" + customLvlId).header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/sup/cdc/page").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(2)));

        mockMvc.perform(get("/sup/rule/page").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(4)));

        // 2. 诊断 PG 触发器源（开箱就绪）与 Debezium WAL 源（明确返回诊断项）
        mockMvc.perform(post("/sup/cdc/sup_src_user/diagnose").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.ready").value(true));

        MvcResult debSrcRes = mockMvc.perform(post("/sup/cdc/save")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceCode\":\"cdc_deb_" + tag + "\",\"sourceName\":\"Debezium诊断测试\",\"dsId\":\"DEFAULT\",\"dbType\":\"POSTGRESQL\",\"schemaName\":\"slim_admin\",\"tableName\":\"sys_config\",\"pkColumn\":\"id\",\"captureMode\":\"DEBEZIUM_WAL\",\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        String debSrcId = objectMapper.readTree(debSrcRes.getResponse().getContentAsString()).path("data").path("id").asText();
        mockMvc.perform(post("/sup/cdc/" + debSrcId + "/diagnose").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(greaterThanOrEqualTo(3)));
        mockMvc.perform(delete("/sup/cdc/" + debSrcId).header("satoken", adminToken))
                .andExpect(status().isOk());

        // 3. 在线规则试跑沙箱：验证条件组命中、表达式命中、危险表达式拦截、SQL 巡检
        mockMvc.perform(post("/sup/rule/simulate")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ruleType\":\"CDC_CONDITION\",\"ruleName\":\"试跑条件\",\"opTypes\":\"UPDATE\",\"severity\":\"RED\",\"configJson\":\"{\\\"logic\\\":\\\"AND\\\",\\\"conditions\\\":[{\\\"field\\\":\\\"amount\\\",\\\"operator\\\":\\\"DELTA_PCT_GT\\\",\\\"value\\\":\\\"30\\\"}]}\",\"messageTemplate\":\"金额剧变 ${before.amount} -> ${after.amount}\",\"sampleOp\":\"UPDATE\",\"samplePk\":\"9001\",\"before\":{\"amount\":100},\"after\":{\"amount\":180}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.matched").value(true))
                .andExpect(jsonPath("$.data.renderedSummary").value("金额剧变 100 -> 180"));

        mockMvc.perform(post("/sup/rule/simulate")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ruleType\":\"CDC_EXPR\",\"opTypes\":\"UPDATE\",\"configJson\":\"{\\\"expression\\\":\\\"#changed('price') && #deltaPct('price') > 50\\\"}\",\"sampleOp\":\"UPDATE\",\"samplePk\":\"9002\",\"before\":{\"price\":200},\"after\":{\"price\":350}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.matched").value(true));

        mockMvc.perform(post("/sup/rule/simulate")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ruleType\":\"CDC_EXPR\",\"opTypes\":\"UPDATE\",\"configJson\":\"{\\\"expression\\\":\\\"T(java.lang.Runtime).getRuntime().exec('calc')\\\"}\",\"sampleOp\":\"UPDATE\",\"before\":{},\"after\":{}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));

        // 4. 完整闭环演示：创建 Webhook 采集源 + 启用 + 绑定规则 + 外部推流触发真实预警 -> Diff 校验 -> 处置 -> 导出
        String whCode = "cdc_wh_" + tag;
        String whSecret = "sec_" + tag;
        MvcResult whSrcRes = mockMvc.perform(post("/sup/cdc/save")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceCode\":\"" + whCode + "\",\"sourceName\":\"外部推流测试源\",\"tableName\":\"biz_contract\",\"pkColumn\":\"id\",\"captureMode\":\"WEBHOOK\",\"webhookSecret\":\"" + whSecret + "\",\"enabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.enabled").value(true))
                .andReturn();
        String whSrcId = objectMapper.readTree(whSrcRes.getResponse().getContentAsString()).path("data").path("id").asText();

        MvcResult whRuleRes = mockMvc.perform(post("/sup/rule/save")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ruleCode\":\"rule_wh_" + tag + "\",\"ruleName\":\"合同金额骤增预警\",\"ruleType\":\"CDC_CONDITION\",\"sourceId\":\"" + whSrcId + "\",\"opTypes\":\"UPDATE\",\"configJson\":\"{\\\"logic\\\":\\\"AND\\\",\\\"conditions\\\":[{\\\"field\\\":\\\"amount\\\",\\\"operator\\\":\\\"DELTA_ABS_GT\\\",\\\"value\\\":\\\"5000\\\"}]}\",\"severity\":\"RED\",\"silenceMinutes\":0,\"messageTemplate\":\"合同 ${pk} 金额由 ${before.amount} 改为 ${after.amount}\",\"notifyInApp\":false,\"enabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        String whRuleId = objectMapper.readTree(whRuleRes.getResponse().getContentAsString()).path("data").path("id").asText();

        // 密钥错误时应拒绝 (403)
        mockMvc.perform(post("/sup/cdc/webhook/" + whCode)
                        .header("X-Cdc-Secret", "wrong-secret")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"opType\":\"UPDATE\",\"pkValue\":\"C-" + tag + "\",\"before\":{\"amount\":1000},\"after\":{\"amount\":9000}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));

        // 正确推流 -> 命中 1 条规则并生成预警
        mockMvc.perform(post("/sup/cdc/webhook/" + whCode)
                        .header("X-Cdc-Secret", whSecret)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"opType\":\"UPDATE\",\"pkValue\":\"C-" + tag + "\",\"before\":{\"amount\":1000,\"status\":\"DRAFT\"},\"after\":{\"amount\":9000,\"status\":\"ACTIVE\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.matchedRuleCount").value(1));

        // 查预警台账并处置为 RESOLVED，再导出 Excel
        MvcResult alertPageRes = mockMvc.perform(get("/sup/alert/page")
                        .param("keyword", "C-" + tag)
                        .header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(1)))
                .andReturn();
        String alertId = objectMapper.readTree(alertPageRes.getResponse().getContentAsString())
                .path("data").path("records").get(0).path("id").asText();

        mockMvc.perform(put("/sup/alert/" + alertId + "/handle")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"RESOLVED\",\"handleNote\":\"已核查并完成整改\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RESOLVED"));

        MvcResult alertExportRes = mockMvc.perform(get("/sup/alert/export").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(alertExportRes.getResponse().getContentType().contains("spreadsheetml"));

        // 5. 真实 PG 触发器 CDC 端到端验证：启停触发器 -> 实时捕获并自动清理
        mockMvc.perform(put("/sup/cdc/sup_src_user/status")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.runStatus").value("RUNNING"));
        mockMvc.perform(post("/sup/cdc/sup_src_user/poll-now").header("satoken", adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(put("/sup/cdc/sup_src_user/status")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.runStatus").value("STOPPED"));

        // 清理前序测试规则，隔离测试规则级「自动解除」端到端闭环
        mockMvc.perform(delete("/sup/rule/" + whRuleId).header("satoken", adminToken)).andExpect(status().isOk());

        // 6. 规则级「自动解除」端到端验证：CDC 恢复自动解除 + 冷却期重置 + 定时 SQL 巡检复查自动解除
        MvcResult autoCdcRuleRes = mockMvc.perform(post("/sup/rule/save")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ruleCode\":\"rule_ar_cdc_" + tag + "\",\"ruleName\":\"金额超限自动解除测试\","
                                + "\"ruleType\":\"CDC_CONDITION\",\"sourceId\":\"" + whSrcId + "\",\"opTypes\":\"UPDATE\","
                                + "\"configJson\":\"{\\\"logic\\\":\\\"AND\\\",\\\"conditions\\\":[{\\\"field\\\":\\\"amount\\\",\\\"operator\\\":\\\"GT\\\",\\\"value\\\":\\\"5000\\\"}]}\","
                                + "\"severity\":\"ORANGE\",\"silenceMinutes\":10,\"autoResolve\":true,"
                                + "\"resolveExpr\":\"#num(after['amount']) <= 5000\",\"notifyInApp\":false,\"enabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.autoResolve").value(true))
                .andReturn();
        String autoCdcRuleId = objectMapper.readTree(autoCdcRuleRes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        String arPk = "AR-" + tag;
        // 触发异常 -> 产生 OPEN 预警
        mockMvc.perform(post("/sup/cdc/webhook/" + whCode)
                        .header("X-Cdc-Secret", whSecret)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"opType\":\"UPDATE\",\"pkValue\":\"" + arPk + "\",\"before\":{\"amount\":1000},\"after\":{\"amount\":8800}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.matchedRuleCount").value(greaterThanOrEqualTo(1)));

        // 同主键恢复正常 -> 自动解除为 AUTO_RESOLVED
        mockMvc.perform(post("/sup/cdc/webhook/" + whCode)
                        .header("X-Cdc-Secret", whSecret)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"opType\":\"UPDATE\",\"pkValue\":\"" + arPk + "\",\"before\":{\"amount\":8800},\"after\":{\"amount\":3200}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.matchedRuleCount").value(0));

        mockMvc.perform(get("/sup/alert/page")
                        .param("keyword", arPk)
                        .param("status", "AUTO_RESOLVED")
                        .header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.records[0].status").value("AUTO_RESOLVED"))
                .andExpect(jsonPath("$.data.records[0].handlerName").value("系统自动"));

        // 定时 SQL 巡检自动解除验证
        MvcResult autoSqlRuleRes = mockMvc.perform(post("/sup/rule/save")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ruleCode\":\"rule_ar_sql_" + tag + "\",\"ruleName\":\"SQL巡检自动解除测试\","
                                + "\"ruleType\":\"SQL_SCHEDULE\",\"dsId\":\"DEFAULT\","
                                + "\"configJson\":\"{\\\"sql\\\":\\\"SELECT 1 AS cnt\\\",\\\"thresholdMode\\\":\\\"ROW_COUNT_GT\\\",\\\"thresholdValue\\\":0}\","
                                + "\"severity\":\"YELLOW\",\"silenceMinutes\":10,\"autoResolve\":true,\"notifyInApp\":false,\"enabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.autoResolve").value(true))
                .andReturn();
        String autoSqlRuleId = objectMapper.readTree(autoSqlRuleRes.getResponse().getContentAsString())
                .path("data").path("id").asText();

        // 首次巡检命中 -> 产生预警
        mockMvc.perform(post("/sup/rule/" + autoSqlRuleId + "/run-sql").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.matched").value(true));

        // 改为返回 0 行模拟异常恢复 -> 再次巡检自动解除预警
        mockMvc.perform(put("/sup/rule/update")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"" + autoSqlRuleId + "\",\"ruleCode\":\"rule_ar_sql_" + tag + "\",\"ruleName\":\"SQL巡检自动解除测试\","
                                + "\"ruleType\":\"SQL_SCHEDULE\",\"dsId\":\"DEFAULT\","
                                + "\"configJson\":\"{\\\"sql\\\":\\\"SELECT 1 AS cnt WHERE 1 = 0\\\",\\\"thresholdMode\\\":\\\"ROW_COUNT_GT\\\",\\\"thresholdValue\\\":0}\","
                                + "\"severity\":\"YELLOW\",\"silenceMinutes\":10,\"autoResolve\":true,\"notifyInApp\":false,\"enabled\":true}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/sup/rule/" + autoSqlRuleId + "/run-sql").header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.matched").value(false));

        mockMvc.perform(get("/sup/alert/page")
                        .param("keyword", "SQL巡检自动解除测试")
                        .param("status", "AUTO_RESOLVED")
                        .header("satoken", adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.records[0].status").value("AUTO_RESOLVED"));

        // 清理测试规则与采集源
        mockMvc.perform(delete("/sup/rule/" + autoCdcRuleId).header("satoken", adminToken)).andExpect(status().isOk());
        mockMvc.perform(delete("/sup/rule/" + autoSqlRuleId).header("satoken", adminToken)).andExpect(status().isOk());
        mockMvc.perform(delete("/sup/cdc/events/clean").param("sourceId", whSrcId).header("satoken", adminToken)).andExpect(status().isOk());
        mockMvc.perform(delete("/sup/cdc/" + whSrcId).header("satoken", adminToken)).andExpect(status().isOk());

        mockMvc.perform(post("/user/logout").header("satoken", adminToken)).andExpect(status().isOk());
    }

    @Test
    void shouldSupportLstabOptionsSummaryAndSafeSingleTableCrud() throws Exception {
        String adminToken = loginAs("admin", "1");
        String tag = String.valueOf(System.currentTimeMillis() % 100000);
        String listCode = "test:cfg_crud_" + tag;
        String createdResId = null;
        String createdTabId = null;
        String createdRowPk = null;

        try {
            // 1. 下拉选项接口（供菜单关联 /table?key=xxx 使用）
            mockMvc.perform(get("/cmpt/lstab/options").header("satoken", adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andExpect(jsonPath("$.data.length()").value(greaterThanOrEqualTo(1)));

            // 2. 未开启 allowWrite 的既有模型拒绝运行时写入
            mockMvc.perform(post("/cmpt/lstab/runtime/save")
                            .header("satoken", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"listCode\":\"demo:user:list\",\"data\":{\"username\":\"bad\"}}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(403));

            // 3. 动态引入临时物理表 sys_config 并创建可写 + 表尾汇总列表模型（用完即删，不依赖备用表种子）
            MvcResult importRes = mockMvc.perform(post("/cmpt/resource/import-table")
                            .header("satoken", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"dsId\":\"DEFAULT\",\"tableName\":\"sys_config\",\"resCode\":\"table:test_cfg_" + tag + "\",\"resName\":\"参数单表测试资源\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andReturn();
            createdResId = objectMapper.readTree(importRes.getResponse().getContentAsString())
                    .path("data").path("resource").path("id").asText();

            String saveModelBody = """
                    {
                      "listCode": "%s",
                      "listName": "参数单表维护测试",
                      "resId": "%s",
                      "rowKey": "id",
                      "showSearch": true,
                      "showPager": true,
                      "enableExport": true,
                      "allowWrite": true,
                      "showSummary": true,
                      "columns": [
                        {"fieldName":"config_name","label":"参数名称","visible":true,"detailVisible":true,"formVisible":true,"formRequired":true,"formReadonly":false,"formControlType":"INPUT","summaryType":""},
                        {"fieldName":"config_key","label":"参数键名","visible":true,"detailVisible":true,"formVisible":true,"formRequired":true,"formReadonly":true,"formControlType":"INPUT","summaryType":"COUNT"},
                        {"fieldName":"config_value","label":"参数键值","visible":true,"detailVisible":true,"formVisible":true,"formRequired":true,"formReadonly":false,"formControlType":"INPUT","summaryType":""},
                        {"fieldName":"remark","label":"说明","visible":true,"detailVisible":true,"formVisible":true,"formRequired":false,"formReadonly":false,"formControlType":"TEXTAREA","summaryType":""}
                      ],
                      "queryFields": [
                        {"fieldName":"config_key","label":"参数键名","visible":true,"queryOp":"EQ","controlType":"INPUT"}
                      ],
                      "filters": [],
                      "actions": [
                        {"actionCode":"create","actionName":"新增","position":"TOOLBAR","btnType":"primary","actionType":"OPEN_CREATE"},
                        {"actionCode":"detail","actionName":"详情","position":"ROW","btnType":"primary","actionType":"OPEN_DETAIL"},
                        {"actionCode":"edit","actionName":"编辑","position":"ROW","btnType":"primary","actionType":"OPEN_EDIT"},
                        {"actionCode":"delete","actionName":"删除","position":"ROW","btnType":"danger","actionType":"DELETE_ROW"}
                      ],
                      "rules": []
                    }
                    """.formatted(listCode, createdResId);

            MvcResult tabRes = mockMvc.perform(post("/cmpt/lstab/save")
                            .header("satoken", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(saveModelBody))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andExpect(jsonPath("$.data.allowWrite").value(true))
                    .andExpect(jsonPath("$.data.showSummary").value(true))
                    .andReturn();
            createdTabId = objectMapper.readTree(tabRes.getResponse().getContentAsString()).path("data").path("id").asText();

            // 4. 运行时读取配置
            mockMvc.perform(get("/cmpt/lstab/runtime/config/" + listCode).header("satoken", adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.allowWrite").value(true))
                    .andExpect(jsonPath("$.data.showSummary").value(true));

            // 5. 运行时单表新增
            String cfgKey = "lstab.test.key." + tag;
            MvcResult insertRes = mockMvc.perform(post("/cmpt/lstab/runtime/save")
                            .header("satoken", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"listCode\":\"" + listCode + "\",\"data\":{\"config_name\":\"低代码单表测试\",\"config_key\":\"" + cfgKey + "\",\"config_value\":\"v1\",\"remark\":\"init\"}}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andReturn();
            createdRowPk = objectMapper.readTree(insertRes.getResponse().getContentAsString()).path("data").path("pkValue").asText();
            assertTrue(createdRowPk != null && !createdRowPk.isBlank());

            // 6. 运行时查询 + 全量合计行校验
            mockMvc.perform(post("/cmpt/lstab/runtime/data")
                            .header("satoken", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"listCode\":\"" + listCode + "\",\"pageNum\":1,\"pageSize\":10,\"queryParams\":{\"config_key\":\"" + cfgKey + "\"}}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.total").value(1))
                    .andExpect(jsonPath("$.data.summary.config_key").value(1))
                    .andExpect(jsonPath("$.data.records[0].config_value").value("v1"));

            // 7. 运行时单表更新（readonly 字段 config_key 不应被修改）
            mockMvc.perform(put("/cmpt/lstab/runtime/update")
                            .header("satoken", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"listCode\":\"" + listCode + "\",\"pkValue\":\"" + createdRowPk + "\",\"data\":{\"config_key\":\"hacked\",\"config_value\":\"v2\",\"remark\":\"updated\"}}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200));

            mockMvc.perform(post("/cmpt/lstab/runtime/data")
                            .header("satoken", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"listCode\":\"" + listCode + "\",\"pageNum\":1,\"pageSize\":10,\"queryParams\":{\"config_key\":\"" + cfgKey + "\"}}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.records[0].config_key").value(cfgKey))
                    .andExpect(jsonPath("$.data.records[0].config_value").value("v2"));

            // 8. 运行时单表删除
            mockMvc.perform(post("/cmpt/lstab/runtime/delete")
                            .header("satoken", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"listCode\":\"" + listCode + "\",\"pkValues\":[\"" + createdRowPk + "\"]}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andExpect(jsonPath("$.data").value(1));
            createdRowPk = null;
        } finally {
            if (createdRowPk != null && !createdRowPk.isBlank()) {
                mockMvc.perform(post("/cmpt/lstab/runtime/delete")
                        .header("satoken", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"listCode\":\"" + listCode + "\",\"pkValue\":\"" + createdRowPk + "\"}"));
            }
            if (createdTabId != null && !createdTabId.isBlank()) {
                mockMvc.perform(delete("/cmpt/lstab/" + createdTabId).header("satoken", adminToken));
            }
            if (createdResId != null && !createdResId.isBlank()) {
                mockMvc.perform(delete("/cmpt/resource/" + createdResId).header("satoken", adminToken));
            }
            mockMvc.perform(post("/user/logout").header("satoken", adminToken));
        }
    }

    @Test
    void shouldSupportAdvancedMenuFeatures() throws Exception {
        String adminToken = loginAs("admin", "1");
        String suffix = String.valueOf(System.currentTimeMillis() % 100000);
        String modCode = "adv_" + suffix;
        String modId = null;
        String dirId = null;
        String iframeId = null;
        String extId = null;
        String hiddenId = null;

        try {
            MvcResult modRes = mockMvc.perform(post("/sys/menu/module/save")
                            .header("satoken", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"moduleCode\":\"" + modCode + "\",\"moduleName\":\"高级菜单测试\",\"sortNo\":99}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andReturn();
            modId = objectMapper.readTree(modRes.getResponse().getContentAsString()).path("data").path("id").asText();

            // 1. 目录（showParent=false, redirect, extraIcon）
            MvcResult dirRes = mockMvc.perform(post("/sys/menu/save")
                            .header("satoken", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"moduleCode\":\"" + modCode + "\",\"parentId\":\"0\",\"menuType\":\"M\",\"menuName\":\"外部集成\",\"icon\":\"Link\",\"showParent\":false,\"redirect\":\"/home\",\"extraIcon\":\"NEW\",\"sortNo\":1}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andReturn();
            dirId = objectMapper.readTree(dirRes.getResponse().getContentAsString()).path("data").asText();

            // 2. 内嵌 IFRAME 菜单：非法协议应被拦截，合法 HTTPS 自动补全 /iframe/{id}
            mockMvc.perform(post("/sys/menu/save")
                            .header("satoken", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"moduleCode\":\"" + modCode + "\",\"parentId\":\"" + dirId + "\",\"menuType\":\"C\",\"menuName\":\"非法内嵌\",\"openMode\":\"IFRAME\",\"frameSrc\":\"javascript:alert(1)\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(400));

            MvcResult iframeRes = mockMvc.perform(post("/sys/menu/save")
                            .header("satoken", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"moduleCode\":\"" + modCode + "\",\"parentId\":\"" + dirId + "\",\"menuType\":\"C\",\"menuName\":\"文档内嵌\",\"openMode\":\"IFRAME\",\"frameSrc\":\"https://cn.vuejs.org/\",\"frameLoading\":true,\"fixedTag\":true,\"extraIcon\":\"HOT\",\"enterTransition\":\"fade-up\",\"leaveTransition\":\"fade\",\"sortNo\":1}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andReturn();
            iframeId = objectMapper.readTree(iframeRes.getResponse().getContentAsString()).path("data").asText();

            // 3. 外链菜单（BLANK）与隐藏页（visible=false, activePath, keepAlive=false, hiddenTag=true）
            MvcResult extRes = mockMvc.perform(post("/sys/menu/save")
                            .header("satoken", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"moduleCode\":\"" + modCode + "\",\"parentId\":\"" + dirId + "\",\"menuType\":\"C\",\"menuName\":\"官网外链\",\"path\":\"https://element-plus.org\",\"openMode\":\"BLANK\",\"sortNo\":2}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andReturn();
            extId = objectMapper.readTree(extRes.getResponse().getContentAsString()).path("data").asText();

            MvcResult hiddenRes = mockMvc.perform(post("/sys/menu/save")
                            .header("satoken", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"moduleCode\":\"" + modCode + "\",\"parentId\":\"" + dirId + "\",\"menuType\":\"C\",\"menuName\":\"详情隐藏页\",\"path\":\"/demo/detail\",\"visible\":false,\"activePath\":\"/home\",\"keepAlive\":false,\"hiddenTag\":true,\"sortNo\":3}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andReturn();
            hiddenId = objectMapper.readTree(hiddenRes.getResponse().getContentAsString()).path("data").asText();

            // 4. 校验 user-tree 返回全部新字段与隐藏页元数据
            mockMvc.perform(get("/sys/menu/user-tree").param("moduleCode", modCode).header("satoken", adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andExpect(jsonPath("$.data[0].showParent").value(false))
                    .andExpect(jsonPath("$.data[0].redirect").value("/home"))
                    .andExpect(jsonPath("$.data[0].extraIcon").value("NEW"))
                    .andExpect(jsonPath("$.data[0].children[0].path").value("/iframe/" + iframeId))
                    .andExpect(jsonPath("$.data[0].children[0].frameSrc").value("https://cn.vuejs.org/"))
                    .andExpect(jsonPath("$.data[0].children[0].frameLoading").value(true))
                    .andExpect(jsonPath("$.data[0].children[0].fixedTag").value(true))
                    .andExpect(jsonPath("$.data[0].children[0].enterTransition").value("fade-up"))
                    .andExpect(jsonPath("$.data[0].children[2].visible").value(false))
                    .andExpect(jsonPath("$.data[0].children[2].activePath").value("/home"))
                    .andExpect(jsonPath("$.data[0].children[2].keepAlive").value(false))
                    .andExpect(jsonPath("$.data[0].children[2].hiddenTag").value(true));
        } finally {
            if (hiddenId != null && !hiddenId.isBlank()) {
                mockMvc.perform(delete("/sys/menu/" + hiddenId).header("satoken", adminToken));
            }
            if (extId != null && !extId.isBlank()) {
                mockMvc.perform(delete("/sys/menu/" + extId).header("satoken", adminToken));
            }
            if (iframeId != null && !iframeId.isBlank()) {
                mockMvc.perform(delete("/sys/menu/" + iframeId).header("satoken", adminToken));
            }
            if (dirId != null && !dirId.isBlank()) {
                mockMvc.perform(delete("/sys/menu/" + dirId).header("satoken", adminToken));
            }
            if (modId != null && !modId.isBlank()) {
                mockMvc.perform(delete("/sys/menu/module/" + modId).header("satoken", adminToken));
            }
            mockMvc.perform(post("/user/logout").header("satoken", adminToken));
        }
    }

    @Test
    void shouldSupportPostCrudAndUserPostAssociation() throws Exception {
        String adminToken = loginAs("admin", "1");
        String suffix = String.valueOf(System.currentTimeMillis() % 100000);
        String postCode = "POST_T_" + suffix;
        String postId = null;
        String userId = null;
        try {
            // 1. 查询岗位列表与下拉选项
            mockMvc.perform(get("/sys/post/options").header("satoken", adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andExpect(jsonPath("$.data.length()").value(greaterThanOrEqualTo(4)));

            // 2. 新增与编辑岗位
            MvcResult saveRes = mockMvc.perform(post("/sys/post/save")
                            .header("satoken", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"postCode\":\"" + postCode + "\",\"postName\":\"架构师岗\",\"sortNo\":15,\"remark\":\"集成测试\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andExpect(jsonPath("$.data.postCode").value(postCode))
                    .andReturn();
            postId = objectMapper.readTree(saveRes.getResponse().getContentAsString()).path("data").path("id").asText();

            mockMvc.perform(put("/sys/post/update")
                            .header("satoken", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"id\":\"" + postId + "\",\"postCode\":\"" + postCode + "\",\"postName\":\"首席架构师\",\"sortNo\":12}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.postName").value("首席架构师"));

            // 3. 新建用户并绑定岗位，校验分页返回 postIds/postNames，且已绑定岗位不可直接删除
            String uname = "upost_" + suffix;
            MvcResult userRes = mockMvc.perform(post("/sys/user/save")
                            .header("satoken", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\":\"" + uname + "\",\"realName\":\"岗位测试员\",\"orgId\":\"100001\",\"postIds\":[\"" + postId + "\"]}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andReturn();
            userId = objectMapper.readTree(userRes.getResponse().getContentAsString()).path("data").asText();

            mockMvc.perform(get("/sys/user/page").param("username", uname).header("satoken", adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.records[0].postIds[0]").value(postId))
                    .andExpect(jsonPath("$.data.records[0].postNames[0]").value("首席架构师"));

            mockMvc.perform(delete("/sys/post/" + postId).header("satoken", adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(400));
        } finally {
            if (userId != null && !userId.isBlank()) {
                mockMvc.perform(delete("/sys/user/" + userId).header("satoken", adminToken));
            }
            if (postId != null && !postId.isBlank()) {
                mockMvc.perform(delete("/sys/post/" + postId).header("satoken", adminToken))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.code").value(200));
            }
            mockMvc.perform(post("/user/logout").header("satoken", adminToken));
        }
    }

    @Test
    void shouldPreviewAndDownloadCodegenZipFromTableResource() throws Exception {
        String adminToken = loginAs("admin", "1");
        try {
            MvcResult listRes = mockMvc.perform(get("/cmpt/resource/page")
                            .param("resType", "TABLE")
                            .param("pageSize", "10")
                            .header("satoken", adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andReturn();
            JsonNode records = objectMapper.readTree(listRes.getResponse().getContentAsString()).path("data").path("records");
            assertTrue(records.size() > 0, "应至少存在一条物理表资源用于代码生成测试");
            String resId = records.get(0).path("id").asText();

            mockMvc.perform(post("/cmpt/resource/" + resId + "/codegen/preview")
                            .header("satoken", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"packageName\":\"com.slimadmin.demo\",\"moduleName\":\"demo\",\"className\":\"SampleOrder\",\"businessName\":\"示例订单\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andExpect(jsonPath("$.data.className").value("SampleOrder"))
                    .andExpect(jsonPath("$.data.files.length()").value(7));

            MvcResult zipRes = mockMvc.perform(post("/cmpt/resource/" + resId + "/codegen/zip")
                            .header("satoken", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"packageName\":\"com.slimadmin.demo\",\"moduleName\":\"demo\",\"className\":\"SampleOrder\"}"))
                    .andExpect(status().isOk())
                    .andReturn();
            byte[] zipBytes = zipRes.getResponse().getContentAsByteArray();
            assertTrue(zipBytes.length > 500, "ZIP 包体应非空");
            int entryCount = 0;
            try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
                ZipEntry entry;
                while ((entry = zis.getNextEntry()) != null) {
                    assertTrue(entry.getName().length() > 0);
                    entryCount++;
                }
            }
            assertEquals(7, entryCount, "ZIP 包应包含 7 个前后端与 SQL 文件");
        } finally {
            mockMvc.perform(post("/user/logout").header("satoken", adminToken));
        }
    }

    @Test
    void shouldSupportExternalAuthProviderExtensionPoint() throws Exception {
        // 1. 外部认证渠道查询为公开接口（无需登录）
        mockMvc.perform(get("/user/auth/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        // 2. 默认关闭状态下调用 SSO 渠道应返回 403
        mockMvc.perform(post("/user/auth/external/sso")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ticket\":\"invalid.sig\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403));

        // 3. 临时开启内置 SSO Provider，用合法 HMAC-SHA256 票据完成真实签发登录并验证 token
        boolean prevEnabled = externalAuthProperties.getSso().isEnabled();
        String prevSecret = externalAuthProperties.getSso().getSecret();
        String issuedToken = null;
        try {
            externalAuthProperties.getSso().setEnabled(true);
            externalAuthProperties.getSso().setSecret("test-sso-shared-secret-2026");

            mockMvc.perform(get("/user/auth/providers"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data[0].code").value("sso"));

            String ticket = SsoTokenAuthProvider.signTicket("admin", Instant.now().getEpochSecond(), "test-sso-shared-secret-2026");
            MvcResult ssoRes = mockMvc.perform(post("/user/auth/external/sso")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"ticket\":\"" + ticket + "\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andExpect(jsonPath("$.data.username").value("admin"))
                    .andReturn();
            issuedToken = objectMapper.readTree(ssoRes.getResponse().getContentAsString()).path("data").path("token").asText();
            assertNotNull(issuedToken);

            mockMvc.perform(get("/user/info").header("satoken", issuedToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.username").value("admin"));
        } finally {
            externalAuthProperties.getSso().setEnabled(prevEnabled);
            externalAuthProperties.getSso().setSecret(prevSecret);
            if (issuedToken != null && !issuedToken.isBlank()) {
                mockMvc.perform(post("/user/logout").header("satoken", issuedToken));
            }
        }
    }

    @Test
    void shouldSupportUnifiedMessageCenterAndNotifyChannels() throws Exception {
        String adminToken = loginAs("admin", "1");
        String suffix = String.valueOf(System.currentTimeMillis() % 100000);
        String createdChannelId = null;
        String createdMessageId = null;
        String createdLogId = null;
        try {
            // 1. 内置默认站内信通道应存在，且不允许删除
            mockMvc.perform(get("/sys/notify/channel/page").header("satoken", adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(1)));

            mockMvc.perform(delete("/sys/notify/channel/ch_in_app_default").header("satoken", adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(400));

            // 2. 不支持的通道类型（如钉钉/企微）当前应明确拒绝
            mockMvc.perform(post("/sys/notify/channel/save")
                            .header("satoken", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"channelCode\":\"dd_" + suffix + "\",\"channelName\":\"钉钉测试\",\"channelType\":\"DINGTALK\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(400));

            // 3. 新增通用回调通道、编辑并切换启停状态
            MvcResult chRes = mockMvc.perform(post("/sys/notify/channel/save")
                            .header("satoken", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"channelCode\":\"cb_" + suffix + "\",\"channelName\":\"测试回调通道\",\"channelType\":\"WEBHOOK\",\"webhookUrl\":\"https://127.0.0.1/hook\",\"webhookSecret\":\"sec123\",\"enabled\":false,\"isDefault\":false}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andExpect(jsonPath("$.data.hasSecret").value(true))
                    .andReturn();
            createdChannelId = objectMapper.readTree(chRes.getResponse().getContentAsString()).path("data").path("id").asText();

            mockMvc.perform(put("/sys/notify/channel/" + createdChannelId + "/status")
                            .header("satoken", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"enabled\":true}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.enabled").value(true));

            // 4. 向内置站内信通道发送测试消息 -> 自动写入我的消息与发送日志
            String testTitle = "统一消息测试_" + suffix;
            mockMvc.perform(post("/sys/notify/channel/ch_in_app_default/test")
                            .header("satoken", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"title\":\"" + testTitle + "\",\"content\":\"连通性验证内容\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andExpect(jsonPath("$.data.success").value(true));

            // 5. 查询我的消息摘要、分页、标为已读并删除
            mockMvc.perform(get("/sys/message/summary").header("satoken", adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andExpect(jsonPath("$.data.unreadCount").value(greaterThanOrEqualTo(1)));

            MvcResult msgPageRes = mockMvc.perform(get("/sys/message/page")
                            .header("satoken", adminToken)
                            .param("keyword", testTitle)
                            .param("readStatus", "UNREAD"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.total").value(1))
                    .andReturn();
            createdMessageId = objectMapper.readTree(msgPageRes.getResponse().getContentAsString())
                    .path("data").path("records").path(0).path("id").asText();

            mockMvc.perform(post("/sys/message/" + createdMessageId + "/read").header("satoken", adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200));

            mockMvc.perform(delete("/sys/message/" + createdMessageId).header("satoken", adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200));
            createdMessageId = null;

            // 6. 验证发送日志已落库且可按关键词检索与删除
            MvcResult logRes = mockMvc.perform(get("/sys/notify/log/page")
                            .header("satoken", adminToken)
                            .param("keyword", testTitle)
                            .param("status", "SUCCESS"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.total").value(greaterThanOrEqualTo(1)))
                    .andReturn();
            createdLogId = objectMapper.readTree(logRes.getResponse().getContentAsString())
                    .path("data").path("records").path(0).path("id").asText();

            mockMvc.perform(delete("/sys/notify/log/" + createdLogId).header("satoken", adminToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200));
            createdLogId = null;
        } finally {
            if (createdMessageId != null && !createdMessageId.isBlank()) {
                mockMvc.perform(delete("/sys/message/" + createdMessageId).header("satoken", adminToken));
            }
            if (createdLogId != null && !createdLogId.isBlank()) {
                mockMvc.perform(delete("/sys/notify/log/" + createdLogId).header("satoken", adminToken));
            }
            if (createdChannelId != null && !createdChannelId.isBlank()) {
                mockMvc.perform(delete("/sys/notify/channel/" + createdChannelId).header("satoken", adminToken));
            }
            mockMvc.perform(post("/user/logout").header("satoken", adminToken));
        }
    }

}
