package com.slimadmin.supervise.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 标准化 CDC 数据变更事件流记录
 */
@Data
@TableName("sup_cdc_event")
public class SupCdcEventEntity {
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String sourceId;
    private String sourceCode;
    private String tableName;
    private String captureMode;
    /** INSERT / UPDATE / DELETE */
    private String opType;
    private String pkValue;
    private String beforeJson;
    private String afterJson;
    private String changedFields;
    private String diffJson;
    private Integer matchedRuleCount;
    private LocalDateTime eventTime;
}
