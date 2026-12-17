package com.slimadmin.flow.engine;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.flow.model.FlowTreeModels.ApproverRuleItem;
import com.slimadmin.flow.model.FlowTreeModels.NodeExtConfig;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.system.domain.SysOrgEntity;
import com.slimadmin.system.domain.SysUserRoleEntity;
import com.slimadmin.system.mapper.SysOrgMapper;
import com.slimadmin.system.mapper.SysUserRoleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 通用企业审批人/抄送人解析引擎
 * 支持 8 类原子规则 + OR/AND/NOT 集合运算 + sys_org 树形上下级导航 + 空审批人兜底策略
 */
@ConditionalOnProperty(prefix = "warm-flow", name = "enabled", havingValue = "true")
@Component
@RequiredArgsConstructor
public class SlimApproverResolver {

    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysOrgMapper orgMapper;

    public record ResolveContext(
            String starterId,
            String starterOrgId,
            String prevOperatorOrgId,
            Map<String, Object> variables,
            List<String> selectedUserIds
    ) {}

    public List<String> resolveForApproveNode(NodeExtConfig nodeExt, ResolveContext ctx) {
        if (nodeExt == null) return List.of();

        // 若前端明确传入预选/自选处理人，优先使用（仅保留有效启用用户）
        if (ctx.selectedUserIds() != null && !ctx.selectedUserIds().isEmpty()) {
            List<String> valid = filterActiveUserIds(ctx.selectedUserIds());
            if (!valid.isEmpty()) {
                return valid;
            }
        }

        List<String> resolved = resolveRules(nodeExt.getApproverRules(), ctx);
        if (!resolved.isEmpty()) {
            return resolved;
        }

        // 空审批人兜底策略
        String emptyStrategy = nodeExt.getEmptyStrategy() == null ? "ADMIN_FALLBACK" : nodeExt.getEmptyStrategy();
        return switch (emptyStrategy) {
            case "AUTO_PASS" -> List.of("SYSTEM_AUTO_PASS");
            case "BLOCK_ERROR" -> throw new BusinessException(400,
                    "审批节点「" + nodeExt.getNodeName() + "」未匹配到任何有效审批人，请检查流程配置");
            default -> {
                List<String> fallback = filterActiveUserIds(nodeExt.getFallbackUserIds());
                if (!fallback.isEmpty()) {
                    yield fallback;
                }
                // 默认兜底到系统超级管理员（id = 10001 或首个启用管理员）
                SysUserEntity admin = userMapper.selectById("10001");
                if (admin != null && !Boolean.TRUE.equals(admin.getDisabled())) {
                    yield List.of(admin.getId());
                }
                List<SysUserEntity> any = userMapper.selectList(new LambdaQueryWrapper<SysUserEntity>()
                        .eq(SysUserEntity::getDisabled, false).last("LIMIT 1"));
                yield any.isEmpty() ? List.of() : List.of(any.get(0).getId());
            }
        };
    }

