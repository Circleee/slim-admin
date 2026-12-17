package com.slimadmin.cmpt.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 低代码列表模型主配置（ls-tab）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("cmpt_lstab")
public class CmptLstabEntity extends BaseEntity {
    private String listCode;
    private String listName;
    private String resId;
    private String rowKey;
    private Boolean showSearch;
    private Integer queryCols;
    private Boolean showIndex;
    private Boolean showSelection;
    private Boolean showPager;
    private Integer pageSize;
    private String pageSizes;
    private String defaultSortField;
    private String defaultSortOrder;
    private Boolean enableExport;
    private Boolean allowWrite;
    private Boolean showSummary;
    private Integer operColWidth;
    private Boolean fixedOper;
    private Boolean builtin;
    private Boolean disabled;
    private String remark;
}
