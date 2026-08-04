package com.slimadmin.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_notice")
public class SysNoticeEntity extends BaseEntity {
    private String title;
    private String noticeType;
    private String content;
    private String status;
    private String targetScope;
    private String targetIds;
    private LocalDateTime publishTime;
}
