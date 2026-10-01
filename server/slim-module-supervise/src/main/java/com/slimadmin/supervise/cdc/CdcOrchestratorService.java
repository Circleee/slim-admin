package com.slimadmin.supervise.cdc;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.supervise.domain.SupCdcSourceEntity;
import com.slimadmin.supervise.mapper.SupCdcSourceMapper;
import com.slimadmin.supervise.model.CdcDiagnosticResult;
import com.slimadmin.supervise.model.DataChangeEvent;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.function.Consumer;

/**
 * CDC 采集编排器：统一调度多适配器生命周期、诊断与运行状态回写
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CdcOrchestratorService {

    private final List<CdcCollectorAdapter> adapters;
    private final SupCdcSourceMapper sourceMapper;

    private volatile Consumer<DataChangeEvent> eventSink;

    public void bindEventSink(Consumer<DataChangeEvent> sink) {
        this.eventSink = sink;
    }

    public CdcCollectorAdapter findAdapter(String captureMode) {
        return adapters.stream()
                .filter(a -> a.supports(captureMode))
                .findFirst()
                .orElseThrow(() -> new BusinessException(400, "不支持的 CDC 采集模式：" + captureMode));
    }

    public CdcDiagnosticResult diagnose(SupCdcSourceEntity source) {
        return findAdapter(source.getCaptureMode()).diagnose(source);
    }

    public void startSource(SupCdcSourceEntity source) {
        if (source == null || source.getId() == null) return;
        Consumer<DataChangeEvent> sink = this.eventSink;
        if (sink == null) {
            throw new BusinessException(500, "事件处理流水线尚未就绪");
        }
        stopSource(source.getId());
        CdcCollectorAdapter adapter = findAdapter(source.getCaptureMode());
        try {
            adapter.start(source, sink, errMsg -> markError(source.getId(), errMsg));
            updateRunState(source.getId(), true, "RUNNING", "");
        } catch (Exception ex) {
            String msg = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            updateRunState(source.getId(), false, "ERROR", truncate(msg, 800));
            throw (ex instanceof BusinessException be) ? be : new BusinessException(400, "启动 CDC 采集源失败：" + msg);
        }
    }

    public void stopSource(String sourceId) {
        if (sourceId == null || sourceId.isBlank()) return;
        for (CdcCollectorAdapter adapter : adapters) {
            try {
                if (adapter.isRunning(sourceId)) {
                    adapter.stop(sourceId);
                }
            } catch (Exception e) {
                log.debug("停止采集源跳过：id={}, err={}", sourceId, e.getMessage());
            }
        }
        updateRunState(sourceId, false, "STOPPED", "");
    }

    public boolean isRunning(String sourceId) {
        return adapters.stream().anyMatch(a -> a.isRunning(sourceId));
    }

    public void startAllEnabledSources() {
        List<SupCdcSourceEntity> enabledSources = sourceMapper.selectList(
                new LambdaQueryWrapper<SupCdcSourceEntity>().eq(SupCdcSourceEntity::getEnabled, true)
        );
        for (SupCdcSourceEntity src : enabledSources) {
            try {
                startSource(src);
            } catch (Exception e) {
                log.warn("自动启动 CDC 采集源失败：code={}, err={}", src.getSourceCode(), e.getMessage());
            }
        }
        log.info("CDC 采集编排器启动完成：启用监听源 {} 个", enabledSources.size());
    }

    @PreDestroy
    public void shutdownAll() {
        try {
            List<SupCdcSourceEntity> all = sourceMapper.selectList(null);
            for (SupCdcSourceEntity src : all) {
                for (CdcCollectorAdapter adapter : adapters) {
                    try {
                        if (adapter.isRunning(src.getId())) {
                            adapter.stop(src.getId());
                        }
                    } catch (Exception ignored) {
                    }
                }
            }
        } catch (Exception e) {
            log.debug("停机阶段跳过编排器数据库扫描，交由各 CDC 适配器自行清理：{}", e.getMessage());
        }
    }

    private void markError(String sourceId, String errMsg) {
        updateRunState(sourceId, false, "ERROR", truncate(errMsg, 800));
    }

    private void updateRunState(String sourceId, boolean enabled, String status, String lastError) {
        SupCdcSourceEntity existing = sourceMapper.selectById(sourceId);
        if (existing == null) return;
        existing.setEnabled(enabled);
        existing.setRunStatus(status);
        existing.setLastError(lastError == null ? "" : lastError);
        sourceMapper.updateById(existing);
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }
}
