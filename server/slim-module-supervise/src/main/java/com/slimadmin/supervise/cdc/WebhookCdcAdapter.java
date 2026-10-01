package com.slimadmin.supervise.cdc;

import com.slimadmin.supervise.domain.SupCdcSourceEntity;
import com.slimadmin.supervise.model.CdcDiagnosticResult;
import com.slimadmin.supervise.model.DataChangeEvent;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * 标准 HTTP Webhook 推送 CDC 适配器（用于承接外部 Flink CDC / Debezium Server / Canal / 异构系统推流）
 */
@Component
public class WebhookCdcAdapter implements CdcCollectorAdapter {

    public static final String MODE = "WEBHOOK";

    private final Set<String> activeIds = ConcurrentHashMap.newKeySet();

    @Override
    public boolean supports(String captureMode) {
        return MODE.equalsIgnoreCase(captureMode);
    }

    @Override
    public CdcDiagnosticResult diagnose(SupCdcSourceEntity source) {
        boolean hasSecret = source.getWebhookSecret() != null && !source.getWebhookSecret().isBlank();
        return new CdcDiagnosticResult(
                true,
                MODE,
                "HTTP Push",
                "JSON",
                "Webhook 推流接入已就绪（兼容 Flink CDC / Debezium Server / Canal）",
                List.of(
                        new CdcDiagnosticResult.CheckItem("推流接口路径", true, "POST /api/sup/cdc/webhook/" + source.getSourceCode()),
                        new CdcDiagnosticResult.CheckItem("密钥鉴权配置", hasSecret,
                                hasSecret ? "已配置 X-Cdc-Secret 请求头密钥校验" : "未设置密钥（建议配置 X-Cdc-Secret 防止未授权推送）")
                ),
                "外部流计算引擎或异构业务系统直接 POST 标准变更 JSON 即可进入实时规则引擎与预警台账。"
        );
    }

    @Override
    public void start(SupCdcSourceEntity source, Consumer<DataChangeEvent> sink, Consumer<String> errorHandler) {
        activeIds.add(source.getId());
    }

    @Override
    public void stop(String sourceId) {
        activeIds.remove(sourceId);
    }

    @Override
    public boolean isRunning(String sourceId) {
        return activeIds.contains(sourceId);
    }
}
