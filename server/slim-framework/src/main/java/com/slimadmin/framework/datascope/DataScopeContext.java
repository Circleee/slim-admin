package com.slimadmin.framework.datascope;

/**
 * 当前线程激活的数据权限上下文
 */
public final class DataScopeContext {

    public record ActiveScope(DataScope annotation, DataScopePolicy policy) {}

    private static final ThreadLocal<ActiveScope> HOLDER = new ThreadLocal<>();

    private DataScopeContext() {}

    public static void set(DataScope annotation, DataScopePolicy policy) {
        HOLDER.set(new ActiveScope(annotation, policy));
    }

    public static ActiveScope get() {
        return HOLDER.get();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
