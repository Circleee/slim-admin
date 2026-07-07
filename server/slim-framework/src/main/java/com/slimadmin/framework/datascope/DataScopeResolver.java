package com.slimadmin.framework.datascope;

/**
 * 数据权限解析 SPI（由 slim-module-system 实现，避免循环依赖）
 */
public interface DataScopeResolver {

    DataScopePolicy resolveCurrentUserPolicy();
}
