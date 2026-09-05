package com.slimadmin.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 自定义选择弹窗模型（复用 cmpt_resource 物理表 / SQL 脚本资源）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("cmpt_dialog")
public class CmptDialogEntity extends BaseEntity {
    private String dialogCode;
    private String dialogName;
    private String resId;
    /** SINGLE 单选 / MULTIPLE 多选 */
    private String selectionMode;
    private String valueField;
    private String labelField;
    /** JSON 数组：额外回传字段名 */
    private String returnFields;
    /** JSON 数组：显示列配置 */
    private String displayColumns;
    /** JSON 数组：搜索条件配置 */
    private String searchFields;
    private String dialogWidth;
    private Integer pageSize;
    private Boolean disabled;
    private String remark;
}
