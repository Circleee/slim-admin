package com.slimadmin.framework.excel;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.slimadmin.framework.exception.BusinessException;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 轻量通用 Excel（.xlsx）读写与响应输出工具（基于 Apache POI）
 */
public final class SlimExcelUtil {

    public static final String XLSX_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    public static final int DEFAULT_MAX_EXPORT_ROWS = 10000;

    private static final int STREAMING_THRESHOLD = 2000;
    private static final int MAX_IMPORT_ROWS = 5000;
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private SlimExcelUtil() {}

    public static <T> List<T> fetchExportRows(BaseMapper<T> mapper, LambdaQueryWrapper<T> query, int maxExportRows) {
        int batchSize = 500;
        List<T> rows = new ArrayList<>();
        for (long pageNum = 1; rows.size() <= maxExportRows; pageNum++) {
            Page<T> page = mapper.selectPage(new Page<>(pageNum, batchSize, false), query);
            rows.addAll(page.getRecords());
            if (page.getRecords().size() < batchSize) break;
        }
        return ensureWithinExportLimit(rows, maxExportRows);
    }

    /**
     * 校验导出记录数未超过单次导出上限；超出时明确抛出业务异常提示缩小筛选范围
     */
    public static <T> List<T> ensureWithinExportLimit(List<T> records, int maxExportRows) {
        if (records == null) {
            return List.of();
        }
        if (records.size() > maxExportRows) {
            throw new BusinessException(400, "导出数据超过单次上限（" + maxExportRows + " 条），请缩小筛选条件后重试");
        }
        return records;
    }

    public record ExcelRow(int rowNum, Map<String, String> cells) {
        /**
         * 按表头别名依次取值（自动兼容带 * 必填标记及括号说明的表头）
         */
        public String get(String... aliases) {
            if (aliases == null) return "";
            for (String alias : aliases) {
                if (alias == null) continue;
                String normalized = normalizeHeader(alias);
                String val = cells.get(normalized);
                if (val != null) {
                    return val.trim();
                }
            }
            return "";
        }
    }

    public record ExcelReadData(List<String> headers, List<ExcelRow> rows) {}

    /**
     * 导出标准 .xlsx 文件字节流
     */
    public static byte[] writeXlsx(String sheetName, List<String> headers, List<List<Object>> rows) {
        List<String> safeHeaders = headers == null ? List.of() : headers;
        List<List<Object>> safeRows = rows == null ? List.of() : rows;
        boolean streaming = safeRows.size() > STREAMING_THRESHOLD;
        Workbook wb = streaming ? new SXSSFWorkbook(200) : new XSSFWorkbook();
        try {
            Sheet sheet = wb.createSheet(sanitizeSheetName(sheetName));
            writeDataSheet(wb, sheet, safeHeaders, safeRows);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new BusinessException(500, "生成 Excel 文件失败：" + e.getMessage());
        } finally {
            try {
                if (wb instanceof SXSSFWorkbook sxssf) {
                    sxssf.dispose();
                }
                wb.close();
            } catch (IOException ignored) {
            }
        }
    }

    /**
     * 导出导入模板 .xlsx（Sheet1 为表头 + 示例行，Sheet2 为填写说明）
     */
    public static byte[] writeTemplateXlsx(
            String sheetName,
            List<String> headers,
            List<List<Object>> sampleRows,
            List<String> guideLines
    ) {
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            Sheet dataSheet = wb.createSheet(sanitizeSheetName(sheetName));
            writeDataSheet(wb, dataSheet, headers == null ? List.of() : headers, sampleRows == null ? List.of() : sampleRows);

            if (guideLines != null && !guideLines.isEmpty()) {
                Sheet guideSheet = wb.createSheet("填写说明");
                CellStyle titleStyle = createHeaderStyle(wb);
                CellStyle bodyStyle = createBodyStyle(wb);
                bodyStyle.setWrapText(true);

                Row hRow = guideSheet.createRow(0);
                hRow.setHeightInPoints(26);
                Cell hCell = hRow.createCell(0);
                hCell.setCellValue("导入填写说明");
                hCell.setCellStyle(titleStyle);

                for (int i = 0; i < guideLines.size(); i++) {
                    Row r = guideSheet.createRow(i + 1);
                    r.setHeightInPoints(24);
                    Cell c = r.createCell(0);
                    c.setCellValue((i + 1) + ". " + guideLines.get(i));
                    c.setCellStyle(bodyStyle);
                }
                guideSheet.setColumnWidth(0, 76 * 256);
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new BusinessException(500, "生成导入模板失败：" + e.getMessage());
        }
    }

