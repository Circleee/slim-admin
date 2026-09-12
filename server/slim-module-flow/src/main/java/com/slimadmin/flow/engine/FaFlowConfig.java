package com.slimadmin.flow.engine;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.dromara.warm.flow.core.utils.ExpressionUtil;
import org.springframework.context.annotation.Configuration;

/**
 * 注册 Warm-Flow 自定义安全条件策略与动态审批人解析策略
 */
@ConditionalOnProperty(prefix = "warm-flow", name = "enabled", havingValue = "true")
@Configuration
@RequiredArgsConstructor
public class FaFlowConfig {

    private final FaConditionStrategy conditionStrategy;
    private final FaHandlerStrategy handlerStrategy;

    @PostConstruct
    public void registerWarmFlowStrategies() {
        ExpressionUtil.setExpression(conditionStrategy);
        ExpressionUtil.setExpression(handlerStrategy);
    }
}
