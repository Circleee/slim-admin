package com.slimadmin.system.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.framework.datascope.DataScopePolicy;
import com.slimadmin.framework.datascope.DataScopeResolver;
import com.slimadmin.system.domain.SysOrgEntity;
import com.slimadmin.system.mapper.SysOrgMapper;
import com.slimadmin.system.mapper.SysPostMapper;
import com.slimadmin.system.mapper.SysRoleMapper;
import com.slimadmin.system.mapper.SysUserPostMapper;
import com.slimadmin.system.mapper.SysUserRoleMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SysUserServiceUnitTest {

    @BeforeAll
    static void initMybatisLambdaCache() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, SysUserEntity.class);
        TableInfoHelper.initTableInfo(assistant, SysOrgEntity.class);
    }

    @Mock
    private SysUserMapper sysUserMapper;

    @Mock
    private SysUserRoleMapper userRoleMapper;

    @Mock
    private SysRoleMapper roleMapper;

    @Mock
    private SysUserPostMapper userPostMapper;

    @Mock
    private SysPostMapper postMapper;

    @Mock
    private SysOrgMapper orgMapper;

    @Mock
    private SystemCacheService cacheService;

    @Mock
    private DataScopeResolver dataScopeResolver;

    @Mock
    private TransactionTemplate transactionTemplate;

    private SysUserService buildService() {
        return new SysUserService(
                sysUserMapper, userRoleMapper, roleMapper, userPostMapper, postMapper,
                orgMapper, cacheService, dataScopeResolver, transactionTemplate
        );
    }

    private SysUserEntity existingUser() {
        SysUserEntity u = new SysUserEntity();
        u.setId("u-100");
        u.setUsername("zhangsan");
        u.setRealName("张三");
        u.setOrgId("100001");
        u.setOrgCode("ORG-HQ");
        u.setOrgName("集团总部");
        u.setDisabled(false);
        return u;
    }

    @Test
    void updateUserShouldClearOrgWhenOrgIdIsBlankString() {
        SysUserEntity existing = existingUser();
        when(sysUserMapper.selectById("u-100")).thenReturn(existing);
        when(dataScopeResolver.resolveCurrentUserPolicy()).thenReturn(DataScopePolicy.all());

        SysUserService service = buildService();
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsString).thenReturn("1");

            service.updateUser(new SysUserService.UserSaveRequest(
                    "u-100", "zhangsan", "张三", null, null, null, null, "",
                    null, null, null, null, null
            ));
        }

        assertNull(existing.getOrgId());
        assertNull(existing.getOrgCode());
        assertNull(existing.getOrgName());
        verify(sysUserMapper).updateById(existing);
        verify(sysUserMapper).update(isNull(), any(LambdaUpdateWrapper.class));
    }

    @Test
    void updateUserShouldKeepOrgWhenOrgIdIsNullAndSwitchWhenValidOrgIdProvided() {
        SysUserEntity existing = existingUser();
        when(sysUserMapper.selectById("u-100")).thenReturn(existing);
        when(dataScopeResolver.resolveCurrentUserPolicy()).thenReturn(DataScopePolicy.all());

        SysUserService service = buildService();
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsString).thenReturn("1");

            // orgId = null：不修改机构
            service.updateUser(new SysUserService.UserSaveRequest(
                    "u-100", "zhangsan", "张三改名", null, null, null, null, null,
                    null, null, null, null, null
            ));
            assertEquals("100001", existing.getOrgId());
            verify(sysUserMapper, never()).update(isNull(), any(LambdaUpdateWrapper.class));

            // orgId = 有效机构 ID：切换机构
            SysOrgEntity targetOrg = new SysOrgEntity();
            targetOrg.setId("200001");
            targetOrg.setOrgCode("ORG-RD");
            targetOrg.setOrgName("研发中心");
            when(orgMapper.selectById("200001")).thenReturn(targetOrg);

            service.updateUser(new SysUserService.UserSaveRequest(
                    "u-100", "zhangsan", "张三改名", null, null, null, null, "200001",
                    null, null, null, null, null
            ));
            assertEquals("200001", existing.getOrgId());
            assertEquals("ORG-RD", existing.getOrgCode());
            assertEquals("研发中心", existing.getOrgName());
        }
    }
}
