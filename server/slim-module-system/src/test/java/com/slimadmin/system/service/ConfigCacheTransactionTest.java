package com.slimadmin.system.service;

import com.slimadmin.system.domain.SysConfigEntity;
import com.slimadmin.system.mapper.SysConfigMapper;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ConfigCacheTransactionTest {
    @Test
    void manualRefreshCannotRepublishAnOldSnapshotAfterCommit() throws Exception {
        SysConfigMapper mapper = mock(SysConfigMapper.class);
        SystemCacheService cache = new SystemCacheService(null, null, mapper, null);
        SysConfigService service = new SysConfigService(mapper, cache);
        SysConfigEntity snapshot = new SysConfigEntity();
        snapshot.setConfigKey("title");
        snapshot.setConfigValue("旧值");
        SysConfigEntity current = new SysConfigEntity();
        current.setId("1");
        current.setConfigKey("title");
        current.setConfigValue("旧值");
        when(mapper.selectById("1")).thenReturn(current);
        when(mapper.selectOne(any())).thenReturn(current);
        assertEquals("旧值", service.getValue("title"));

        CountDownLatch readOrFinished = new CountDownLatch(1);
        CountDownLatch committed = new CountDownLatch(1);
        when(mapper.selectList(null)).thenAnswer(call -> {
            readOrFinished.countDown();
            assertTrue(committed.await(5, TimeUnit.SECONDS));
            return List.of(snapshot);
        });
        CompletableFuture<Void> refresh = CompletableFuture.runAsync(service::refreshCache)
                .whenComplete((result, error) -> readOrFinished.countDown());
        try {
            assertTrue(readOrFinished.await(5, TimeUnit.SECONDS));
            DataSource source = mock(DataSource.class);
            when(source.getConnection()).thenReturn(mock(Connection.class));
            new TransactionTemplate(new DataSourceTransactionManager(source)).executeWithoutResult(status ->
                    service.updateConfig(new SysConfigService.ConfigSaveRequest("1", "标题", "title", "新值", false, null)));
            assertEquals("新值", service.getValue("title"));
        } finally {
            committed.countDown();
        }
        refresh.get(5, TimeUnit.SECONDS);
        assertEquals("新值", service.getValue("title"));
        service.refreshCache();
        verify(mapper, never()).selectList(null);
        assertEquals("新值", service.getValue("title"));
        verify(mapper, times(3)).selectOne(any());
    }

    @Test
    void renameEvictsBothKeysOnlyAfterCommitAndRollbackKeepsCache() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        when(dataSource.getConnection()).thenReturn(mock(Connection.class));
        TransactionTemplate transaction = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        SysConfigMapper mapper = mock(SysConfigMapper.class);
        SystemCacheService cache = mock(SystemCacheService.class);
        SysConfigService service = new SysConfigService(mapper, cache);
        SysConfigEntity entity = new SysConfigEntity();
        entity.setConfigKey("before");
        entity.setId("1");
        when(mapper.selectById("1")).thenReturn(entity);
        transaction.executeWithoutResult(status -> {
            service.updateConfig(new SysConfigService.ConfigSaveRequest("1", "名称", "after", "新值", false, null));
            verifyNoInteractions(cache);
        });
        verify(cache).evictConfig("before");
        verify(cache).evictConfig("after");
        clearInvocations(cache);
        transaction.executeWithoutResult(status -> {
            service.deleteConfig("1");
            status.setRollbackOnly();
        });
        verifyNoInteractions(cache);
        service.deleteConfig("1");
        verify(cache).evictConfig("after");
    }
}
