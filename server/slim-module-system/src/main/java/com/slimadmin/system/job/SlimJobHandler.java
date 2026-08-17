package com.slimadmin.system.job;

/**
 * 定时任务白名单处理器契约（杜绝任意反射调用，实现类注册为 Spring Bean 即可被定时任务调度）
 */
public interface SlimJobHandler {

    /** 唯一处理器编码（如 cleanOperLogJob） */
    String code();

    /** 中文展示名称 */
    String name();

    /** 功能与参数说明 */
    String description();

    /** 默认参数模板（JSON 字符串） */
    String defaultParam();

    /** 执行业务逻辑，返回简明执行结果摘要 */
    String execute(String paramJson) throws Exception;
}
