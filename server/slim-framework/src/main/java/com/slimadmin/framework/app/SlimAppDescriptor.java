package com.slimadmin.framework.app;

/**
 * 业务应用模块描述符（模块化单体 SPI）。
 * 每个 slim-app-xxx 子模块注册一个实现该接口的 Spring Bean，即可被主系统自动发现并展示。
 */
public interface SlimAppDescriptor {

    /** 业务模块唯一编码（小写字母/数字/短横线） */
    String appCode();

    /** 应用展示名称 */
    String appName();

    /** 接口统一路由前缀（约定为 /app/{appCode}） */
    default String apiPrefix() {
        return "/app/" + appCode();
    }

    /** 独立 PostgreSQL Schema 名称（约定为 app_{appCode}） */
    default String schemaName() {
        return "app_" + appCode().replace('-', '_');
    }

    /** 模块版本号 */
    default String version() {
        return "1.0.0";
    }

    /** 模块简要说明 */
    default String description() {
        return "";
    }
}
