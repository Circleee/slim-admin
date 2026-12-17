package com.slimadmin.supervise.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 动态数据监督规则定义
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sup_rule")
public class SupRuleEntity extends BaseEntity {
    private String ruleCode;
    private String ruleName;
    /** CDC_CONDITION / CDC_EXPR / CDC_WINDOW / SQL_SCHEDULE */
    private String ruleType;
    /** 绑定的 CDC 采集源 ID（CDC 类规则使用） */
    private String sourceId;
    /** 绑定的数据源 ID（SQL_SCHEDULE 使用） */
    private String dsId;
    /** 监听的操作类型（逗号分隔：INSERT,UPDATE,DELETE） */
    private String opTypes;
    /** 规则配置 JSON（条件组 / 表达式 / 窗口参数 / 检测 SQL） */
    private String configJson;
    /** 告警级别：RED / ORANGE / YELLOW / BLUE */
    private String severity;
    /** 静默去重分钟数（同规则+同主键冷却时间） */
    private Integer silenceMinutes;
    /** 动态消息模板（支持 ${table} / ${pk} / ${op} / ${changedFields} / ${after.xxx}） */
    private String messageTemplate;
    /** 是否推送站内通知 */
    private Boolean notifyInApp;
    /** 可选群机器人 Webhook 回调地址 */
    private String notifyWebhookUrl;
    /** Cron 表达式（SQL_SCHEDULE 定时巡检使用） */
    private String cronExpression;
    /** 异常恢复后是否自动解除未闭环预警 */
    private Boolean autoResolve;
    /** 可选：CDC 规则自定义恢复判定表达式（留空则同主键不再命中触发条件时自动解除） */
    private String resolveExpr;
    private Boolean enabled;
    private LocalDateTime lastTriggerTime;
    private Long triggerCount;
    private String remark;
}
