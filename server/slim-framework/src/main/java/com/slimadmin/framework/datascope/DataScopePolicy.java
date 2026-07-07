package com.slimadmin.framework.datascope;

import java.util.Set;

/**
 * 解析后的当前用户有效数据权限策略（多角色取并集）
 */
public record DataScopePolicy(
        boolean allAccess,
        Set<String> allowedOrgIds,
        boolean selfAllowed,
        String currentUserId,
        String currentUsername
) {
    public DataScopePolicy(boolean allAccess, Set<String> allowedOrgIds, boolean selfAllowed, String currentUserId) {
        this(allAccess, allowedOrgIds, selfAllowed, currentUserId, "");
    }

    public static DataScopePolicy all() {
        return new DataScopePolicy(true, Set.of(), false, "", "");
    }

    public static DataScopePolicy none() {
        return new DataScopePolicy(false, Set.of(), false, "", "");
    }

    public boolean canAccessUser(String targetUserId, String targetOrgId) {
        if (allAccess) return true;
        if (selfAllowed && currentUserId != null && !currentUserId.isBlank() && currentUserId.equals(targetUserId)) {
            return true;
        }
        return allowedOrgIds != null && targetOrgId != null && allowedOrgIds.contains(targetOrgId);
    }
}
