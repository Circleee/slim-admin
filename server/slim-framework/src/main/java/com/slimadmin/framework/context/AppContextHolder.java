package com.slimadmin.framework.context;

/**
 * 当前请求的应用上下文持有器（基于 ThreadLocal）。
 * 默认值为 main（主系统底座），访问 /app/{appCode}/** 或携带 X-App-Code 请求头时自动切换。
 */
public final class AppContextHolder {

    public static final String DEFAULT_APP_CODE = "main";

    private static final ThreadLocal<String> APP_CODE_HOLDER = new ThreadLocal<>();

    private AppContextHolder() {
    }

    public static void setAppCode(String appCode) {
        if (appCode == null || appCode.isBlank()) {
            APP_CODE_HOLDER.set(DEFAULT_APP_CODE);
        } else {
            APP_CODE_HOLDER.set(appCode.trim());
        }
    }

    public static String getAppCode() {
        String code = APP_CODE_HOLDER.get();
        return (code == null || code.isBlank()) ? DEFAULT_APP_CODE : code;
    }

    public static void clear() {
        APP_CODE_HOLDER.remove();
    }
}
