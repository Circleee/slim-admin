package com.slimadmin.cmpt.service;

import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.cmpt.domain.CmptLstabEntity;
import com.slimadmin.cmpt.domain.CmptLstabFieldEntity;
import com.slimadmin.cmpt.domain.CmptLstabFilterEntity;
import com.slimadmin.cmpt.domain.CmptLstabRuleEntity;
import com.slimadmin.cmpt.domain.CmptResourceEntity;
import com.slimadmin.cmpt.domain.CmptResourceFieldEntity;
import com.slimadmin.cmpt.mapper.CmptLstabFilterMapper;
import com.slimadmin.cmpt.mapper.CmptLstabRuleMapper;
import com.slimadmin.cmpt.service.LsTabRuntimeService.FilterCondition;
import com.slimadmin.cmpt.service.LsTabSchemaResolver.QuerySchema;
import com.slimadmin.cmpt.service.LsTabSqlBuilder.PreparedQuery;
import com.slimadmin.system.domain.SysRoleEntity;
import com.slimadmin.system.mapper.SysOrgMapper;
import com.slimadmin.system.service.DynamicDataSourceManager;
import com.slimadmin.system.service.DynamicDataSourceManager.DatasourceConfigLookup;
import com.slimadmin.system.service.SystemCacheService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LsTabSqlBuilderTest {

    private CmptLstabFilterMapper filterMapper;
    private CmptLstabRuleMapper ruleMapper;
    private SysUserMapper userMapper;
    private SysOrgMapper orgMapper;
    private SystemCacheService cacheService;
    private DynamicDataSourceManager dsManager;
    private LsTabSchemaResolver schemaResolver;
    private LsTabSqlBuilder sqlBuilder;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        filterMapper = mock(CmptLstabFilterMapper.class);
        ruleMapper = mock(CmptLstabRuleMapper.class);
        userMapper = mock(SysUserMapper.class);
        orgMapper = mock(SysOrgMapper.class);
        cacheService = mock(SystemCacheService.class);
        ObjectProvider<DatasourceConfigLookup> lookupProvider = mock(ObjectProvider.class);
        when(lookupProvider.getIfAvailable()).thenReturn(null);
        dsManager = new DynamicDataSourceManager(mock(DataSource.class), lookupProvider);
        schemaResolver = mock(LsTabSchemaResolver.class);
        sqlBuilder = new LsTabSqlBuilder(
                filterMapper, ruleMapper, userMapper, orgMapper, cacheService, dsManager, schemaResolver
        );
    }

    @Test
    void prepareQueryShouldStripSensitiveColumnsAndBindParameterizedFilters() {
        when(ruleMapper.selectList(any())).thenReturn(List.of());

        CmptLstabFilterEntity preset = new CmptLstabFilterEntity();
        preset.setId("f_active");
        preset.setConditionsJson("[{\"field\":\"disabled\",\"op\":\"EQ\",\"value\":\"false\"}]");
        when(filterMapper.selectList(any())).thenReturn(List.of(preset));
        when(schemaResolver.parseFilterConditions(preset.getConditionsJson()))
                .thenReturn(List.of(new FilterCondition("disabled", "EQ", "false")));

        QuerySchema schema = buildUserSchema();
        Map<String, Object> queryParams = new LinkedHashMap<>();
        queryParams.put("username", "alice");
        queryParams.put("amount", "128.50");
        queryParams.put("create_time", List.of("2026-01-01", "2026-01-31"));
        queryParams.put("unlisted_field", "ignored");

        PreparedQuery pq = sqlBuilder.prepareQuery(
                schema,
                queryParams,
                List.of("f_active"),
                "create_time",
                "descending",
                Map.of(),
                buildUser("u_1", "alice", "org_10")
        );

        assertEquals("\"slim_admin\".\"sys_user\" _t", pq.baseFrom());
        // 投影必须剔除 password_hash 与 secret_key 等敏感列
        assertFalse(pq.projection().contains("password_hash"));
        assertFalse(pq.projection().contains("secret_key"));
        assertTrue(pq.projection().contains("_t.\"id\""));
        assertTrue(pq.projection().contains("_t.\"username\""));

        // PostgreSQL 走 ILIKE 参数化绑定，无拼接值
        assertTrue(pq.whereClause().contains("CAST(_t.\"username\" AS TEXT) ILIKE :p_0"));
        assertEquals("%alice%", pq.params().getValue("p_0"));
        assertEquals(new BigDecimal("128.50"), pq.params().getValue("p_1"));
        assertEquals(Timestamp.valueOf(LocalDateTime.of(2026, 1, 1, 0, 0, 0)), pq.params().getValue("p_2"));
        assertEquals(Timestamp.valueOf(LocalDateTime.of(2026, 1, 31, 23, 59, 59)), pq.params().getValue("p_3"));
        assertEquals(Boolean.FALSE, pq.params().getValue("p_4"));
        assertEquals(" ORDER BY _t.\"create_time\" DESC", pq.orderClause());
    }

    @Test
    void prepareQueryShouldIgnoreDisallowedSortFieldToPreventInjection() {
        when(ruleMapper.selectList(any())).thenReturn(List.of());
        QuerySchema schema = buildUserSchema();

        PreparedQuery pq = sqlBuilder.prepareQuery(
                schema,
                Map.of(),
                List.of(),
                "username; DROP TABLE sys_user--",
                "ASC",
                Map.of(),
                buildUser("u_1", "alice", "org_10")
        );
        assertEquals("", pq.orderClause());
    }

    @Test
    void dataPermissionShouldEnforceOwnOrgSelfAndBlockUnmatchedRoles() {
        QuerySchema schema = buildUserSchema();
        SysUserEntity user = buildUser("u_9", "bob", "org_20");

        SysRoleEntity normalRole = new SysRoleEntity();
        normalRole.setId("r_staff");
        normalRole.setRoleCode("ROLE_STAFF");
        when(schemaResolver.loadUserActiveRoles("u_9")).thenReturn(List.of(normalRole));

        // 1. 角色未命中任何规则且无默认兜底规则 -> 1 = 0 阻断
        CmptLstabRuleEntity otherRoleRule = new CmptLstabRuleEntity();
        otherRoleRule.setId("rule_mgr");
        otherRoleRule.setRuleName("主管本机构");
        otherRoleRule.setRoleId("r_manager");
        otherRoleRule.setDataScope("3");
        otherRoleRule.setPriority(10);
        when(ruleMapper.selectList(any())).thenReturn(List.of(otherRoleRule));

        PreparedQuery blocked = sqlBuilder.prepareQuery(schema, Map.of(), List.of(), null, null, Map.of(), user);
        assertTrue(blocked.dataScopeEval().denyAll());
        assertTrue(blocked.whereClause().contains("1 = 0"));

        // 2. 命中高优规则（dataScope = 5 仅本人，列为 create_by 时同时匹配 id 与 username）
        CmptLstabRuleEntity lowPrioRule = new CmptLstabRuleEntity();
        lowPrioRule.setId("rule_org");
        lowPrioRule.setRuleName("低优本机构");
        lowPrioRule.setRoleId("r_staff");
        lowPrioRule.setDataScope("3");
        lowPrioRule.setOrgColumn("org_id");
        lowPrioRule.setPriority(5);

        CmptLstabRuleEntity highPrioSelfRule = new CmptLstabRuleEntity();
        highPrioSelfRule.setId("rule_self");
        highPrioSelfRule.setRuleName("高优仅本人");
        highPrioSelfRule.setRoleId("r_staff");
        highPrioSelfRule.setDataScope("5");
        highPrioSelfRule.setUserColumn("create_by");
        highPrioSelfRule.setPriority(20);

        when(ruleMapper.selectList(any())).thenReturn(List.of(highPrioSelfRule, lowPrioRule));

        PreparedQuery selfScoped = sqlBuilder.prepareQuery(schema, Map.of(), List.of(), null, null, Map.of(), user);
        assertFalse(selfScoped.dataScopeEval().denyAll());
        assertEquals(List.of("高优仅本人"), selfScoped.dataScopeEval().matchedRuleNames());
        assertTrue(selfScoped.whereClause().contains("_t.\"create_by\" IN (:dp_0)"));
        assertEquals(List.of("u_9", "bob"), selfScoped.params().getValue("dp_0"));

        // 3. 超级管理员自动放行全部数据
        SysRoleEntity adminRole = new SysRoleEntity();
        adminRole.setId("1");
        adminRole.setRoleCode("ROLE_ADMIN");
        when(schemaResolver.loadUserActiveRoles("u_9")).thenReturn(List.of(adminRole));

        PreparedQuery adminScoped = sqlBuilder.prepareQuery(schema, Map.of(), List.of(), null, null, Map.of(), user);
        assertTrue(adminScoped.dataScopeEval().bypassed());
        assertEquals("", adminScoped.whereClause());
    }

    private static SysUserEntity buildUser(String id, String username, String orgId) {
        SysUserEntity u = new SysUserEntity();
        u.setId(id);
        u.setUsername(username);
        u.setOrgId(orgId);
        return u;
    }

    private static QuerySchema buildUserSchema() {
        CmptLstabEntity tab = new CmptLstabEntity();
        tab.setId("tab_user");
        tab.setListCode("user_list");
        tab.setRowKey("id");

        CmptResourceEntity res = new CmptResourceEntity();
        res.setId("res_user");
        res.setDsId("DEFAULT");
        res.setResType("TABLE");
        res.setTableName("sys_user");

        Map<String, CmptResourceFieldEntity> resFieldMap = new LinkedHashMap<>();
        resFieldMap.put("id", resField("id", "STRING"));
        resFieldMap.put("username", resField("username", "STRING"));
        resFieldMap.put("amount", resField("amount", "NUMBER"));
        resFieldMap.put("disabled", resField("disabled", "BOOLEAN"));
        resFieldMap.put("create_time", resField("create_time", "DATETIME"));
        resFieldMap.put("org_id", resField("org_id", "STRING"));
        resFieldMap.put("create_by", resField("create_by", "STRING"));

        List<CmptLstabFieldEntity> cols = List.of(
                colField("username"),
                colField("password_hash"),
                colField("secret_key"),
                colField("amount"),
                colField("disabled")
        );

        Map<String, CmptLstabFieldEntity> queryMap = new LinkedHashMap<>();
        queryMap.put("username", queryField("username", "LIKE"));
        queryMap.put("amount", queryField("amount", "GTE"));
        queryMap.put("create_time", queryField("create_time", "BETWEEN"));

        Set<String> allowed = Set.of("id", "username", "amount", "disabled", "create_time", "org_id", "create_by");
        return new QuerySchema(tab, res, resFieldMap, cols, queryMap, allowed);
    }

    private static CmptResourceFieldEntity resField(String name, String dataType) {
        CmptResourceFieldEntity f = new CmptResourceFieldEntity();
        f.setFieldName(name);
        f.setDataType(dataType);
        return f;
    }

    private static CmptLstabFieldEntity colField(String name) {
        CmptLstabFieldEntity f = new CmptLstabFieldEntity();
        f.setFieldUsage("COLUMN");
        f.setFieldName(name);
        return f;
    }

    private static CmptLstabFieldEntity queryField(String name, String op) {
        CmptLstabFieldEntity f = new CmptLstabFieldEntity();
        f.setFieldUsage("QUERY");
        f.setFieldName(name);
        f.setQueryOp(op);
        return f;
    }
}
