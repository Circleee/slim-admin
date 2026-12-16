package com.slimadmin.system.event;

/**
 * 角色删除领域事件（供低代码列表权限等上层模块在同一事务内联动清理关联数据，避免 system 反向依赖上层模块）
 */
public record RoleDeletedEvent(String roleId) {
}
