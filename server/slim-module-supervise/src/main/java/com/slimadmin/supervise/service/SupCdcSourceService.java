package com.slimadmin.supervise.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.supervise.cdc.CdcOrchestratorService;
import com.slimadmin.supervise.cdc.PgTriggerCdcAdapter;
import com.slimadmin.supervise.cdc.SnapshotPollingCdcAdapter;
import com.slimadmin.supervise.domain.SupCdcEventEntity;
import com.slimadmin.supervise.domain.SupCdcSourceEntity;
import com.slimadmin.supervise.mapper.SupCdcEventMapper;
import com.slimadmin.supervise.mapper.SupCdcSourceMapper;
import com.slimadmin.supervise.model.CdcDiagnosticResult;
import com.slimadmin.supervise.model.DataChangeEvent;
import com.slimadmin.system.service.DynamicDataSourceManager;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * CDC 采集源与变更事件流业务服务
 */
@Service
@RequiredArgsConstructor
public class SupCdcSourceService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final SupCdcSourceMapper sourceMapper;
    private final SupCdcEventMapper eventMapper;
    private final DynamicDataSourceManager dsManager;
    private final CdcOrchestratorService orchestrator;
    private final PgTriggerCdcAdapter pgTriggerAdapter;
    private final SnapshotPollingCdcAdapter snapshotPollingAdapter;
    private final SupervisePipelineService pipelineService;

    public record CdcSourceRecord(
            String id,
            String sourceCode,
            String sourceName,
            String dsId,
            String dbType,
            String schemaName,
            String tableName,
            String pkColumn,
            String captureMode,
            int pollIntervalSec,
            String webhookSecret,
            boolean enabled,
            String runStatus,
            String lastError,
            String lastEventTime,
            long totalEvents,
            String remark,
            String createTime
    ) {}

    public record CdcSourceSaveRequest(
            String id,
            @NotBlank(message = "采集源编码不能为空") String sourceCode,
            @NotBlank(message = "采集源名称不能为空") String sourceName,
            String dsId,
            String dbType,
            String schemaName,
            @NotBlank(message = "监听表名不能为空") String tableName,
            String pkColumn,
            @NotBlank(message = "请选择采集模式") String captureMode,
            Integer pollIntervalSec,
            String webhookSecret,
            Boolean enabled,
            String remark
    ) {}

    public record ToggleStatusRequest(boolean enabled) {}

    public record CdcEventRecord(
            String id,
            String sourceId,
            String sourceCode,
            String tableName,
            String captureMode,
            String opType,
            String pkValue,
            String beforeJson,
            String afterJson,
            String changedFields,
            String diffJson,
            int matchedRuleCount,
            String eventTime
    ) {}

    public record WebhookPushRequest(
            String opType,
            String pkValue,
            Map<String, Object> before,
            Map<String, Object> after
    ) {}

    public PageResult<CdcSourceRecord> pageSources(String sourceName, String captureMode, long pageNum, long pageSize) {
        LambdaQueryWrapper<SupCdcSourceEntity> qw = new LambdaQueryWrapper<SupCdcSourceEntity>()
                .like(sourceName != null && !sourceName.isBlank(), SupCdcSourceEntity::getSourceName, sourceName == null ? null : sourceName.trim())
                .eq(captureMode != null && !captureMode.isBlank(), SupCdcSourceEntity::getCaptureMode, captureMode)
                .orderByDesc(SupCdcSourceEntity::getCreateTime);
        Page<SupCdcSourceEntity> page = sourceMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(),
                page.getRecords().stream().map(this::toSourceRecord).toList());
    }

    public List<CdcSourceRecord> listSourceOptions() {
        List<SupCdcSourceEntity> all = sourceMapper.selectList(
                new LambdaQueryWrapper<SupCdcSourceEntity>().orderByAsc(SupCdcSourceEntity::getSourceCode)
        );
        return all.stream().map(this::toSourceRecord).toList();
    }

    public CdcSourceRecord saveSource(CdcSourceSaveRequest req) {
        String code = req.sourceCode().trim();
        checkSourceCodeUnique(code, null);
        dsManager.validateTableName(req.tableName());
        orchestrator.findAdapter(req.captureMode());

        SupCdcSourceEntity entity = new SupCdcSourceEntity();
        applySourceFields(entity, req);
        entity.setEnabled(false);
        entity.setRunStatus("STOPPED");
        entity.setLastError("");
        entity.setTotalEvents(0L);
        sourceMapper.insert(entity);

        if (Boolean.TRUE.equals(req.enabled())) {
            orchestrator.startSource(entity);
        }
        return toSourceRecord(sourceMapper.selectById(entity.getId()));
    }

    public CdcSourceRecord updateSource(CdcSourceSaveRequest req) {
        if (req.id() == null || req.id().isBlank()) {
            throw new BusinessException(400, "采集源 ID 不能为空");
        }
        SupCdcSourceEntity existing = sourceMapper.selectById(req.id());
        if (existing == null) {
            throw new BusinessException(404, "采集源不存在");
        }
        checkSourceCodeUnique(req.sourceCode().trim(), existing.getId());
        dsManager.validateTableName(req.tableName());
        orchestrator.findAdapter(req.captureMode());

        boolean wasRunning = orchestrator.isRunning(existing.getId());
        if (wasRunning) {
            orchestrator.stopSource(existing.getId());
        }
        applySourceFields(existing, req);
        sourceMapper.updateById(existing);

        boolean wantEnabled = req.enabled() != null ? req.enabled() : wasRunning;
        if (wantEnabled) {
            orchestrator.startSource(existing);
        }
        return toSourceRecord(sourceMapper.selectById(existing.getId()));
    }

    public CdcSourceRecord toggleSourceStatus(String id, boolean enabled) {
        SupCdcSourceEntity existing = sourceMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "采集源不存在");
        }
        if (enabled) {
            orchestrator.startSource(existing);
        } else {
            orchestrator.stopSource(id);
        }
        return toSourceRecord(sourceMapper.selectById(id));
    }

    public CdcDiagnosticResult diagnoseSource(String id) {
        SupCdcSourceEntity existing = sourceMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "采集源不存在");
        }
        return orchestrator.diagnose(existing);
    }

    public void pollSourceNow(String id) {
        SupCdcSourceEntity existing = sourceMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "采集源不存在");
        }
        if ("PG_TRIGGER".equalsIgnoreCase(existing.getCaptureMode())) {
            pgTriggerAdapter.drainQueueNow();
        } else if ("SNAPSHOT_POLLING".equalsIgnoreCase(existing.getCaptureMode())) {
            snapshotPollingAdapter.pollNow(id);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteSource(String id) {
        orchestrator.stopSource(id);
        sourceMapper.deleteById(id);
    }

    public PageResult<CdcEventRecord> pageEvents(String sourceId, String opType, String pkValue, long pageNum, long pageSize) {
        LambdaQueryWrapper<SupCdcEventEntity> qw = new LambdaQueryWrapper<SupCdcEventEntity>()
                .eq(sourceId != null && !sourceId.isBlank(), SupCdcEventEntity::getSourceId, sourceId)
                .eq(opType != null && !opType.isBlank(), SupCdcEventEntity::getOpType, opType)
                .like(pkValue != null && !pkValue.isBlank(), SupCdcEventEntity::getPkValue, pkValue == null ? null : pkValue.trim())
                .orderByDesc(SupCdcEventEntity::getEventTime);
        Page<SupCdcEventEntity> page = eventMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        List<CdcEventRecord> records = page.getRecords().stream().map(this::toEventRecord).toList();
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), records);
    }

    public void cleanEvents(String sourceId) {
        if (sourceId != null && !sourceId.isBlank()) {
            eventMapper.delete(new LambdaQueryWrapper<SupCdcEventEntity>().eq(SupCdcEventEntity::getSourceId, sourceId));
        } else {
            eventMapper.delete(null);
        }
    }

    public Map<String, Object> ingestWebhook(String sourceCode, String secretHeader, WebhookPushRequest req) {
        SupCdcSourceEntity source = sourceMapper.selectOne(
                new LambdaQueryWrapper<SupCdcSourceEntity>().eq(SupCdcSourceEntity::getSourceCode, sourceCode).last("LIMIT 1")
        );
        if (source == null) {
            throw new BusinessException(404, "未找到对应的 CDC 采集源：" + sourceCode);
        }
        if (!Boolean.TRUE.equals(source.getEnabled())) {
            throw new BusinessException(400, "该 CDC 采集源尚未启用：" + sourceCode);
        }
        String expectedSecret = source.getWebhookSecret() == null ? "" : source.getWebhookSecret().trim();
        if (!expectedSecret.isEmpty() && !expectedSecret.equals(secretHeader == null ? "" : secretHeader.trim())) {
            throw new BusinessException(403, "Webhook 密钥校验失败（X-Cdc-Secret）");
        }

        DataChangeEvent evt = DataChangeEvent.build(
                source.getId(),
                source.getSourceCode(),
                source.getDsId(),
                source.getSchemaName(),
                source.getTableName(),
                "WEBHOOK",
                req.opType(),
                source.getPkColumn(),
                req.pkValue(),
                req.before(),
                req.after(),
                LocalDateTime.now()
        );
        SupCdcEventEntity saved = pipelineService.onChangeEvent(evt);
        return Map.of(
                "eventId", saved.getId(),
                "matchedRuleCount", saved.getMatchedRuleCount(),
                "changedFields", evt.changedFields()
        );
    }

    private void applySourceFields(SupCdcSourceEntity e, CdcSourceSaveRequest req) {
        e.setSourceCode(req.sourceCode().trim());
        e.setSourceName(req.sourceName().trim());
        e.setDsId(req.dsId() == null || req.dsId().isBlank() ? DynamicDataSourceManager.DEFAULT_DS_ID : req.dsId().trim());
        e.setDbType(req.dbType() == null || req.dbType().isBlank() ? "POSTGRESQL" : req.dbType().trim().toUpperCase(Locale.ROOT));
        e.setSchemaName(req.schemaName() == null ? "" : req.schemaName().trim());
        e.setTableName(req.tableName().trim());
        e.setPkColumn(req.pkColumn() == null || req.pkColumn().isBlank() ? "id" : req.pkColumn().trim());
        e.setCaptureMode(req.captureMode().trim().toUpperCase(Locale.ROOT));
        e.setPollIntervalSec(req.pollIntervalSec() == null || req.pollIntervalSec() < 2 ? 5 : req.pollIntervalSec());
        String secret = req.webhookSecret();
        if (secret == null || secret.isBlank()) {
            if (e.getWebhookSecret() == null || e.getWebhookSecret().isBlank()) {
                e.setWebhookSecret("slim-cdc-" + UUID.randomUUID().toString().substring(0, 12));
            }
        } else {
            e.setWebhookSecret(secret.trim());
        }
        e.setRemark(req.remark() == null ? "" : req.remark().trim());
    }

    private void checkSourceCodeUnique(String code, String excludeId) {
        LambdaQueryWrapper<SupCdcSourceEntity> qw = new LambdaQueryWrapper<SupCdcSourceEntity>()
                .eq(SupCdcSourceEntity::getSourceCode, code);
        if (excludeId != null) {
            qw.ne(SupCdcSourceEntity::getId, excludeId);
        }
        Long cnt = sourceMapper.selectCount(qw);
        if (cnt != null && cnt > 0) {
            throw new BusinessException(400, "采集源编码已存在：" + code);
        }
    }

    private CdcSourceRecord toSourceRecord(SupCdcSourceEntity e) {
        boolean runningNow = orchestrator.isRunning(e.getId());
        String liveStatus = runningNow ? "RUNNING"
                : ("ERROR".equalsIgnoreCase(e.getRunStatus()) ? "ERROR" : "STOPPED");
        return new CdcSourceRecord(
                e.getId(), e.getSourceCode(), e.getSourceName(), e.getDsId(), e.getDbType(),
                e.getSchemaName() == null ? "" : e.getSchemaName(), e.getTableName(),
                e.getPkColumn() == null ? "id" : e.getPkColumn(), e.getCaptureMode(),
                e.getPollIntervalSec() == null ? 5 : e.getPollIntervalSec(),
                e.getWebhookSecret() == null ? "" : e.getWebhookSecret(),
                runningNow, liveStatus,
                e.getLastError() == null ? "" : e.getLastError(),
                e.getLastEventTime() == null ? "" : e.getLastEventTime().format(DT_FMT),
                e.getTotalEvents() == null ? 0L : e.getTotalEvents(),
                e.getRemark() == null ? "" : e.getRemark(),
                e.getCreateTime() == null ? "" : e.getCreateTime().format(DT_FMT)
        );
    }

    private CdcEventRecord toEventRecord(SupCdcEventEntity e) {
        return new CdcEventRecord(
                e.getId(), e.getSourceId(), e.getSourceCode(), e.getTableName(), e.getCaptureMode(),
                e.getOpType(), e.getPkValue() == null ? "" : e.getPkValue(),
                e.getBeforeJson() == null ? "{}" : e.getBeforeJson(),
                e.getAfterJson() == null ? "{}" : e.getAfterJson(),
                e.getChangedFields() == null ? "[]" : e.getChangedFields(),
                e.getDiffJson() == null ? "[]" : e.getDiffJson(),
                e.getMatchedRuleCount() == null ? 0 : e.getMatchedRuleCount(),
                e.getEventTime() == null ? "" : e.getEventTime().format(DT_FMT)
        );
    }
}
