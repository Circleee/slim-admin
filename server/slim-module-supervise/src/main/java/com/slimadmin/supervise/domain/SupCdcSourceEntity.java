package com.slimadmin.supervise.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * CDC 数据变更监听源配置
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sup_cdc_source")
public class SupCdcSourceEntity extends BaseEntity {
    private String sourceCode;
    private String sourceName;
    /** 数据源 ID（默认 DEFAULT 表示主库） */
    private String dsId;
    /** 数据库类型：POSTGRESQL / MYSQL */
    private String dbType;
    /** Schema 或库名 */
    private String schemaName;
    /** 监听物理表名 */
    private String tableName;
    /** 主键字段名 */
    private String pkColumn;
    /** 采集模式：DEBEZIUM_WAL / DEBEZIUM_MYSQL / PG_TRIGGER / SNAPSHOT_POLLING / WEBHOOK */
    private String captureMode;
    /** 轮询间隔秒数（SNAPSHOT_POLLING 模式使用） */
    private Integer pollIntervalSec;
    /** Webhook 签名密钥（WEBHOOK 模式使用） */
    private String webhookSecret;
    /** 是否启用 */
    private Boolean enabled;
    /** 运行状态：STOPPED / RUNNING / ERROR */
    private String runStatus;
    /** 最近错误信息 */
    private String lastError;
    /** 最近捕获事件时间 */
    private LocalDateTime lastEventTime;
    /** 累计捕获事件总数 */
    private Long totalEvents;
    private String remark;
}
