package com.slimadmin.system.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.framework.excel.SlimExcelUtil;
import com.slimadmin.framework.exception.BusinessException;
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
}
