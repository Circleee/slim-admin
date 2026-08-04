package com.slimadmin.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_dict_data")
public class SysDictDataEntity extends BaseEntity {
    private String dictType;
    /** 上级字典项 ID（'0' 表示顶级节点） */
    private String parentId;
    private String dictLabel;
    private String dictValue;
    private String tagType;
    private Integer sortNo;
    private Boolean isDefault;
    private Boolean disabled;
    private String remark;
}
