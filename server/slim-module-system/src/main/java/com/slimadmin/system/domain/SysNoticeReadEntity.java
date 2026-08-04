package com.slimadmin.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
@TableName("sys_notice_read")
public class SysNoticeReadEntity {
    private String noticeId;
    private String userId;
    private LocalDateTime readTime;
}
