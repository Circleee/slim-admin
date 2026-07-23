package com.slimadmin.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_org")
public class SysOrgEntity extends BaseEntity {

    private String orgCode;
    private String orgName;
    private String parentId;
    private String ancestors;
    private String areaCode;
    private String areaName;
    private String orgType;
    private String shortName;
    private Boolean independent;
    private Boolean formal;
    private Boolean disabled;
    private Integer sortNo;
    private String address;
}
