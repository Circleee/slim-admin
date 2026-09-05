package com.slimadmin.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 列表模型字段配置（展示列 COLUMN 与 查询条件 QUERY）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("cmpt_lstab_field")
public class CmptLstabFieldEntity extends BaseEntity {
    private String lstabId;
    private String fieldUsage;
    private String fieldName;
    private String label;
    private Boolean visible;
    private Integer sortNo;
    private String width;
    private String minWidth;
    private String align;
    private String fixed;
    private Boolean sortable;
    private Boolean exportable;
    private String renderType;
    private String dictType;
    private String staticOptions;
    private String formatExpr;
    private String queryOp;
    private String controlType;
    private String defaultValue;
    private String placeholder;
    private String extraProps;
    private String summaryType;
    private Boolean detailVisible;
    private Boolean formVisible;
    private Boolean formRequired;
    private Boolean formReadonly;
    private String formControlType;
}
