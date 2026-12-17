package com.slimadmin.flow.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("slim_flow_def_ext")
public class SlimFlowDefExtEntity extends BaseEntity {
    private Long defId;
    private String flowCode;
    private String flowName;
    private String catId;
    private String appId;
    private String icon;
    private String themeColor;
    private String titleTmpl;
    private String bizType;
    private String bizRef;
    private String varSchemaJson;
    private String uiJson;
    private String nodeExtJson;
    private String edgeCondJson;
    private String starterScopeJson;
    private String remark;
}
