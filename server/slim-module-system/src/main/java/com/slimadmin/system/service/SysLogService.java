package com.slimadmin.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.slimadmin.framework.excel.SlimExcelUtil;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.system.domain.SysLoginLogEntity;
import com.slimadmin.system.domain.SysOperLogEntity;
import com.slimadmin.system.mapper.SysLoginLogMapper;
import com.slimadmin.system.mapper.SysOperLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 审计日志查询、维护与导出服务（操作日志 + 登录日志）
 */
@Service
@RequiredArgsConstructor
public class SysLogService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter FILE_TS_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final int MAX_EXPORT_ROWS = 10000;

    private final SysOperLogMapper operLogMapper;
    private final SysLoginLogMapper loginLogMapper;

    public record OperLogRecord(
            String id,
            String module,
            String action,
            String method,
            String httpMethod,
            String requestUrl,
            String operUsername,
            String operRealName,
            String operOrgName,
            String operIp,
            String requestParams,
            String responseSummary,
            int status,
            String errorMsg,
            long costMs,
            String operTime
    ) {
        static OperLogRecord from(SysOperLogEntity e) {
            return new OperLogRecord(
                    e.getId(),
                    nullToEmpty(e.getModule()),
                    nullToEmpty(e.getAction()),
                    nullToEmpty(e.getMethod()),
                    nullToEmpty(e.getHttpMethod()),
                    nullToEmpty(e.getRequestUrl()),
                    nullToEmpty(e.getOperUsername()),
                    nullToEmpty(e.getOperRealName()),
                    nullToEmpty(e.getOperOrgName()),
                    nullToEmpty(e.getOperIp()),
                    nullToEmpty(e.getRequestParams()),
                    nullToEmpty(e.getResponseSummary()),
                    e.getStatus() == null ? 1 : e.getStatus(),
                    nullToEmpty(e.getErrorMsg()),
                    e.getCostMs() == null ? 0L : e.getCostMs(),
                    e.getOperTime() == null ? "" : e.getOperTime().format(DT_FMT)
            );
        }
    }

    public record LoginLogRecord(
            String id,
            String username,
            String realName,
            String ipAddr,
            String browser,
            String os,
            int status,
            String message,
            String loginTime
    ) {
        static LoginLogRecord from(SysLoginLogEntity e) {
            return new LoginLogRecord(
                    e.getId(),
                    nullToEmpty(e.getUsername()),
                    nullToEmpty(e.getRealName()),
                    nullToEmpty(e.getIpAddr()),
                    nullToEmpty(e.getBrowser()),
                    nullToEmpty(e.getOs()),
                    e.getStatus() == null ? 1 : e.getStatus(),
                    nullToEmpty(e.getMessage()),
                    e.getLoginTime() == null ? "" : e.getLoginTime().format(DT_FMT)
            );
        }
    }

    public record ExportFile(String filename, byte[] bytes) {}

    public PageResult<OperLogRecord> pageOperLogs(String module, String operUsername, Integer status, long pageNum, long pageSize) {
        LambdaQueryWrapper<SysOperLogEntity> qw = buildOperQuery(module, operUsername, status);
        Page<SysOperLogEntity> page = operLogMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(),
                page.getRecords().stream().map(OperLogRecord::from).toList());
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteOperLog(String id) {
        operLogMapper.deleteById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public void cleanOperLogs() {
        operLogMapper.delete(null);
    }

    public ExportFile exportOperLogs(String module, String operUsername, Integer status) throws IOException {
        LambdaQueryWrapper<SysOperLogEntity> qw = buildOperQuery(module, operUsername, status);
        List<SysOperLogEntity> records = SlimExcelUtil.fetchExportRows(operLogMapper, qw.orderByDesc(SysOperLogEntity::getId), MAX_EXPORT_ROWS);
        List<String> headers = List.of(
                "业务模块", "操作动作", "请求方式", "请求地址", "操作账号", "操作人姓名",
                "所属机构", "客户端地址", "执行状态", "耗时(ms)", "错误信息", "操作时间"
        );
        List<List<Object>> rows = new ArrayList<>(records.size());
        for (SysOperLogEntity e : records) {
            rows.add(Arrays.asList(
                    nullToEmpty(e.getModule()),
                    nullToEmpty(e.getAction()),
                    nullToEmpty(e.getHttpMethod()),
                    nullToEmpty(e.getRequestUrl()),
                    nullToEmpty(e.getOperUsername()),
                    nullToEmpty(e.getOperRealName()),
                    nullToEmpty(e.getOperOrgName()),
                    nullToEmpty(e.getOperIp()),
                    (e.getStatus() == null || e.getStatus() == 1) ? "成功" : "失败",
                    e.getCostMs() == null ? 0L : e.getCostMs(),
                    nullToEmpty(e.getErrorMsg()),
                    e.getOperTime() == null ? "" : e.getOperTime().format(DT_FMT)
            ));
        }
        byte[] bytes = SlimExcelUtil.writeXlsx("操作日志", headers, rows);
        return new ExportFile("操作日志_" + LocalDateTime.now().format(FILE_TS_FMT) + ".xlsx", bytes);
    }

    public PageResult<LoginLogRecord> pageLoginLogs(String username, Integer status, long pageNum, long pageSize) {
        LambdaQueryWrapper<SysLoginLogEntity> qw = buildLoginQuery(username, status);
        Page<SysLoginLogEntity> page = loginLogMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(),
                page.getRecords().stream().map(LoginLogRecord::from).toList());
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteLoginLog(String id) {
        loginLogMapper.deleteById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public void cleanLoginLogs() {
        loginLogMapper.delete(null);
    }

    public ExportFile exportLoginLogs(String username, Integer status) throws IOException {
        LambdaQueryWrapper<SysLoginLogEntity> qw = buildLoginQuery(username, status);
        List<SysLoginLogEntity> records = SlimExcelUtil.fetchExportRows(loginLogMapper, qw.orderByDesc(SysLoginLogEntity::getId), MAX_EXPORT_ROWS);
        List<String> headers = List.of(
                "登录账号", "姓名", "登录地址", "浏览器", "操作系统", "登录结果", "提示信息", "登录时间"
        );
        List<List<Object>> rows = new ArrayList<>(records.size());
        for (SysLoginLogEntity e : records) {
            rows.add(Arrays.asList(
                    nullToEmpty(e.getUsername()),
                    nullToEmpty(e.getRealName()),
                    nullToEmpty(e.getIpAddr()),
                    nullToEmpty(e.getBrowser()),
                    nullToEmpty(e.getOs()),
                    (e.getStatus() == null || e.getStatus() == 1) ? "成功" : "失败",
                    nullToEmpty(e.getMessage()),
                    e.getLoginTime() == null ? "" : e.getLoginTime().format(DT_FMT)
            ));
        }
        byte[] bytes = SlimExcelUtil.writeXlsx("登录日志", headers, rows);
        return new ExportFile("登录日志_" + LocalDateTime.now().format(FILE_TS_FMT) + ".xlsx", bytes);
    }

    public record DailyActivityPoint(
            String date,
            String label,
            long loginCount,
            long failLoginCount,
            long operCount
    ) {}

    public record ActivityTrendSummary(
            long todayLogins,
            long todayFailedLogins,
            long todayOperations,
            long yesterdayLogins,
            List<DailyActivityPoint> points
    ) {}

    public ActivityTrendSummary getActivityTrend(int days) {
        int safeDays = Math.max(3, Math.min(days, 30));
        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusDays(safeDays - 1L);
        LocalDateTime startTime = startDate.atStartOfDay();

        DateTimeFormatter dayFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd");
        DateTimeFormatter shortFmt = DateTimeFormatter.ofPattern("MM-dd");

        Map<LocalDate, long[]> buckets = new LinkedHashMap<>();
        for (int i = 0; i < safeDays; i++) {
            buckets.put(startDate.plusDays(i), new long[]{0L, 0L, 0L});
        }

        List<SysLoginLogEntity> logins = loginLogMapper.selectList(
                new LambdaQueryWrapper<SysLoginLogEntity>()
                        .select(SysLoginLogEntity::getLoginTime, SysLoginLogEntity::getStatus)
                        .ge(SysLoginLogEntity::getLoginTime, startTime)
        );
        for (SysLoginLogEntity e : logins) {
            if (e.getLoginTime() == null) {
                continue;
            }
            long[] arr = buckets.get(e.getLoginTime().toLocalDate());
            if (arr != null) {
                arr[0]++;
                if (e.getStatus() != null && e.getStatus() == 0) {
                    arr[1]++;
                }
            }
        }

        List<SysOperLogEntity> opers = operLogMapper.selectList(
                new LambdaQueryWrapper<SysOperLogEntity>()
                        .select(SysOperLogEntity::getOperTime)
                        .ge(SysOperLogEntity::getOperTime, startTime)
        );
        for (SysOperLogEntity e : opers) {
            if (e.getOperTime() == null) {
                continue;
            }
            long[] arr = buckets.get(e.getOperTime().toLocalDate());
            if (arr != null) {
                arr[2]++;
            }
        }

        List<DailyActivityPoint> points = new ArrayList<>(safeDays);
        for (Map.Entry<LocalDate, long[]> entry : buckets.entrySet()) {
            LocalDate d = entry.getKey();
            long[] v = entry.getValue();
            points.add(new DailyActivityPoint(d.format(dayFmt), d.format(shortFmt), v[0], v[1], v[2]));
        }

        long[] todayVal = buckets.getOrDefault(today, new long[]{0L, 0L, 0L});
        long[] yesterdayVal = buckets.getOrDefault(today.minusDays(1), new long[]{0L, 0L, 0L});
        return new ActivityTrendSummary(todayVal[0], todayVal[1], todayVal[2], yesterdayVal[0], points);
    }

    private LambdaQueryWrapper<SysOperLogEntity> buildOperQuery(String module, String operUsername, Integer status) {
        return new LambdaQueryWrapper<SysOperLogEntity>()
                .like(module != null && !module.isBlank(), SysOperLogEntity::getModule,
                        module == null ? null : module.trim())
                .like(operUsername != null && !operUsername.isBlank(), SysOperLogEntity::getOperUsername,
                        operUsername == null ? null : operUsername.trim())
                .eq(status != null, SysOperLogEntity::getStatus, status)
                .orderByDesc(SysOperLogEntity::getOperTime);
    }

    private LambdaQueryWrapper<SysLoginLogEntity> buildLoginQuery(String username, Integer status) {
        return new LambdaQueryWrapper<SysLoginLogEntity>()
                .like(username != null && !username.isBlank(), SysLoginLogEntity::getUsername,
                        username == null ? null : username.trim())
                .eq(status != null, SysLoginLogEntity::getStatus, status)
                .orderByDesc(SysLoginLogEntity::getLoginTime);
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
