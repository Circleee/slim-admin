package com.slimadmin.supervise.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.framework.excel.SlimExcelUtil;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.supervise.cdc.CdcOrchestratorService;
import com.slimadmin.supervise.domain.SupAlertEntity;
import com.slimadmin.supervise.domain.SupAlertLevelEntity;
import com.slimadmin.supervise.domain.SupCdcEventEntity;
import com.slimadmin.supervise.domain.SupCdcSourceEntity;
import com.slimadmin.supervise.domain.SupRuleEntity;
import com.slimadmin.supervise.domain.SupWhitelistEntity;
import com.slimadmin.supervise.mapper.SupAlertMapper;
import com.slimadmin.supervise.mapper.SupCdcEventMapper;
import com.slimadmin.supervise.mapper.SupCdcSourceMapper;
import com.slimadmin.supervise.mapper.SupRuleMapper;
import com.slimadmin.supervise.mapper.SupWhitelistMapper;
import com.slimadmin.system.mapper.SysRoleMapper;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 预警台账分级处置、规则豁免白名单、概览统计与 SSE 实时推流服务
 */
@Service
@RequiredArgsConstructor
public class SupAlertService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter FILE_TS_FMT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final SupAlertMapper alertMapper;
    private final SupWhitelistMapper whitelistMapper;
    private final SupRuleMapper ruleMapper;
    private final SupCdcSourceMapper sourceMapper;
    private final SupCdcEventMapper eventMapper;
    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SupAlertLevelService levelService;
    private final CdcOrchestratorService orchestrator;
    private final SuperviseSseBroker sseBroker;

    public record LevelCountItem(
            String levelCode,
            String levelName,
            String colorHex,
            String tagType,
            String routePath,
            int slaMinutes,
            long openCount,
            long overdueCount,
            long todayCount,
            boolean canHandle
    ) {}

    public record SuperviseOverview(
            long openAlerts,
            long criticalOpenAlerts,
            long todayEvents,
            long runningSources,
            long totalSources,
            long activeRules,
            int sseClients,
            List<LevelCountItem> levelStats
    ) {}

    public record AlertRecord(
            String id,
            String ruleId,
            String ruleCode,
            String ruleName,
            String sourceCode,
            String tableName,
            String eventId,
            String opType,
            String pkValue,
            String severity,
            String severityName,
            String severityColor,
            String severityTagType,
            int slaMinutes,
            String deadlineTime,
            boolean overdue,
            boolean canHandle,
            String handlerScopeSummary,
            String title,
            String summary,
            String beforeJson,
            String afterJson,
            String diffJson,
            String hitTraceJson,
            String status,
            String handlerName,
            String handleNote,
            String handleTime,
            String createTime
    ) {}

    public record HandleAlertRequest(
            @NotBlank(message = "请选择处置状态") String status,
            String handleNote
    ) {}

    public record AddWhitelistRequest(String reason, Integer expireDays) {}

    public record WhitelistRecord(
            String id,
            String ruleId,
            String ruleName,
            String pkValue,
            String reason,
            String expireTime,
            String createBy,
            String createTime
    ) {}

    public record ExportFile(String filename, byte[] bytes) {}

    public SuperviseOverview overview() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime startOfDay = LocalDate.now().atStartOfDay();

        Map<String, SupAlertLevelEntity> levelMap = levelService.loadLevelEntityMap();
        List<SupAlertEntity> openList = alertMapper.selectList(
                new LambdaQueryWrapper<SupAlertEntity>().in(SupAlertEntity::getStatus, List.of("OPEN", "PROCESSING"))
        );
        List<SupAlertEntity> todayList = alertMapper.selectList(
                new LambdaQueryWrapper<SupAlertEntity>().ge(SupAlertEntity::getCreateTime, startOfDay)
        );

        Map<String, Long> openByCode = new HashMap<>();
        Map<String, Long> overdueByCode = new HashMap<>();
        Map<String, Long> todayByCode = new HashMap<>();

        for (SupAlertEntity a : openList) {
            String code = levelService.normalizeLevelCode(a.getSeverity());
            openByCode.merge(code, 1L, Long::sum);
            if (levelService.isOverdue(a, levelMap.get(code), now)) {
                overdueByCode.merge(code, 1L, Long::sum);
            }
        }
        for (SupAlertEntity a : todayList) {
            String code = levelService.normalizeLevelCode(a.getSeverity());
            todayByCode.merge(code, 1L, Long::sum);
        }

        List<LevelCountItem> levelStats = new ArrayList<>();
        for (SupAlertLevelEntity lv : levelMap.values()) {
            if (Boolean.FALSE.equals(lv.getEnabled())) continue;
            String code = lv.getLevelCode();
            levelStats.add(new LevelCountItem(
                    code,
                    lv.getLevelName(),
                    lv.getColorHex() == null ? "#2563eb" : lv.getColorHex(),
                    lv.getTagType() == null ? "primary" : lv.getTagType(),
                    lv.getRoutePath() == null || lv.getRoutePath().isBlank() ? "/sup/alerts/" + code : lv.getRoutePath(),
                    lv.getSlaMinutes() == null ? 0 : lv.getSlaMinutes(),
                    openByCode.getOrDefault(code, 0L),
                    overdueByCode.getOrDefault(code, 0L),
                    todayByCode.getOrDefault(code, 0L),
                    levelService.canCurrentUserHandle(code, levelMap)
            ));
        }

        long openAlerts = openList.size();
        long criticalOpen = openByCode.getOrDefault("RED", 0L);
        long todayEvents = countSafe(eventMapper.selectCount(
                new LambdaQueryWrapper<SupCdcEventEntity>().ge(SupCdcEventEntity::getEventTime, startOfDay)
        ));
        List<SupCdcSourceEntity> allSources = sourceMapper.selectList(null);
        long runningSources = allSources.stream().filter(s -> orchestrator.isRunning(s.getId())).count();
        long activeRules = countSafe(ruleMapper.selectCount(
                new LambdaQueryWrapper<SupRuleEntity>().eq(SupRuleEntity::getEnabled, true)
        ));
        return new SuperviseOverview(
                openAlerts, criticalOpen, todayEvents, runningSources, allSources.size(),
                activeRules, sseBroker.activeSubscribers(), levelStats
        );
    }

    public SseEmitter subscribeStream() {
        String userId = StpUtil.getLoginIdAsString();
        String clientId = userId + "-" + UUID.randomUUID().toString().substring(0, 8);
        return sseBroker.subscribe(userId, clientId);
    }

    public PageResult<AlertRecord> pageAlerts(
            String keyword,
            String severity,
            String status,
            Boolean onlyMine,
            long pageNum,
            long pageSize
    ) {
        Map<String, SupAlertLevelEntity> levelMap = levelService.loadLevelEntityMap();
        Set<String> allowedLevels = Boolean.TRUE.equals(onlyMine)
                ? levelService.getManagedLevelCodesForCurrentUser(levelMap) : null;
        if (allowedLevels != null && allowedLevels.isEmpty()) {
            return PageResult.of(0, pageNum, pageSize, List.of());
        }

        LambdaQueryWrapper<SupAlertEntity> qw = buildAlertQuery(keyword, severity, status, allowedLevels);
        Page<SupAlertEntity> page = alertMapper.selectPage(new Page<>(pageNum, pageSize), qw);

        Map<String, String> roleNameMap = loadRoleNameMap();
        Map<String, String> userNameMap = loadUserNameMap();
        LocalDateTime now = LocalDateTime.now();

        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(),
                page.getRecords().stream()
                        .map(a -> toAlertRecord(a, levelMap, roleNameMap, userNameMap, now))
                        .toList());
    }

    public ExportFile exportAlerts(String keyword, String severity, String status, Boolean onlyMine) throws IOException {
        Map<String, SupAlertLevelEntity> levelMap = levelService.loadLevelEntityMap();
        Set<String> allowedLevels = Boolean.TRUE.equals(onlyMine)
                ? levelService.getManagedLevelCodesForCurrentUser(levelMap) : null;

        List<SupAlertEntity> records;
        if (allowedLevels != null && allowedLevels.isEmpty()) {
            records = List.of();
        } else {
            LambdaQueryWrapper<SupAlertEntity> qw = buildAlertQuery(keyword, severity, status, allowedLevels);
            records = SlimExcelUtil.fetchExportRows(alertMapper, qw.orderByDesc(SupAlertEntity::getId), SlimExcelUtil.DEFAULT_MAX_EXPORT_ROWS);
        }

        LocalDateTime now = LocalDateTime.now();
        List<String> headers = List.of(
                "报警等级", "规则名称", "目标表", "操作类型", "业务主键",
                "预警摘要", "处置状态", "是否超时", "处置截止时间", "处置人", "处置意见", "触发时间"
        );
        List<List<Object>> rows = new ArrayList<>(records.size());
        for (SupAlertEntity a : records) {
            String code = levelService.normalizeLevelCode(a.getSeverity());
            SupAlertLevelEntity lv = levelMap.get(code);
            boolean overdue = levelService.isOverdue(a, lv, now);
            rows.add(Arrays.asList(
                    levelService.getDisplayName(code, levelMap),
                    a.getRuleName(),
                    a.getTableName(),
                    a.getOpType(),
                    a.getPkValue(),
                    a.getSummary(),
                    alertStatusText(a.getStatus()),
                    overdue ? "已超时" : "正常",
                    levelService.computeDeadlineTime(a, lv),
                    a.getHandlerName() == null ? "" : a.getHandlerName(),
                    a.getHandleNote() == null ? "" : a.getHandleNote(),
                    a.getCreateTime() == null ? "" : a.getCreateTime().format(DT_FMT)
            ));
        }
        String prefix = (severity != null && !severity.isBlank())
                ? levelService.getDisplayName(severity, levelMap) + "台账_"
                : "数据监督预警台账_";
        byte[] bytes = SlimExcelUtil.writeXlsx("数据监督预警台账", headers, rows);
        return new ExportFile(prefix + LocalDateTime.now().format(FILE_TS_FMT) + ".xlsx", bytes);
    }

    @Transactional(rollbackFor = Exception.class)
    public AlertRecord handleAlert(String id, HandleAlertRequest req) {
        SupAlertEntity alert = alertMapper.selectById(id);
        if (alert == null) {
            throw new BusinessException(404, "预警记录不存在");
        }
        assertCanHandleLevel(alert.getSeverity());

        String nextStatus = req.status().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("OPEN", "PROCESSING", "RESOLVED", "IGNORED").contains(nextStatus)) {
            throw new BusinessException(400, "不支持的处置状态：" + nextStatus);
        }
        String uid = StpUtil.getLoginIdAsString();
        SysUserEntity user = userMapper.selectById(uid);
        alert.setStatus(nextStatus);
        alert.setHandlerUserId(uid);
        alert.setHandlerName(user != null ? user.getRealName() : uid);
        alert.setHandleNote(req.handleNote() == null ? "" : req.handleNote().trim());
        alert.setHandleTime(LocalDateTime.now());
        alertMapper.updateById(alert);

        return toAlertRecord(alert, levelService.loadLevelEntityMap(), loadRoleNameMap(), loadUserNameMap(), LocalDateTime.now());
    }

    @Transactional(rollbackFor = Exception.class)
    public void addAlertToWhitelist(String id, AddWhitelistRequest req) {
        SupAlertEntity alert = alertMapper.selectById(id);
        if (alert == null) {
            throw new BusinessException(404, "预警记录不存在");
        }
        assertCanHandleLevel(alert.getSeverity());

        if (alert.getPkValue() == null || alert.getPkValue().isBlank()) {
            throw new BusinessException(400, "该预警无明确业务主键，无法加入白名单");
        }
        SupWhitelistEntity w = new SupWhitelistEntity();
        w.setRuleId(alert.getRuleId());
        w.setPkValue(alert.getPkValue());
        w.setReason(req != null && req.reason() != null ? req.reason().trim() : "已确认属正常变更");
        if (req != null && req.expireDays() != null && req.expireDays() > 0) {
            w.setExpireTime(LocalDateTime.now().plusDays(req.expireDays()));
        }
        w.setCreateBy(StpUtil.getLoginIdAsString());
        w.setCreateTime(LocalDateTime.now());
        whitelistMapper.insert(w);

        alert.setStatus("IGNORED");
        alert.setHandleNote("已加入规则白名单：" + w.getReason());
        alert.setHandleTime(LocalDateTime.now());
        alertMapper.updateById(alert);
    }

    public List<WhitelistRecord> listWhitelist() {
        List<SupWhitelistEntity> list = whitelistMapper.selectList(
                new LambdaQueryWrapper<SupWhitelistEntity>().orderByDesc(SupWhitelistEntity::getCreateTime)
        );
        Map<String, String> ruleNames = new HashMap<>();
        ruleMapper.selectList(null).forEach(r -> ruleNames.put(r.getId(), r.getRuleName()));
        return list.stream().map(w -> new WhitelistRecord(
                w.getId(),
                w.getRuleId(),
                ruleNames.getOrDefault(w.getRuleId(), w.getRuleId()),
                w.getPkValue(),
                w.getReason() == null ? "" : w.getReason(),
                w.getExpireTime() == null ? "永久有效" : w.getExpireTime().format(DT_FMT),
                w.getCreateBy() == null ? "" : w.getCreateBy(),
                w.getCreateTime() == null ? "" : w.getCreateTime().format(DT_FMT)
        )).toList();
    }

    public void removeWhitelist(String id) {
        whitelistMapper.deleteById(id);
    }

    private void assertCanHandleLevel(String rawSeverity) {
        Map<String, SupAlertLevelEntity> levelMap = levelService.loadLevelEntityMap();
        if (!levelService.canCurrentUserHandle(rawSeverity, levelMap)) {
            String levelName = levelService.getDisplayName(rawSeverity, levelMap);
            throw new BusinessException(403, "当前账号非「" + levelName + "」的分管责任人或处理角色，无权处置该级别预警");
        }
    }

    private LambdaQueryWrapper<SupAlertEntity> buildAlertQuery(
            String keyword,
            String severity,
            String status,
            Set<String> allowedLevels
    ) {
        String normalizedSeverity = (severity != null && !severity.isBlank())
                ? levelService.normalizeLevelCode(severity) : null;
        return new LambdaQueryWrapper<SupAlertEntity>()
                .and(keyword != null && !keyword.isBlank(), w -> {
                    String kw = keyword.trim();
                    w.like(SupAlertEntity::getRuleName, kw)
                            .or().like(SupAlertEntity::getTableName, kw)
                            .or().like(SupAlertEntity::getPkValue, kw)
                            .or().like(SupAlertEntity::getSummary, kw);
                })
                .eq(normalizedSeverity != null, SupAlertEntity::getSeverity, normalizedSeverity)
                .in(allowedLevels != null && !allowedLevels.isEmpty(), SupAlertEntity::getSeverity, allowedLevels)
                .eq(status != null && !status.isBlank(), SupAlertEntity::getStatus, status)
                .orderByDesc(SupAlertEntity::getCreateTime);
    }

    private AlertRecord toAlertRecord(
            SupAlertEntity a,
            Map<String, SupAlertLevelEntity> levelMap,
            Map<String, String> roleNameMap,
            Map<String, String> userNameMap,
            LocalDateTime now
    ) {
        String code = levelService.normalizeLevelCode(a.getSeverity());
        SupAlertLevelEntity lv = levelMap.get(code);
        int sla = lv != null && lv.getSlaMinutes() != null ? lv.getSlaMinutes() : 0;
        return new AlertRecord(
                a.getId(), a.getRuleId(), a.getRuleCode(), a.getRuleName(),
                a.getSourceCode() == null ? "" : a.getSourceCode(),
                a.getTableName() == null ? "" : a.getTableName(),
                a.getEventId() == null ? "" : a.getEventId(),
                a.getOpType() == null ? "" : a.getOpType(),
                a.getPkValue() == null ? "" : a.getPkValue(),
                code,
                levelService.getDisplayName(code, levelMap),
                levelService.getColorHex(code, levelMap),
                levelService.getTagType(code, levelMap),
                sla,
                levelService.computeDeadlineTime(a, lv),
                levelService.isOverdue(a, lv, now),
                levelService.canCurrentUserHandle(code, levelMap),
                levelService.buildHandlerScopeSummary(lv, roleNameMap, userNameMap),
                a.getTitle(), a.getSummary() == null ? "" : a.getSummary(),
                a.getBeforeJson() == null ? "{}" : a.getBeforeJson(),
                a.getAfterJson() == null ? "{}" : a.getAfterJson(),
                a.getDiffJson() == null ? "[]" : a.getDiffJson(),
                a.getHitTraceJson() == null ? "[]" : a.getHitTraceJson(),
                a.getStatus() == null ? "OPEN" : a.getStatus(),
                a.getHandlerName() == null ? "" : a.getHandlerName(),
                a.getHandleNote() == null ? "" : a.getHandleNote(),
                a.getHandleTime() == null ? "" : a.getHandleTime().format(DT_FMT),
                a.getCreateTime() == null ? "" : a.getCreateTime().format(DT_FMT)
        );
    }

    private Map<String, String> loadRoleNameMap() {
        Map<String, String> map = new HashMap<>();
        roleMapper.selectList(null).forEach(r -> map.put(r.getId(), r.getRoleName()));
        return map;
    }

    private Map<String, String> loadUserNameMap() {
        Map<String, String> map = new HashMap<>();
        userMapper.selectList(null).forEach(u -> map.put(
                u.getId(),
                u.getRealName() != null && !u.getRealName().isBlank() ? u.getRealName() : u.getUsername()
        ));
        return map;
    }

    private long countSafe(Long val) {
        return val == null ? 0L : val;
    }

    private String alertStatusText(String s) {
        return switch (s == null ? "" : s.toUpperCase(Locale.ROOT)) {
            case "PROCESSING" -> "处理中";
            case "RESOLVED" -> "已整改";
            case "AUTO_RESOLVED" -> "自动解除";
            case "IGNORED" -> "已忽略";
            default -> "待处理";
        };
    }
}
