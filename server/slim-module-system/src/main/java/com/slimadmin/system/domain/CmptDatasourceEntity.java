package com.slimadmin.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 动态数据源配置（支持内置主库与外部 PostgreSQL / MySQL 连接）
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("cmpt_datasource")
public class CmptDatasourceEntity extends BaseEntity {
    private String dsCode;
    private String dsName;
    private String dbType;
    private String jdbcUrl;
    private String schemaName;
    private String username;
    private String password;
    private Boolean isDefault;
    private Boolean disabled;
    private String remark;
}
