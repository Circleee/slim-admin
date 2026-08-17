package com.slimadmin.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_job")
public class SysJobEntity extends BaseEntity {
    private String jobName;
    private String jobGroup;
    private String handlerCode;
    private String cronExpression;
    private String jobParam;
    private Boolean concurrent;
    private Boolean enabled;
    private LocalDateTime lastRunTime;
    private Integer lastRunStatus;
    private String remark;
}
