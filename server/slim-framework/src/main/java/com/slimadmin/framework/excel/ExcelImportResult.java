package com.slimadmin.framework.excel;

import java.util.List;

/**
 * 通用 Excel 批量导入执行结果
 */
public record ExcelImportResult(
        int totalRows,
        int createdCount,
        int updatedCount,
        int skippedCount,
        int failedCount,
        List<RowError> errors
) {
    /**
     * 单行导入明细（跳过或失败）
     *
     * @param rowNum Excel 行号（从 2 开始）
     * @param key    业务标识（如登录账号、机构编号）
     * @param type   类型：SKIPPED / FAILED
     * @param reason 具体原因说明
     */
    public record RowError(int rowNum, String key, String type, String reason) {}
}