    /**
     * 读取上传的 Excel（支持 .xlsx / .xls，默认读取第一个工作表）
     */
    public static ExcelReadData readXlsx(InputStream inputStream) {
        if (inputStream == null) {
            throw new BusinessException(400, "上传文件不能为空");
        }
        try (Workbook wb = WorkbookFactory.create(inputStream)) {
            if (wb.getNumberOfSheets() == 0) {
                throw new BusinessException(400, "Excel 文件不包含任何工作表");
            }
            Sheet sheet = wb.getSheetAt(0);
            int firstRowNum = sheet.getFirstRowNum();
            int lastRowNum = sheet.getLastRowNum();
            if (lastRowNum < firstRowNum) {
                throw new BusinessException(400, "Excel 文件内容为空");
            }

            Row headerRow = sheet.getRow(firstRowNum);
            if (headerRow == null) {
                throw new BusinessException(400, "Excel 首行表头不能为空");
            }
            short lastCellNum = headerRow.getLastCellNum();
            if (lastCellNum <= 0) {
                throw new BusinessException(400, "Excel 首行未检测到有效表头");
            }

            DataFormatter formatter = new DataFormatter(Locale.CHINA);
            List<String> rawHeaders = new ArrayList<>();
            Map<Integer, String> colIndexToHeader = new LinkedHashMap<>();
            for (int c = 0; c < lastCellNum; c++) {
                String text = readCellAsString(headerRow.getCell(c), formatter);
                if (!text.isEmpty()) {
                    rawHeaders.add(text);
                    colIndexToHeader.put(c, normalizeHeader(text));
                }
            }
            if (colIndexToHeader.isEmpty()) {
                throw new BusinessException(400, "Excel 首行未检测到有效表头");
            }

            List<ExcelRow> rows = new ArrayList<>();
            for (int r = firstRowNum + 1; r <= lastRowNum; r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;
                Map<String, String> values = new LinkedHashMap<>();
                boolean hasAnyText = false;
                for (Map.Entry<Integer, String> entry : colIndexToHeader.entrySet()) {
                    String val = readCellAsString(row.getCell(entry.getKey()), formatter);
                    if (!val.isEmpty()) {
                        hasAnyText = true;
                    }
                    values.put(entry.getValue(), val);
                }
                if (!hasAnyText) continue;
                if (rows.size() >= MAX_IMPORT_ROWS) {
                    throw new BusinessException(400, "单次最多导入 " + MAX_IMPORT_ROWS + " 条数据，请分批上传");
                }
                rows.add(new ExcelRow(r + 1, values));
            }
            return new ExcelReadData(rawHeaders, rows);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            throw new BusinessException(400, "无法解析 Excel 文件，请确认使用标准 .xlsx / .xls 格式");
        }
    }

    /**
     * 将 Excel 字节流写入 HTTP 附件下载响应
     */
    public static void writeResponse(HttpServletResponse response, String filename, byte[] bytes) throws IOException {
        String finalName = (filename == null || filename.isBlank()) ? "export.xlsx" : filename;
        if (!finalName.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            finalName = finalName + ".xlsx";
        }
        String encoded = URLEncoder.encode(finalName, StandardCharsets.UTF_8).replace("+", "%20");
        response.setContentType(XLSX_CONTENT_TYPE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + encoded);
        response.setHeader("Access-Control-Expose-Headers", "Content-Disposition");
        response.setContentLength(bytes.length);
        response.getOutputStream().write(bytes);
        response.getOutputStream().flush();
    }

    /**
     * 规范化表头名称：去除首尾空白、必填星号 *、中英文括号补充说明
     */
    public static String normalizeHeader(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        while (s.startsWith("*") || s.startsWith("＊")) {
            s = s.substring(1).trim();
        }
        int p1 = s.indexOf('(');
        int p2 = s.indexOf('（');
        int cut = -1;
        if (p1 >= 0 && p2 >= 0) cut = Math.min(p1, p2);
        else if (p1 >= 0) cut = p1;
        else if (p2 >= 0) cut = p2;
        if (cut > 0) {
            s = s.substring(0, cut).trim();
        }
        return s;
    }

