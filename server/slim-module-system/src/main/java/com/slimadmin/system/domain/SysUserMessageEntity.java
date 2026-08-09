package com.slimadmin.system.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 个人站内信实体
 */
@Data
@TableName("sys_user_message")
public class SysUserMessageEntity {

    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    private String userId;
    private String category;
    private String level;
    private String title;
    private String content;
    private String bizType;
    private String bizId;
    private String targetRoute;
    private String senderName;
    private Boolean isRead;
    private LocalDateTime readTime;
    private LocalDateTime createTime;

    @TableLogic(value = "0", delval = "1")
    private Integer deleted;
}
