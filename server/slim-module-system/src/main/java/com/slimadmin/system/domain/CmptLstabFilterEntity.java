package com.slimadmin.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 列表快捷筛选标签
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("cmpt_lstab_filter")
public class CmptLstabFilterEntity extends BaseEntity {
    private String lstabId;
    private String groupName;
    private String label;
    private String conditionsJson;
    private Boolean isDefault;
    private Integer sortNo;
    private Boolean disabled;
}
