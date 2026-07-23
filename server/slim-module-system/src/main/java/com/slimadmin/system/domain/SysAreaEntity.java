package com.slimadmin.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_area")
public class SysAreaEntity extends BaseEntity {

    private String areaCode;
    private String areaName;
    private String areaType;
    private String parentId;
    private String shortName;
    private String pinyin;
    private Integer sortNo;
    private Boolean disabled;
}
