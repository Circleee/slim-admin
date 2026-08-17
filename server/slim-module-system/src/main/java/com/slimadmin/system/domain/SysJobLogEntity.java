package com.slimadmin.system.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_job_log")
public class SysJobLogEntity {

    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String jobId;
    private String jobName;
    private String handlerCode;
    private String jobParam;
    private String triggerType;
    private Integer status;
    private Long costMs;
    private String message;
    private String errorDetail;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
}
