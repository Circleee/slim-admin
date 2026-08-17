package com.slimadmin.system.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_oper_log")
public class SysOperLogEntity {

    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String module;
    private String action;
    private String method;
    private String httpMethod;
    private String requestUrl;
    private String operUserId;
    private String operUsername;
    private String operRealName;
    private String operOrgName;
    private String operIp;
    private String requestParams;
    private String responseSummary;
    private Integer status;
    private String errorMsg;
    private Long costMs;
    private LocalDateTime operTime;
}
