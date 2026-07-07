package com.slimadmin.framework.datascope;

import java.lang.annotation.*;

/**
 * 行级数据权限注解（配合 MyBatis-Plus DataPermissionInterceptor 自动拼接 SQL 过滤条件）
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface DataScope {

    /** 仅对指定表名生效（为空时对当前查询主表生效） */
    String table() default "";

    /** 机构 ID 列名（如 org_id 或 id） */
    String orgColumn() default "org_id";

    /** 创建人/用户 ID 列名（用于仅本人数据范围过滤，如 create_by 或 id） */
    String userColumn() default "create_by";
}