    private static void writeDataSheet(Workbook wb, Sheet sheet, List<String> headers, List<List<Object>> rows) {
        CellStyle headerStyle = createHeaderStyle(wb);
        CellStyle bodyStyle = createBodyStyle(wb);

        int colCount = headers.size();
        int[] maxWidths = new int[colCount];

        Row headerRow = sheet.createRow(0);
        headerRow.setHeightInPoints(26);
        for (int c = 0; c < colCount; c++) {
            String title = headers.get(c) == null ? "" : headers.get(c);
            Cell cell = headerRow.createCell(c);
            cell.setCellValue(title);
            cell.setCellStyle(headerStyle);
            maxWidths[c] = Math.max(12, displayWidth(title) + 4);
        }

        int rowIdx = 1;
        for (List<Object> rowVals : rows) {
            Row row = sheet.createRow(rowIdx++);
            row.setHeightInPoints(22);
            for (int c = 0; c < colCount; c++) {
                Cell cell = row.createCell(c);
                cell.setCellStyle(bodyStyle);
                Object val = (rowVals != null && c < rowVals.size()) ? rowVals.get(c) : null;
                String text = formatWriteValue(val);
                cell.setCellValue(text);
                int w = displayWidth(text) + 3;
                if (w > maxWidths[c]) {
                    maxWidths[c] = w;
                }
            }
        }

        for (int c = 0; c < colCount; c++) {
            int clamped = Math.min(48, Math.max(12, maxWidths[c]));
            sheet.setColumnWidth(c, clamped * 256);
        }
        if (colCount > 0) {
            sheet.createFreezePane(0, 1);
        }
    }

    private static CellStyle createHeaderStyle(Workbook wb) {
        CellStyle style = wb.createCellStyle();
        Font font = wb.createFont();
        font.setFontName("Microsoft YaHei");
        font.setFontHeightInPoints((short) 10);
        font.setBold(true);
        style.setFont(font);
        style.setAlignment(HorizontalAlignment.LEFT);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        if (style instanceof XSSFCellStyle xStyle) {
            xStyle.setFillForegroundColor(new XSSFColor(new byte[]{(byte) 241, (byte) 245, (byte) 249}, null));
        } else {
            style.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
        }
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        setThinBorders(style);
        return style;
    }

    private static CellStyle createBodyStyle(Workbook wb) {
        CellStyle style = wb.createCellStyle();
        Font font = wb.createFont();
        font.setFontName("Microsoft YaHei");
        font.setFontHeightInPoints((short) 10);
        style.setFont(font);
        style.setAlignment(HorizontalAlignment.LEFT);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        setThinBorders(style);
        return style;
    }

    private static void setThinBorders(CellStyle style) {
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
        style.setTopBorderColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setBottomBorderColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setLeftBorderColor(IndexedColors.GREY_25_PERCENT.getIndex());
        style.setRightBorderColor(IndexedColors.GREY_25_PERCENT.getIndex());
    }

    private static String formatWriteValue(Object val) {
        if (val == null) return "";
        if (val instanceof LocalDateTime ldt) return ldt.format(DT_FMT);
        if (val instanceof LocalDate ld) return ld.format(DATE_FMT);
        String s = String.valueOf(val);
        if (s.length() > 32000) {
            s = s.substring(0, 32000) + "...";
        }
        // 防范电子表格公式注入
        if (s.startsWith("=") || s.startsWith("@")) {
            return "'" + s;
        }
        return s;
    }

    private static String readCellAsString(Cell cell, DataFormatter formatter) {
        if (cell == null) return "";
        CellType type = cell.getCellType();
        if (type == CellType.FORMULA) {
            type = cell.getCachedFormulaResultType();
        }
        if (type == CellType.BLANK || type == CellType.ERROR) {
            return "";
        }
        if (type == CellType.STRING) {
            return cell.getStringCellValue().trim();
        }
        if (type == CellType.BOOLEAN) {
            return cell.getBooleanCellValue() ? "是" : "否";
        }
        if (type == CellType.NUMERIC) {
            if (DateUtil.isCellDateFormatted(cell)) {
                Date d = cell.getDateCellValue();
                if (d == null) return "";
                LocalDateTime ldt = LocalDateTime.ofInstant(d.toInstant(), ZoneId.systemDefault());
                if (ldt.getHour() == 0 && ldt.getMinute() == 0 && ldt.getSecond() == 0) {
                    return ldt.toLocalDate().format(DATE_FMT);
                }
                return ldt.format(DT_FMT);
            }
            double num = cell.getNumericCellValue();
            if (Math.floor(num) == num && !Double.isInfinite(num)) {
                return BigDecimal.valueOf(num).stripTrailingZeros().toPlainString();
            }
            return formatter.formatCellValue(cell).trim();
        }
        return formatter.formatCellValue(cell).trim();
    }

    private static int displayWidth(String text) {
        if (text == null || text.isEmpty()) return 0;
        int len = 0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            len += (ch > 127 ? 2 : 1);
        }
        return len;
    }

    private static String sanitizeSheetName(String raw) {
        if (raw == null || raw.isBlank()) return "Sheet1";
        String cleaned = raw.replaceAll("[\\\\/?*\\[\\]:]", "_").trim();
        if (cleaned.isEmpty()) return "Sheet1";
        return cleaned.length() > 31 ? cleaned.substring(0, 31) : cleaned;
    }
}
