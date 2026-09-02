package com.slimadmin.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 数据资源定义（物理表 / 视图 / SQL 查询脚本统一元模型）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("cmpt_resource")
public class CmptResourceEntity extends BaseEntity {
    private String resCode;
    private String resName;
    private String resType;
    private String dsId;
    private String tableName;
    private Boolean isView;
    private String sqlText;
    private String pkField;
    private String remark;
}