    public List<String> resolveRules(List<ApproverRuleItem> rules, ResolveContext ctx) {
        if (rules == null || rules.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<String> result = null;
        for (ApproverRuleItem rule : rules) {
            if (rule == null || rule.getType() == null) continue;
            Set<String> candidates = resolveSingleRule(rule, ctx);
            String op = rule.getOp() == null ? "OR" : rule.getOp().toUpperCase(Locale.ROOT);
            if (result == null) {
                result = new LinkedHashSet<>();
                if (!"NOT".equals(op)) {
                    result.addAll(candidates);
                }
            } else {
                switch (op) {
                    case "AND" -> result.retainAll(candidates);
                    case "NOT" -> result.removeAll(candidates);
                    default -> result.addAll(candidates);
                }
            }
        }
        if (result == null || result.isEmpty()) {
            return List.of();
        }
        return filterActiveUserIds(new ArrayList<>(result));
    }

    private Set<String> resolveSingleRule(ApproverRuleItem rule, ResolveContext ctx) {
        return switch (rule.getType()) {
            case "USER" -> rule.getUserIds() == null ? Set.of() : new LinkedHashSet<>(rule.getUserIds());
            case "ROLE" -> findUsersByRoles(rule.getRoleIds());
            case "ORG" -> findUsersByOrgsAndOptionalRoles(rule.getOrgIds(), rule.getRoleIds());
            case "STARTER" -> (ctx.starterId() == null || ctx.starterId().isBlank())
                    ? Set.of() : Set.of(ctx.starterId());
            case "STARTER_ORG" -> {
                Set<String> targetOrgs = resolveRelativeOrgs(ctx.starterOrgId(), rule.getRelation(), rule.getLevel());
                yield findUsersByOrgsAndOptionalRoles(targetOrgs, rule.getRoleIds());
            }
            case "PREV_ORG" -> {
                String baseOrg = (ctx.prevOperatorOrgId() != null && !ctx.prevOperatorOrgId().isBlank())
                        ? ctx.prevOperatorOrgId() : ctx.starterOrgId();
                Set<String> targetOrgs = resolveRelativeOrgs(baseOrg, rule.getRelation(), rule.getLevel());
                yield findUsersByOrgsAndOptionalRoles(targetOrgs, rule.getRoleIds());
            }
            case "VAR_USER" -> {
                if (ctx.variables() == null || rule.getVarKey() == null) yield Set.of();
                Object val = ctx.variables().get(rule.getVarKey());
                if (val == null) yield Set.of();
                if (val instanceof Collection<?> col) {
                    yield col.stream().filter(Objects::nonNull).map(String::valueOf)
                            .collect(Collectors.toCollection(LinkedHashSet::new));
                }
                yield Arrays.stream(String.valueOf(val).split(","))
                        .map(String::trim).filter(s -> !s.isEmpty())
                        .collect(Collectors.toCollection(LinkedHashSet::new));
            }
            case "SELF_SELECT" -> {
                if (ctx.selectedUserIds() != null && !ctx.selectedUserIds().isEmpty()) {
                    yield new LinkedHashSet<>(ctx.selectedUserIds());
                }
                // 预演阶段：若限定了角色/机构范围则返回候选池，否则返回空等待手动选人
                if (rule.getRoleIds() != null && !rule.getRoleIds().isEmpty()) {
                    yield findUsersByRoles(rule.getRoleIds());
                }
                if (rule.getOrgIds() != null && !rule.getOrgIds().isEmpty()) {
                    yield findUsersByOrgsAndOptionalRoles(rule.getOrgIds(), null);
                }
                yield Set.of();
            }
            default -> Set.of();
        };
    }

    private Set<String> findUsersByRoles(Collection<String> roleIds) {
        if (roleIds == null || roleIds.isEmpty()) return Set.of();
        List<SysUserRoleEntity> rels = userRoleMapper.selectList(
                new LambdaQueryWrapper<SysUserRoleEntity>().in(SysUserRoleEntity::getRoleId, roleIds));
        return rels.stream().map(SysUserRoleEntity::getUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private Set<String> findUsersByOrgsAndOptionalRoles(Collection<String> orgIds, Collection<String> roleIds) {
        if (orgIds == null || orgIds.isEmpty()) return Set.of();
        List<SysUserEntity> orgUsers = userMapper.selectList(new LambdaQueryWrapper<SysUserEntity>()
                .in(SysUserEntity::getOrgId, orgIds)
                .eq(SysUserEntity::getDisabled, false));
        Set<String> ids = orgUsers.stream().map(SysUserEntity::getId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (roleIds != null && !roleIds.isEmpty()) {
            ids.retainAll(findUsersByRoles(roleIds));
        }
        return ids;
    }

    private Set<String> resolveRelativeOrgs(String baseOrgId, String relation, Integer level) {
        if (baseOrgId == null || baseOrgId.isBlank()) return Set.of();
        String rel = relation == null ? "SAME" : relation.toUpperCase(Locale.ROOT);
        int lv = level == null ? 0 : Math.max(0, level);
        if ("SAME".equals(rel) || lv == 0) {
            return Set.of(baseOrgId);
        }
        List<SysOrgEntity> allOrgs = orgMapper.selectList(new LambdaQueryWrapper<SysOrgEntity>()
                .eq(SysOrgEntity::getDisabled, false));
        Map<String, SysOrgEntity> orgById = allOrgs.stream()
                .collect(Collectors.toMap(SysOrgEntity::getId, o -> o, (a, b) -> a));

        if ("UP".equals(rel)) {
            String cur = baseOrgId;
            for (int i = 0; i < lv; i++) {
                SysOrgEntity entity = orgById.get(cur);
                if (entity == null || entity.getParentId() == null || "0".equals(entity.getParentId())) {
                    break;
                }
                cur = entity.getParentId();
            }
            return Set.of(cur);
        }
        if ("DOWN".equals(rel)) {
            Set<String> frontier = new LinkedHashSet<>(List.of(baseOrgId));
            Set<String> collected = new LinkedHashSet<>();
            for (int i = 0; i < lv; i++) {
                Set<String> next = new LinkedHashSet<>();
                for (SysOrgEntity o : allOrgs) {
                    if (o.getParentId() != null && frontier.contains(o.getParentId())) {
                        next.add(o.getId());
                    }
                }
                if (next.isEmpty()) break;
                collected.addAll(next);
                frontier = next;
            }
            return collected.isEmpty() ? Set.of(baseOrgId) : collected;
        }
        return Set.of(baseOrgId);
    }

    public List<String> filterActiveUserIds(Collection<String> rawIds) {
        if (rawIds == null || rawIds.isEmpty()) return List.of();
        List<SysUserEntity> active = userMapper.selectList(new LambdaQueryWrapper<SysUserEntity>()
                .in(SysUserEntity::getId, rawIds)
                .eq(SysUserEntity::getDisabled, false));
        Set<String> activeSet = active.stream().map(SysUserEntity::getId).collect(Collectors.toSet());
        List<String> ordered = new ArrayList<>();
        for (String id : rawIds) {
            if (id != null && activeSet.contains(id) && !ordered.contains(id)) {
                ordered.add(id);
            }
        }
        return ordered;
    }

    public Map<String, SysUserEntity> loadUsersMap(Collection<String> userIds) {
        if (userIds == null || userIds.isEmpty()) return Collections.emptyMap();
        List<SysUserEntity> users = userMapper.selectList(
                new LambdaQueryWrapper<SysUserEntity>().in(SysUserEntity::getId, userIds));
        return users.stream().collect(Collectors.toMap(SysUserEntity::getId, u -> u, (a, b) -> a));
    }
}
