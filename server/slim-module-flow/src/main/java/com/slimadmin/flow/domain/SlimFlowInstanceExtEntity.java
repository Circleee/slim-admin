package com.slimadmin.flow.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("slim_flow_instance_ext")
public class SlimFlowInstanceExtEntity extends BaseEntity {
    private Long instanceId;
    private String instanceNo;
    private Long defId;
    private String flowCode;
    private String flowName;
    private String title;
    private String bizType;
    private String bizKey;
    private String bizRef;
    private String bizSummary;
    private String attachmentsJson;
    private String starterId;
    private String starterName;
    private String starterOrgId;
    private String starterOrgName;
    private String bizStatus;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
}
