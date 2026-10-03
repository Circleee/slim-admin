package com.slimadmin.supervise.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.supervise.domain.SupAlertLevelEntity;
import com.slimadmin.supervise.domain.SupRuleEntity;
import com.slimadmin.supervise.engine.SuperviseRuleEngine;
import com.slimadmin.supervise.mapper.SupCdcSourceMapper;
import com.slimadmin.supervise.mapper.SupRuleMapper;
import com.slimadmin.supervise.model.DataChangeEvent;
import com.slimadmin.system.service.DynamicDataSourceManager;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 动态监督规则配置、热加载与在线试跑沙箱服务
 */
@Service
@RequiredArgsConstructor
public class SupRuleService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final SupRuleMapper ruleMapper;
    private final SupCdcSourceMapper sourceMapper;
    private final SupAlertLevelService levelService;
    private final SuperviseRuleEngine ruleEngine;
    private final SupervisePipelineService pipelineService;

    public record RuleRecord(
            String id,
            String ruleCode,
            String ruleName,
            String ruleType,
            String sourceId,
            String sourceName,
            String dsId,
            String opTypes,
            String configJson,
            String severity,
            String severityName,
            String severityColor,
            String severityTagType,
            int silenceMinutes,
            String messageTemplate,
            boolean notifyInApp,
            String notifyWebhookUrl,
            String cronExpression,
            boolean autoResolve,
            String resolveExpr,
            boolean enabled,
            String lastTriggerTime,
            long triggerCount,
            String remark,
            String createTime
    ) {}

    public record RuleSaveRequest(
            String id,
            @NotBlank(message = "规则编码不能为空") String ruleCode,
            @NotBlank(message = "规则名称不能为空") String ruleName,
            @NotBlank(message = "请选择规则类型") String ruleType,
            String sourceId,
            String dsId,
            String opTypes,
            @NotBlank(message = "规则配置不能为空") String configJson,
            String severity,
            Integer silenceMinutes,
            String messageTemplate,
            Boolean notifyInApp,
            String notifyWebhookUrl,
            String cronExpression,
            Boolean autoResolve,
            String resolveExpr,
            Boolean enabled,
            String remark
    ) {}

    public record RuleSimulateRequest(
            @NotBlank(message = "请选择规则类型") String ruleType,
            String ruleName,
            String opTypes,
            String configJson,
            String severity,
            String messageTemplate,
            String dsId,
            String sampleTable,
            String sampleOp,
            String samplePk,
            Map<String, Object> before,
            Map<String, Object> after
    ) {}

    public PageResult<RuleRecord> pageRules(
            String ruleName,
            String ruleType,
            String severity,
            Boolean enabled,
            long pageNum,
            long pageSize
    ) {
        String normalizedSeverity = (severity != null && !severity.isBlank())
                ? levelService.normalizeLevelCode(severity) : null;
        LambdaQueryWrapper<SupRuleEntity> qw = new LambdaQueryWrapper<SupRuleEntity>()
                .like(ruleName != null && !ruleName.isBlank(), SupRuleEntity::getRuleName, ruleName == null ? null : ruleName.trim())
                .eq(ruleType != null && !ruleType.isBlank(), SupRuleEntity::getRuleType, ruleType)
                .eq(normalizedSeverity != null, SupRuleEntity::getSeverity, normalizedSeverity)
                .eq(enabled != null, SupRuleEntity::getEnabled, enabled)
                .orderByDesc(SupRuleEntity::getCreateTime);
        Page<SupRuleEntity> page = ruleMapper.selectPage(new Page<>(pageNum, pageSize), qw);

        Map<String, String> sourceNames = new HashMap<>();
        sourceMapper.selectList(null).forEach(s -> sourceNames.put(s.getId(), s.getSourceName()));
        Map<String, SupAlertLevelEntity> levelMap = levelService.loadLevelEntityMap();

        List<RuleRecord> records = page.getRecords().stream()
                .map(r -> toRuleRecord(r, sourceNames, levelMap))
                .toList();
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), records);
    }

    @Transactional(rollbackFor = Exception.class)
    public RuleRecord saveRule(RuleSaveRequest req) {
        checkRuleCodeUnique(req.ruleCode().trim(), null);
        validateRuleRequest(req);

        SupRuleEntity entity = new SupRuleEntity();
        applyRuleFields(entity, req);
        entity.setTriggerCount(0L);
        ruleMapper.insert(entity);
        pipelineService.reloadAllRulesAndSchedules();
        return toRuleRecord(ruleMapper.selectById(entity.getId()), Map.of(), levelService.loadLevelEntityMap());
    }

    @Transactional(rollbackFor = Exception.class)
    public RuleRecord updateRule(RuleSaveRequest req) {
        if (req.id() == null || req.id().isBlank()) {
            throw new BusinessException(400, "规则 ID 不能为空");
        }
        SupRuleEntity existing = ruleMapper.selectById(req.id());
        if (existing == null) {
            throw new BusinessException(404, "监督规则不存在");
        }
        checkRuleCodeUnique(req.ruleCode().trim(), existing.getId());
        validateRuleRequest(req);

        applyRuleFields(existing, req);
        ruleMapper.updateById(existing);
        pipelineService.reloadAllRulesAndSchedules();
        return toRuleRecord(ruleMapper.selectById(existing.getId()), Map.of(), levelService.loadLevelEntityMap());
    }

    @Transactional(rollbackFor = Exception.class)
    public void toggleRuleStatus(String id, boolean enabled) {
        SupRuleEntity existing = ruleMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "监督规则不存在");
        }
        existing.setEnabled(enabled);
        ruleMapper.updateById(existing);
        pipelineService.reloadAllRulesAndSchedules();
    }

    public SuperviseRuleEngine.RuleEvalResult runSqlRuleNow(String id) {
        return pipelineService.runSqlRuleNow(id);
    }

    public SuperviseRuleEngine.RuleEvalResult simulateRule(RuleSimulateRequest req) {
        ruleEngine.validateRuleConfig(req.ruleType(), req.configJson());
        SupRuleEntity draft = new SupRuleEntity();
        draft.setId("simulate");
        draft.setRuleName(req.ruleName() == null || req.ruleName().isBlank() ? "试跑规则" : req.ruleName());
        draft.setRuleType(req.ruleType());
        draft.setOpTypes(req.opTypes());
        draft.setConfigJson(req.configJson());
        draft.setSeverity(levelService.normalizeLevelCode(req.severity()));
        draft.setMessageTemplate(req.messageTemplate());
        draft.setDsId(req.dsId() == null || req.dsId().isBlank() ? DynamicDataSourceManager.DEFAULT_DS_ID : req.dsId());

        if ("SQL_SCHEDULE".equalsIgnoreCase(req.ruleType())) {
            return ruleEngine.evaluateSqlRule(draft);
        }

        DataChangeEvent sample = DataChangeEvent.build(
                "sim",
                "sandbox",
                draft.getDsId(),
                "slim_admin",
                req.sampleTable() == null || req.sampleTable().isBlank() ? "sample_table" : req.sampleTable(),
                "SANDBOX",
                req.sampleOp() == null || req.sampleOp().isBlank() ? "UPDATE" : req.sampleOp(),
                "id",
                req.samplePk(),
                req.before(),
                req.after(),
                LocalDateTime.now()
        );
        return ruleEngine.evaluateCdcRule(draft, sample, true);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteRule(String id) {
        ruleMapper.deleteById(id);
        pipelineService.reloadAllRulesAndSchedules();
    }

    private void applyRuleFields(SupRuleEntity e, RuleSaveRequest req) {
        e.setRuleCode(req.ruleCode().trim());
        e.setRuleName(req.ruleName().trim());
        e.setRuleType(req.ruleType().trim().toUpperCase(Locale.ROOT));
        e.setSourceId(req.sourceId() == null ? "" : req.sourceId().trim());
        e.setDsId(req.dsId() == null || req.dsId().isBlank() ? DynamicDataSourceManager.DEFAULT_DS_ID : req.dsId().trim());
        e.setOpTypes(req.opTypes() == null ? "INSERT,UPDATE,DELETE" : req.opTypes().trim().toUpperCase(Locale.ROOT));
        e.setConfigJson(req.configJson().trim());
        String levelCode = levelService.normalizeLevelCode(req.severity());
        SupAlertLevelEntity level = levelService.findByCode(levelCode);
        e.setSeverity(levelCode);
        int defaultSilence = level != null && level.getDefaultSilenceMinutes() != null ? level.getDefaultSilenceMinutes() : 5;
        e.setSilenceMinutes(req.silenceMinutes() == null ? defaultSilence : Math.max(0, req.silenceMinutes()));
        e.setMessageTemplate(req.messageTemplate() == null ? "" : req.messageTemplate().trim());
        boolean defaultNotify = level == null || !Boolean.FALSE.equals(level.getNotifyInApp());
        e.setNotifyInApp(req.notifyInApp() == null ? defaultNotify : req.notifyInApp());
        e.setNotifyWebhookUrl(req.notifyWebhookUrl() == null ? "" : req.notifyWebhookUrl().trim());
        e.setCronExpression(req.cronExpression() == null ? "" : req.cronExpression().trim());
        boolean supportsAutoResolve = !"CDC_WINDOW".equalsIgnoreCase(e.getRuleType());
        boolean autoResolveEnabled = supportsAutoResolve && Boolean.TRUE.equals(req.autoResolve());
        e.setAutoResolve(autoResolveEnabled);
        boolean supportsResolveExpr = "CDC_CONDITION".equalsIgnoreCase(e.getRuleType())
                || "CDC_EXPR".equalsIgnoreCase(e.getRuleType());
        e.setResolveExpr(autoResolveEnabled && supportsResolveExpr && req.resolveExpr() != null
                ? req.resolveExpr().trim() : "");
        if (req.enabled() != null) {
            e.setEnabled(req.enabled());
        } else if (e.getEnabled() == null) {
            e.setEnabled(true);
        }
        e.setRemark(req.remark() == null ? "" : req.remark().trim());
    }

    private void validateRuleRequest(RuleSaveRequest req) {
        ruleEngine.validateRuleConfig(req.ruleType(), req.configJson());
        if (Boolean.TRUE.equals(req.autoResolve()) && req.resolveExpr() != null && !req.resolveExpr().isBlank()) {
            ruleEngine.validateResolveExpression(req.resolveExpr());
        }
        if ("SQL_SCHEDULE".equalsIgnoreCase(req.ruleType())) {
            if (req.cronExpression() != null && !req.cronExpression().isBlank()) {
                try {
                    CronExpression.parse(req.cronExpression().trim());
                } catch (IllegalArgumentException e) {
                    throw new BusinessException(400, "Cron 表达式格式错误（标准 6 位，例如 0 */15 * * * ?）");
                }
            }
        } else if (req.sourceId() == null || req.sourceId().isBlank()) {
            throw new BusinessException(400, "CDC 实时规则请先选择绑定的采集源");
        }
    }

    private void checkRuleCodeUnique(String code, String excludeId) {
        LambdaQueryWrapper<SupRuleEntity> qw = new LambdaQueryWrapper<SupRuleEntity>()
                .eq(SupRuleEntity::getRuleCode, code);
        if (excludeId != null) {
            qw.ne(SupRuleEntity::getId, excludeId);
        }
        Long cnt = ruleMapper.selectCount(qw);
        if (cnt != null && cnt > 0) {
            throw new BusinessException(400, "规则编码已存在：" + code);
        }
    }

    private RuleRecord toRuleRecord(
            SupRuleEntity r,
            Map<String, String> sourceNames,
            Map<String, SupAlertLevelEntity> levelMap
    ) {
        String code = levelService.normalizeLevelCode(r.getSeverity());
        return new RuleRecord(
                r.getId(), r.getRuleCode(), r.getRuleName(), r.getRuleType(),
                r.getSourceId() == null ? "" : r.getSourceId(),
                sourceNames.getOrDefault(r.getSourceId(), ""),
                r.getDsId() == null ? DynamicDataSourceManager.DEFAULT_DS_ID : r.getDsId(),
                r.getOpTypes() == null ? "" : r.getOpTypes(),
                r.getConfigJson() == null ? "{}" : r.getConfigJson(),
                code,
                levelService.getDisplayName(code, levelMap),
                levelService.getColorHex(code, levelMap),
                levelService.getTagType(code, levelMap),
                r.getSilenceMinutes() == null ? 5 : r.getSilenceMinutes(),
                r.getMessageTemplate() == null ? "" : r.getMessageTemplate(),
                !Boolean.FALSE.equals(r.getNotifyInApp()),
                r.getNotifyWebhookUrl() == null ? "" : r.getNotifyWebhookUrl(),
                r.getCronExpression() == null ? "" : r.getCronExpression(),
                Boolean.TRUE.equals(r.getAutoResolve()),
                r.getResolveExpr() == null ? "" : r.getResolveExpr(),
                Boolean.TRUE.equals(r.getEnabled()),
                r.getLastTriggerTime() == null ? "" : r.getLastTriggerTime().format(DT_FMT),
                r.getTriggerCount() == null ? 0L : r.getTriggerCount(),
                r.getRemark() == null ? "" : r.getRemark(),
                r.getCreateTime() == null ? "" : r.getCreateTime().format(DT_FMT)
        );
    }
}
