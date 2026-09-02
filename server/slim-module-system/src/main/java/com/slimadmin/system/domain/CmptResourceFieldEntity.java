package com.slimadmin.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 数据资源字段元数据
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("cmpt_resource_field")
public class CmptResourceFieldEntity extends BaseEntity {
    private String resId;
    private String fieldName;
    private String fieldLabel;
    private String dataType;
    private String jdbcType;
    private Integer fieldLength;
    private Boolean isPk;
    private String defaultOp;
    private Integer sortNo;
}
