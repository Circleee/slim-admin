package com.slimadmin.supervise.cdc;

import com.slimadmin.supervise.domain.SupCdcSourceEntity;
import com.slimadmin.supervise.model.CdcDiagnosticResult;
import com.slimadmin.supervise.model.DataChangeEvent;

import java.util.function.Consumer;

/**
 * 跨库可插拔 CDC 采集适配器 SPI（屏蔽 Debezium / 触发器 / 快照轮询 / Webhook 底层差异）
 */
public interface CdcCollectorAdapter {

    /** 是否支持该采集模式 */
    boolean supports(String captureMode);

    /** 前置环境诊断（数据库版本、WAL/Binlog、权限、表存在性等） */
    CdcDiagnosticResult diagnose(SupCdcSourceEntity source);

    /** 启动采集，将标准化变更事件推入 sink，运行期异常回调 errorHandler */
    void start(SupCdcSourceEntity source, Consumer<DataChangeEvent> sink, Consumer<String> errorHandler);

    /** 停止指定采集源并释放资源（关闭引擎/停止轮询/卸载触发器） */
    void stop(String sourceId);

    /** 采集源当前是否处于运行态 */
    boolean isRunning(String sourceId);
}
