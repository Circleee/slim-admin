package com.slimadmin.flow.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("slim_flow_category")
public class SlimFlowCategoryEntity extends BaseEntity {
    private String catCode;
    private String catName;
    private String icon;
    private Integer sortNo;
    private Boolean disabled;
}
