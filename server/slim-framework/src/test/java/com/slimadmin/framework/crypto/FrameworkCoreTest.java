package com.slimadmin.framework.crypto;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.slimadmin.framework.config.MybatisPlusConfig;
import com.slimadmin.framework.config.SecurityStartupGuard;
import com.slimadmin.framework.domain.BaseEntity;
import com.slimadmin.framework.excel.SlimExcelUtil;
import com.slimadmin.framework.exception.BusinessException;
import org.apache.ibatis.reflection.MetaObject;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FrameworkCoreTest {

    @Test
    void securityStartupGuardShouldBlockWeakSecretWhenEnforced() {
        assertTrue(SecretCryptoUtil.isWeakOrDefaultSecret(SecretCryptoUtil.DEFAULT_DEV_SECRET));
        assertTrue(SecretCryptoUtil.isWeakOrDefaultSecret("short-key"));
        assertFalse(SecretCryptoUtil.isWeakOrDefaultSecret("ProdSecretKey!2026#StrongValue"));

        assertThrows(IllegalStateException.class,
                () -> SecurityStartupGuard.verifySecret(true, SecretCryptoUtil.DEFAULT_DEV_SECRET));
        assertThrows(IllegalStateException.class,
                () -> SecurityStartupGuard.verifySecret(true, "too-short"));
        assertDoesNotThrow(() -> SecurityStartupGuard.verifySecret(false, SecretCryptoUtil.DEFAULT_DEV_SECRET));
        assertDoesNotThrow(() -> SecurityStartupGuard.verifySecret(true, "ProdSecretKey!2026#StrongValue"));
    }

    @Test
    void bcryptPasswordShouldHashAndVerify() {
        String hash = PasswordUtil.encode("1");
        assertNotEquals("1", hash);
        assertTrue(PasswordUtil.matches("1", hash));
        assertFalse(PasswordUtil.matches("wrong", hash));
    }

    @Test
    void secretCryptoShouldEncryptDecryptAndRejectPlainText() {
        String encrypted = SecretCryptoUtil.encrypt("pg_secret_123");
        assertTrue(encrypted.startsWith("ENC:"));
        assertNotEquals("pg_secret_123", encrypted);
        assertEquals("pg_secret_123", SecretCryptoUtil.decrypt(encrypted));
        assertEquals("", SecretCryptoUtil.decrypt(""));
        assertEquals("", SecretCryptoUtil.decrypt(null));
        assertThrows(IllegalStateException.class, () -> SecretCryptoUtil.decrypt("legacy_plain"));
    }

    @Test
    void excelUtilShouldWriteTemplateAndReadBackAccurately() {
        byte[] bytes = SlimExcelUtil.writeTemplateXlsx(
                "用户导入模板",
                List.of("*登录账号", "*姓名", "手机号", "状态(正常/禁用)"),
                List.of(Arrays.asList("u_demo", "测试用户", "13800138000", "正常")),
                List.of("带 * 为必填字段")
        );
        assertTrue(bytes.length > 100);
        SlimExcelUtil.ExcelReadData parsed = SlimExcelUtil.readXlsx(new ByteArrayInputStream(bytes));
        assertEquals(1, parsed.rows().size());
        SlimExcelUtil.ExcelRow row = parsed.rows().get(0);
        assertEquals(2, row.rowNum());
        assertEquals("u_demo", row.get("登录账号"));
        assertEquals("测试用户", row.get("姓名"));
        assertEquals("13800138000", row.get("手机号"));
        assertEquals("正常", row.get("状态"));
    }

    static class DummyAuditEntity extends BaseEntity {
    }

    static class DummyDateAuditEntity {
        private Date updateTime;

        public Date getUpdateTime() {
            return updateTime;
        }

        public void setUpdateTime(Date updateTime) {
            this.updateTime = updateTime;
        }
    }

    static class DummyUnsupportedAuditEntity {
        private Long updateTime;

        public Long getUpdateTime() {
            return updateTime;
        }

        public void setUpdateTime(Long updateTime) {
            this.updateTime = updateTime;
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void exportPagesRespectGlobalLimitAndEnforceMaxExportRows() {
        int limit = SlimExcelUtil.DEFAULT_MAX_EXPORT_ROWS;
        for (int count : List.of(0, 500, 501, 10000, 10001)) {
            BaseMapper<Integer> mapper = mock(BaseMapper.class);
            LambdaQueryWrapper<Integer> query = new LambdaQueryWrapper<>();
            when(mapper.selectPage(any(), same(query))).thenAnswer(call -> {
                Page<Integer> page = call.getArgument(0);
                assertEquals(500L, page.getSize());
                assertNull(page.maxLimit());
                assertFalse(page.searchCount());
                int start = Math.toIntExact(page.offset());
                page.setRecords(IntStream.range(start, Math.min(count, start + 500)).boxed().toList());
                return page;
            });
            if (count > limit) {
                BusinessException error = assertThrows(BusinessException.class,
                        () -> SlimExcelUtil.fetchExportRows(mapper, query, limit));
                assertEquals(400, error.getCode());
                assertTrue(error.getMessage().contains("10000"));
            } else {
                assertEquals(IntStream.range(0, count).boxed().toList(), SlimExcelUtil.fetchExportRows(mapper, query, limit));
            }
            verify(mapper, times(count / 500 + 1)).selectPage(any(), same(query));
        }
    }

    @Test
    void updateFillShouldOverwriteExistingNonNullUpdateTimeAcrossConsecutiveUpdates() throws Exception {
        MybatisPlusConfig handler = new MybatisPlusConfig();
        DummyAuditEntity entity = new DummyAuditEntity();
        LocalDateTime original = LocalDateTime.now().minusHours(2);
        entity.setUpdateTime(original);

        MetaObject meta1 = SystemMetaObject.forObject(entity);
        handler.updateFill(meta1);
        LocalDateTime firstUpdated = entity.getUpdateTime();
        assertNotNull(firstUpdated);
        assertTrue(firstUpdated.isAfter(original));

        Thread.sleep(15L);
        MetaObject meta2 = SystemMetaObject.forObject(entity);
        handler.updateFill(meta2);
        LocalDateTime secondUpdated = entity.getUpdateTime();
        assertNotNull(secondUpdated);
        assertTrue(secondUpdated.isAfter(firstUpdated));
    }

    @Test
    void updateFillShouldSupportDateEntitiesAndSkipUnsupportedTypes() {
        MybatisPlusConfig handler = new MybatisPlusConfig();

        DummyDateAuditEntity dateEntity = new DummyDateAuditEntity();
        Date oldDate = new Date(System.currentTimeMillis() - 60_000L);
        dateEntity.setUpdateTime(oldDate);
        handler.updateFill(SystemMetaObject.forObject(dateEntity));
        assertNotNull(dateEntity.getUpdateTime());
        assertTrue(dateEntity.getUpdateTime().after(oldDate));

        DummyUnsupportedAuditEntity unsupported = new DummyUnsupportedAuditEntity();
        unsupported.setUpdateTime(123L);
        assertDoesNotThrow(() -> handler.updateFill(SystemMetaObject.forObject(unsupported)));
        assertEquals(123L, unsupported.getUpdateTime());
    }
}
