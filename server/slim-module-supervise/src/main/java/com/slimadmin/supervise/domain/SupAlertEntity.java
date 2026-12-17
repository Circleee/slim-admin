package com.slimadmin.supervise.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 数据监督预警台账与处置闭环记录
 */
@Data
@TableName("sup_alert")
public class SupAlertEntity {
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String ruleId;
    private String ruleCode;
    private String ruleName;
    private String sourceCode;
    private String tableName;
    private String eventId;
    private String opType;
    private String pkValue;
    /** RED / ORANGE / YELLOW / BLUE */
    private String severity;
    private String title;
    private String summary;
    private String beforeJson;
    private String afterJson;
    private String diffJson;
    private String hitTraceJson;
    /** OPEN / PROCESSING / RESOLVED / IGNORED */
    private String status;
    private String handlerUserId;
    private String handlerName;
    private String handleNote;
    private LocalDateTime handleTime;
    private LocalDateTime createTime;
}
