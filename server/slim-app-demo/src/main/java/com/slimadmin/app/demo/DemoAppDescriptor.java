package com.slimadmin.app.demo;

import com.slimadmin.framework.app.SlimAppDescriptor;
import org.springframework.stereotype.Component;

/**
 * 示例业务应用模块描述符：启动后自动被主系统发现，对外挂载在 /app/demo 前缀下。
 */
@Component
public class DemoAppDescriptor implements SlimAppDescriptor {

    public static final String APP_CODE = "demo";

    @Override
    public String appCode() {
        return APP_CODE;
    }

    @Override
    public String appName() {
        return "协同办公示例应用";
    }

    @Override
    public String apiPrefix() {
        return "/app/" + APP_CODE;
    }

    @Override
    public String schemaName() {
        return "app_demo";
    }

    @Override
    public String version() {
        return "1.0.0";
    }

    @Override
    public String description() {
        return "模式 A（单端口多模块）标准示范业务应用，新增业务应用可直接参考本模块复制扩展";
    }
}
