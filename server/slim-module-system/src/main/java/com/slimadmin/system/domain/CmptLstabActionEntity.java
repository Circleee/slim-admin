package com.slimadmin.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 列表头部与行内操作按钮配置
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("cmpt_lstab_action")
public class CmptLstabActionEntity extends BaseEntity {
    private String lstabId;
    private String actionCode;
    private String actionName;
    private String position;
    private String btnType;
    private String icon;
    private String actionType;
    private String actionTarget;
    private String confirmText;
    private String permCode;
    private Integer sortNo;
    private Boolean disabled;
}
