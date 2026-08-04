package com.slimadmin.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_dict_type")
public class SysDictTypeEntity extends BaseEntity {
    private String dictName;
    private String dictType;
    private Boolean disabled;
    private String remark;
    /** 字典来源：STATIC 静态字典项 / TABLE 引用物理表 */
    private String sourceType;
    /** 是否为树形多级字典 */
    private Boolean isTree;
    private String dsId;
    private String tableName;
    private String valueCol;
    private String labelCol;
    private String parentCol;
    private String sortCol;
    private Boolean filterDeleted;
}
