package com.slimadmin.cmpt.service;

import com.slimadmin.cmpt.domain.CmptLstabEntity;
import com.slimadmin.cmpt.domain.CmptLstabFieldEntity;
import com.slimadmin.cmpt.service.LsTabRuntimeService.ExcelExportPayload;
import com.slimadmin.cmpt.service.LsTabRuntimeService.RuntimeQueryRequest;
import com.slimadmin.cmpt.service.LsTabSchemaResolver.QuerySchema;
import com.slimadmin.cmpt.service.LsTabSqlBuilder.PreparedQuery;
import com.slimadmin.framework.excel.SlimExcelUtil;
import com.slimadmin.framework.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 低代码列表（ls-tab）Excel / CSV 安全导出服务（统一复用行级数据权限与查询条件构建）
 */
@Service
@RequiredArgsConstructor
public class LsTabExportService {

    private static final int MAX_EXPORT_ROWS = 10000;

    private final LsTabSchemaResolver schemaResolver;
    private final LsTabSqlBuilder sqlBuilder;

    public ExcelExportPayload exportExcel(RuntimeQueryRequest req) {
        CmptLstabEntity tab = loadAndCheckExportTab(req.listCode());
        QuerySchema schema = schemaResolver.loadQuerySchema(tab, true);
        List<Map<String, Object>> rows = queryExportRows(schema, req);

        List<CmptLstabFieldEntity> colFields = schema.colFields();
        List<String> headers = colFields.stream()
                .map(c -> (c.getLabel() == null || c.getLabel().isBlank()) ? c.getFieldName() : c.getLabel())
                .toList();
        List<List<Object>> tableRows = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            List<Object> cells = new ArrayList<>(colFields.size());
            for (CmptLstabFieldEntity col : colFields) {
                Object labelVal = row.get(col.getFieldName() + "__label");
                Object rawVal = labelVal != null ? labelVal : row.get(col.getFieldName());
                cells.add(rawVal == null ? "" : rawVal);
            }
            tableRows.add(cells);
        }
        String sheetName = (tab.getListName() == null || tab.getListName().isBlank()) ? tab.getListCode() : tab.getListName();
        byte[] bytes = SlimExcelUtil.writeXlsx(sheetName, headers, tableRows);
        return new ExcelExportPayload(sheetName, bytes);
    }

    public byte[] exportCsv(RuntimeQueryRequest req) {
        CmptLstabEntity tab = loadAndCheckExportTab(req.listCode());
        QuerySchema schema = schemaResolver.loadQuerySchema(tab, true);
        List<Map<String, Object>> rows = queryExportRows(schema, req);
        List<CmptLstabFieldEntity> colFields = schema.colFields();

        StringBuilder csv = new StringBuilder();
        csv.append('\uFEFF');
        csv.append(colFields.stream().map(c -> escapeCsv(c.getLabel() == null ? c.getFieldName() : c.getLabel())).collect(Collectors.joining(",")));
        csv.append("\r\n");
        for (Map<String, Object> row : rows) {
            List<String> cells = new ArrayList<>();
            for (CmptLstabFieldEntity col : colFields) {
                Object labelVal = row.get(col.getFieldName() + "__label");
                Object rawVal = labelVal != null ? labelVal : row.get(col.getFieldName());
                cells.add(escapeCsv(rawVal == null ? "" : String.valueOf(rawVal)));
            }
            csv.append(String.join(",", cells)).append("\r\n");
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private CmptLstabEntity loadAndCheckExportTab(String listCode) {
        CmptLstabEntity tab = schemaResolver.loadActiveLstab(listCode);
        schemaResolver.assertCanAccessLstab(tab);
        if (Boolean.FALSE.equals(tab.getEnableExport())) {
            throw new BusinessException("当前列表未开启导出功能");
        }
        return tab;
    }

    private List<Map<String, Object>> queryExportRows(QuerySchema schema, RuntimeQueryRequest req) {
        PreparedQuery prepared = sqlBuilder.prepareQuery(
                schema, req.queryParams(), req.filterIds(), req.sortField(), req.sortOrder(), req.extraParams(), null
        );
        List<Map<String, Object>> rows = sqlBuilder.executePagedRows(prepared, schema.colFields(), MAX_EXPORT_ROWS + 1, null);
        return SlimExcelUtil.ensureWithinExportLimit(rows, MAX_EXPORT_ROWS);
    }

    private String escapeCsv(String val) {
        if (val == null) return "";
        String safe = val;
        if (!safe.isEmpty()) {
            char first = safe.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
                safe = "'" + safe;
            }
        }
        if (safe.contains(",") || safe.contains("\"") || safe.contains("\n") || safe.contains("\r")) {
            return "\"" + safe.replace("\"", "\"\"") + "\"";
        }
        return safe;
    }
}
