package com.slimadmin.supervise.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 数据监督四色报警等级与分级策略配置
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sup_alert_level")
public class SupAlertLevelEntity extends BaseEntity {
    /** 等级编码：RED / ORANGE / YELLOW / BLUE 或自定义大写编码 */
    private String levelCode;
    /** 等级名称：红色预警 / 橙色预警 / 黄色预警 / 蓝色预警 */
    private String levelName;
    /** 主题色值（HEX），如 #dc2626 */
    private String colorHex;
    /** Element Plus 标签语义类型：danger / warning / primary / info / success */
    private String tagType;
    /** 严重程度排序（越小越严重） */
    private Integer sortNo;
    /** 默认静默去重分钟数 */
    private Integer defaultSilenceMinutes;
    /** 要求处置时限 SLA（分钟，0 表示不限） */
    private Integer slaMinutes;
    /** 是否默认推送站内通知 */
    private Boolean notifyInApp;
    /** 该等级专属群机器人 Webhook 地址 */
    private String notifyWebhookUrl;
    /** 分管处理角色 ID 列表（JSON 数组） */
    private String handlerRoleIds;
    /** 分管指定责任人 ID 列表（JSON 数组） */
    private String handlerUserIds;
    /** 独立分级预警菜单路由，如 /sup/alerts/RED */
    private String routePath;
    /** 等级说明与响应要求 */
    private String description;
    /** 是否内置四色核心等级（不可删除） */
    private Boolean builtin;
    /** 是否启用 */
    private Boolean enabled;
}
