package com.slimadmin.system.job.handler;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.slimadmin.framework.storage.FileStorageService;
import com.slimadmin.system.domain.SysFileEntity;
import com.slimadmin.system.mapper.SysFileMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CleanOrphanFileJobHandlerTest {

    @Mock
    private SysFileMapper fileMapper;

    @Mock
    private FileStorageService storageService;

    @Test
    void shouldKeepDbRecordWhenStorageDeleteFailsAndReportCounts() throws Exception {
        SysFileEntity f1 = new SysFileEntity();
        f1.setId("file-1");
        f1.setObjectKey("temp/2026/a.png");

        SysFileEntity f2 = new SysFileEntity();
        f2.setId("file-2");
        f2.setObjectKey("temp/2026/b.png");

        SysFileEntity f3 = new SysFileEntity();
        f3.setId("file-3");
        f3.setObjectKey("temp/2026/c.png");

        when(fileMapper.selectList(any())).thenReturn(List.of(f1, f2, f3));
        doNothing().when(storageService).delete("temp/2026/a.png");
        doThrow(new IOException("disk busy")).when(storageService).delete("temp/2026/b.png");
        doNothing().when(storageService).delete("temp/2026/c.png");

        CleanOrphanFileJobHandler handler = new CleanOrphanFileJobHandler(fileMapper, storageService, new ObjectMapper());
        String summary = handler.execute("{\"category\":\"temp\",\"retainDays\":7}");

        verify(fileMapper).deleteById("file-1");
        verify(fileMapper, never()).deleteById("file-2");
        verify(fileMapper).deleteById("file-3");
        assertTrue(summary.contains("成功 2 个"));
        assertTrue(summary.contains("失败 1 个"));
    }
}
