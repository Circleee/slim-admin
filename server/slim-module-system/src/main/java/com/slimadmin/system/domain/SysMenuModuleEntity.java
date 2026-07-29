package com.slimadmin.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 菜单模块表（支持同一套后台权限体系下按模块划分管理后台与多个独立前台应用的菜单树）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_menu_module")
public class SysMenuModuleEntity extends BaseEntity {

    private String moduleCode;
    private String moduleName;
    private Integer sortNo;
    private Boolean disabled;
    private String remark;
}
