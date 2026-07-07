package com.slimadmin.framework.log;

import java.lang.annotation.*;

/**
 * 操作日志注解（由 OperLogAspect 拦截并异步落库）
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface OperLog {

    /** 所属业务模块 */
    String module();

    /** 具体操作动作（如 新增、修改、删除、授权） */
    String action();
}
