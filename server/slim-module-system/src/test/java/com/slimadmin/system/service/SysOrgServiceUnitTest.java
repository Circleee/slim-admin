package com.slimadmin.system.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.framework.excel.SlimExcelUtil;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.system.domain.SysAreaEntity;
import com.slimadmin.system.domain.SysOrgEntity;
import com.slimadmin.system.mapper.SysAreaMapper;
import com.slimadmin.system.mapper.SysOrgMapper;
import com.slimadmin.system.mapper.SysRoleOrgMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.io.ByteArrayInputStream;
import java.sql.Connection;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SysOrgServiceUnitTest {

    @BeforeAll
    static void initMybatisLambdaCache() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, SysOrgEntity.class);
        TableInfoHelper.initTableInfo(assistant, SysAreaEntity.class);
    }

    @Mock
    private SysAreaMapper sysAreaMapper;

    @Mock
    private SysOrgMapper sysOrgMapper;

    @Mock
    private SysUserMapper sysUserMapper;

    @Mock
    private SysRoleOrgMapper sysRoleOrgMapper;

    @Mock
    private TransactionTemplate transactionTemplate;

    private SysOrgEntity org(String id, String parent, String ancestors) {
        SysOrgEntity org = new SysOrgEntity();
        org.setId(id);
        org.setOrgName(id);
        org.setOrgCode(id);
        org.setParentId(parent);
        org.setAncestors(ancestors);
        return org;
    }

    private SysOrgService.OrgSaveRequest request(String id, String parent) {
        return new SysOrgService.OrgSaveRequest(id, parent, id, id, null, null, null, null, null, null, null, null);
    }

    @Test
    void exportPaginatesWithinTheGlobalLimitWithoutLosingRow501() throws Exception {
        SysOrgService service = new SysOrgService(sysAreaMapper, sysOrgMapper, sysUserMapper, sysRoleOrgMapper, transactionTemplate);
        List<SysOrgEntity> rows = IntStream.rangeClosed(1, 501).mapToObj(index -> org("org" + index, "0", "0")).toList();
        when(sysOrgMapper.selectPage(any(), any())).thenAnswer(call -> {
            Page<SysOrgEntity> page = call.getArgument(0);
            int start = Math.toIntExact(page.offset());
            int end = Math.min(rows.size(), start + 500);
            page.setRecords(rows.subList(start, end));
            return page;
        });
        byte[] file = service.exportOrgs(null, null, null).bytes();
        var data = SlimExcelUtil.readXlsx(new ByteArrayInputStream(file));
        assertEquals(501, data.rows().size());
        assertEquals("org501", data.rows().get(500).get("机构编号"));
        verify(sysOrgMapper, times(2)).selectPage(any(), any());
    }

    @Test
    void rejectsMissingDisabledOrCyclicParentChainsBeforeWriting() {
        SysOrgService service = new SysOrgService(sysAreaMapper, sysOrgMapper, sysUserMapper, sysRoleOrgMapper, transactionTemplate);
        SysOrgEntity parent = org("A", "missing", "0");
        when(sysOrgMapper.selectById("missing")).thenReturn(null);
        when(sysOrgMapper.selectById("A")).thenReturn(parent);
        assertThrows(BusinessException.class, () -> service.saveOrg(request("D", "missing")));
        assertThrows(BusinessException.class, () -> service.saveOrg(request("D", "A")));
        parent.setParentId("A");
        assertThrows(BusinessException.class, () -> service.saveOrg(request("D", "A")));
        parent.setParentId("0");
        parent.setDisabled(true);
        assertThrows(BusinessException.class, () -> service.saveOrg(request("D", "A")));
        verify(sysOrgMapper, never()).insert(any(SysOrgEntity.class));
    }

    @Test
    void rebuildsPathsFromRealLinksEvenWhenStoredPrefixesAreWrong() {
        SysOrgService service = new SysOrgService(sysAreaMapper, sysOrgMapper, sysUserMapper, sysRoleOrgMapper, transactionTemplate);
        SysOrgEntity parent = org("P", "0", "0,stale");
        SysOrgEntity moved = org("A", "0", "0");
        SysOrgEntity child = org("B", "A", "0,bad");
        SysOrgEntity grandchild = org("C", "B", "0,bad,B");
        when(sysOrgMapper.selectById("P")).thenReturn(parent);
        when(sysOrgMapper.selectById("A")).thenReturn(moved);
        when(sysOrgMapper.selectList(any())).thenReturn(List.of(child)).thenReturn(List.of(grandchild)).thenReturn(List.of());
        when(sysOrgMapper.updateById(any(SysOrgEntity.class))).thenReturn(1);
        service.updateOrg(request("A", "P"));
        assertEquals("0,P", moved.getAncestors());
        assertEquals("0,P,A", child.getAncestors());
        assertEquals("0,P,A,B", grandchild.getAncestors());
    }

    @Test
    void treeProjectsOrphansAndCyclesOnceWithoutInvalidParentLinks() {
        SysOrgService service = new SysOrgService(sysAreaMapper, sysOrgMapper, sysUserMapper, sysRoleOrgMapper, transactionTemplate);
        when(sysOrgMapper.selectList(any())).thenReturn(List.of(org("O", "gone", "0"), org("A", "B", "0"), org("B", "A", "0")));
        var tree = service.queryOrgTree();
        assertEquals(2, tree.size());
        assertEquals("0", tree.get(0).parentId());
        assertEquals("0", tree.get(1).parentId());
        assertEquals("B", tree.get(1).children().get(0).id());
        assertEquals(0, tree.get(1).children().get(0).children().size());
    }

    @Test
    void proxySuspendsCallerAndRollsBackFailedCascadeBeforeContinuing() throws Exception {
        DataSource source = mock(DataSource.class);
        Connection outer = mock(Connection.class);
        Connection failed = mock(Connection.class);
        Connection success = mock(Connection.class);
        when(source.getConnection()).thenReturn(outer, failed, success);
        DataSourceTransactionManager manager = new DataSourceTransactionManager(source);
        TransactionTemplate transactions = new TransactionTemplate(manager);
        ProxyFactory factory = new ProxyFactory(new SysOrgService(sysAreaMapper, sysOrgMapper, sysUserMapper, sysRoleOrgMapper, transactions));
        TransactionInterceptor advice = new TransactionInterceptor();
        advice.setTransactionManager(manager);
        advice.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
        factory.addAdvice(advice);
        SysOrgService service = (SysOrgService) factory.getProxy();
        SysOrgEntity parent = org("P", "0", "0");
        SysOrgEntity moved = org("A", "0", "0");
        SysOrgEntity child = org("B", "A", "0,A");
        when(sysOrgMapper.selectList(isNull())).thenReturn(List.of(parent, moved, child));
        when(sysOrgMapper.selectById("P")).thenReturn(parent);
        when(sysOrgMapper.selectById("A")).thenReturn(moved);
        when(sysOrgMapper.selectList(notNull())).thenReturn(List.of(child));
        when(sysOrgMapper.updateById(any(SysOrgEntity.class))).thenReturn(1, 0);
        when(sysOrgMapper.insert(any(SysOrgEntity.class))).thenReturn(1);
        byte[] file = SlimExcelUtil.writeXlsx("机构", List.of("机构编号", "机构名称", "上级机构编号"),
                List.of(List.of("A", "A", "P"), List.of("D", "D", "P")));
        try (var session = mockStatic(StpUtil.class)) {
            transactions.executeWithoutResult(status -> {
                var result = org.junit.jupiter.api.Assertions.assertDoesNotThrow(
                        () -> service.importOrgs(new MockMultipartFile("file", file), true));
                assertEquals(1, result.failedCount());
                assertEquals(1, result.createdCount());
                assertEquals("A", result.errors().get(0).key());
                status.setRollbackOnly();
            });
            session.verify(() -> StpUtil.checkPermission("sys:org:edit"));
        }
        verify(failed).rollback();
        verify(failed, never()).commit();
        verify(success).commit();
        verify(outer).rollback();
    }

    @Test
    void importReadsFreshPathsAndRollsBackOnlyTheFailedRow() throws Exception {
        PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
        when(manager.getTransaction(any())).thenAnswer(call -> new SimpleTransactionStatus());
        SysOrgService service = new SysOrgService(sysAreaMapper, sysOrgMapper, sysUserMapper, sysRoleOrgMapper, new TransactionTemplate(manager));
        SysOrgEntity parent = org("P", "0", "0");
        SysOrgEntity moved = org("A", "0", "0");
        SysOrgEntity child = org("B", "A", "0,A");
        SysOrgEntity grandchild = org("C", "B", "0,A,B");
        when(sysOrgMapper.selectList(isNull())).thenReturn(List.of(parent, moved, org("B", "A", "0,A"), grandchild));
        when(sysOrgMapper.selectById("P")).thenReturn(parent);
        when(sysOrgMapper.selectById("A")).thenReturn(moved);
        when(sysOrgMapper.selectById("B")).thenReturn(child);
        when(sysOrgMapper.selectList(notNull())).thenReturn(List.of(child)).thenReturn(List.of(grandchild))
                .thenReturn(List.of()).thenReturn(List.of(grandchild)).thenReturn(List.of());
        when(sysOrgMapper.updateById(any(SysOrgEntity.class))).thenReturn(1);
        when(sysOrgMapper.insert(any(SysOrgEntity.class))).thenThrow(new IllegalStateException("行写入失败")).thenReturn(1);
        byte[] file = SlimExcelUtil.writeXlsx("机构", List.of("机构编号", "机构名称", "上级机构编号"), List.of(
                List.of("A", "A", "P"), List.of("B", "B", "P"), List.of("D", "D", "P"), List.of("E", "E", "P")));
        try (var session = mockStatic(StpUtil.class)) {
            var result = service.importOrgs(new MockMultipartFile("file", file), true);
            session.verify(() -> StpUtil.checkPermission("sys:org:edit"));
            assertEquals(2, result.updatedCount());
            assertEquals(1, result.createdCount());
            assertEquals(1, result.failedCount());
            assertEquals("D", result.errors().get(0).key());
            assertEquals("0,P,B", grandchild.getAncestors());
            verify(manager, times(3)).commit(any());
            verify(manager).rollback(any());
        }
    }

    @Test
    void queryAreaTreeShouldWrapAllAreaVirtualRootAndRollupCountsGenerically() {
        SysAreaEntity province = new SysAreaEntity();
        province.setId("330000");
        province.setAreaCode("330000");
        province.setAreaName("浙江省");
        province.setParentId("0");

        SysAreaEntity cityA = new SysAreaEntity();
        cityA.setId("330100");
        cityA.setAreaCode("330100");
        cityA.setAreaName("杭州市");
        cityA.setParentId("330000");

        SysAreaEntity districtA1 = new SysAreaEntity();
        districtA1.setId("330106");
        districtA1.setAreaCode("330106");
        districtA1.setAreaName("西湖区");
        districtA1.setParentId("330100");

        SysAreaEntity provinceB = new SysAreaEntity();
        provinceB.setId("310000");
        provinceB.setAreaCode("310000");
        provinceB.setAreaName("上海市");
        provinceB.setParentId("0");

        when(sysAreaMapper.selectList(any())).thenReturn(List.of(province, cityA, districtA1, provinceB));

        SysOrgEntity o1 = new SysOrgEntity();
        o1.setAreaCode("330106");
        SysOrgEntity o2 = new SysOrgEntity();
        o2.setAreaCode("330100");
        SysOrgEntity o3 = new SysOrgEntity();
        o3.setAreaCode("310000");
        SysOrgEntity o4 = new SysOrgEntity();
        o4.setAreaCode("");

        when(sysOrgMapper.selectList(any())).thenReturn(List.of(o1, o2, o3, o4));

        SysOrgService service = new SysOrgService(sysAreaMapper, sysOrgMapper, sysUserMapper, sysRoleOrgMapper, transactionTemplate);
        List<SysOrgService.AreaNode> tree = service.queryAreaTree();

        assertEquals(1, tree.size());
        SysOrgService.AreaNode allRoot = tree.get(0);
        assertEquals("ALL", allRoot.id());
        assertEquals("", allRoot.code());
        assertEquals("全部区域", allRoot.name());
        assertEquals(4L, allRoot.orgCount());

        assertEquals(2, allRoot.children().size());
        SysOrgService.AreaNode zhejiang = allRoot.children().get(0);
        assertEquals("330000", zhejiang.code());
        assertEquals(2L, zhejiang.orgCount());
        assertEquals(2L, zhejiang.children().get(0).orgCount());
        assertEquals(1L, zhejiang.children().get(0).children().get(0).orgCount());

        SysOrgService.AreaNode shanghai = allRoot.children().get(1);
        assertEquals("310000", shanghai.code());
        assertEquals(1L, shanghai.orgCount());
    }
}
