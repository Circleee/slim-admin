package com.slimadmin.system.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 通知发送日志实体
 */
@Data
@TableName("sys_notify_log")
public class SysNotifyLogEntity {

    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    private String channelCode;
    private String channelName;
    private String channelType;
    private String category;
    private String title;
    private Integer recipientCount;
    private String recipientSummary;
    private String bizType;
    private String bizId;
    private String status;
    private String errorMsg;
    private Long costMs;
    private LocalDateTime createTime;
}
