package com.slimadmin.supervise.model;

import java.util.List;

/**
 * CDC 采集源环境前置诊断报告
 */
public record CdcDiagnosticResult(
        boolean ready,
        String captureMode,
        String dbProduct,
        String dbVersion,
        String summary,
        List<CheckItem> items,
        String suggestion
) {
    public record CheckItem(String name, boolean passed, String detail) {}
}
