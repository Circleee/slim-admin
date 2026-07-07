package com.slimadmin.framework.datascope;

import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * 数据权限切面：在标注 @DataScope 的方法执行前解析策略（此时不激活拦截器以避免递归查询），
 * 随后写入 ThreadLocal 并在方法结束后清理。
 */
@Slf4j
@Aspect
@Component
public class DataScopeAspect {

    private final ObjectProvider<DataScopeResolver> resolverProvider;

    public DataScopeAspect(ObjectProvider<DataScopeResolver> resolverProvider) {
        this.resolverProvider = resolverProvider;
    }

    @Around("@annotation(dataScope)")
    public Object around(ProceedingJoinPoint pjp, DataScope dataScope) throws Throwable {
        DataScopeResolver resolver = resolverProvider.getIfAvailable();
        if (resolver == null) {
            return pjp.proceed();
        }
        DataScopeContext.ActiveScope previous = DataScopeContext.get();
        // 先清空上下文再查询角色/机构元数据，防止元数据查询自身触发数据权限过滤
        DataScopeContext.clear();
        DataScopePolicy policy = resolver.resolveCurrentUserPolicy();
        try {
            DataScopeContext.set(dataScope, policy);
            return pjp.proceed();
        } finally {
            if (previous != null) {
                DataScopeContext.set(previous.annotation(), previous.policy());
            } else {
                DataScopeContext.clear();
            }
        }
    }
}
