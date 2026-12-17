package com.slimadmin.framework.config;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.DataPermissionInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.slimadmin.framework.datascope.SlimDataPermissionHandler;
import org.apache.ibatis.reflection.MetaObject;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.LocalDateTime;
import java.util.Date;

/**
 * MyBatis-Plus 配置（数据权限拦截器 + PostgreSQL 分页 + 审计时间与操作人自动填充）
 */
@Configuration
@MapperScan("com.slimadmin.**.mapper")
public class MybatisPlusConfig implements MetaObjectHandler {

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor() {
        MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
        interceptor.addInnerInterceptor(new DataPermissionInterceptor(new SlimDataPermissionHandler()));
        PaginationInnerInterceptor pagination = new PaginationInnerInterceptor(DbType.POSTGRE_SQL);
        pagination.setMaxLimit(500L);
        interceptor.addInnerInterceptor(pagination);
        return interceptor;
    }

    @Override
    public void insertFill(MetaObject metaObject) {
        LocalDateTime now = LocalDateTime.now();
        String operator = currentOperator();
        this.strictInsertFill(metaObject, "createTime", LocalDateTime.class, now);
        this.strictInsertFill(metaObject, "updateTime", LocalDateTime.class, now);
        if (operator != null) {
            this.strictInsertFill(metaObject, "createBy", String.class, operator);
            this.strictInsertFill(metaObject, "updateBy", String.class, operator);
        }
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        // strictUpdateFill 在字段已有非空值时会跳过，先查询再 updateById 的实体需强制覆盖更新人与更新时间；
        // 同时按目标字段 Setter 类型匹配填充，避免 Warm-Flow 等使用 java.util.Date 的实体发生 ClassCastException
        fillUpdateTime(metaObject);
        String operator = currentOperator();
        if (operator != null) {
            setFieldValIfTypeMatches(metaObject, "updateBy", String.class, operator);
        }
    }

    private void fillUpdateTime(MetaObject metaObject) {
        if (!metaObject.hasSetter("updateTime")) {
            return;
        }
        Class<?> setterType = metaObject.getSetterType("updateTime");
        if (LocalDateTime.class.equals(setterType)) {
            metaObject.setValue("updateTime", LocalDateTime.now());
        } else if (Date.class.equals(setterType)) {
            metaObject.setValue("updateTime", new Date());
        }
    }

    private <T> void setFieldValIfTypeMatches(MetaObject metaObject, String fieldName, Class<T> expectedType, T value) {
        if (value == null || !metaObject.hasSetter(fieldName)) {
            return;
        }
        Class<?> setterType = metaObject.getSetterType(fieldName);
        if (expectedType.equals(setterType)) {
            metaObject.setValue(fieldName, value);
        }
    }

    private String currentOperator() {
        try {
            if (StpUtil.isLogin()) {
                return StpUtil.getLoginIdAsString();
            }
        } catch (Exception ignored) {
            // 非 Web 请求上下文（如定时任务/单测）忽略
        }
        return null;
    }
}
