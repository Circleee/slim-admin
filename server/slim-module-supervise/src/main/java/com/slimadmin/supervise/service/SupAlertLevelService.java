package com.slimadmin.supervise.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.supervise.domain.SupAlertEntity;
import com.slimadmin.supervise.domain.SupAlertLevelEntity;
import com.slimadmin.supervise.domain.SupRuleEntity;
import com.slimadmin.supervise.mapper.SupAlertLevelMapper;
import com.slimadmin.supervise.mapper.SupAlertMapper;
import com.slimadmin.supervise.mapper.SupRuleMapper;
import com.slimadmin.system.domain.SysUserRoleEntity;
import com.slimadmin.system.mapper.SysRoleMapper;
import com.slimadmin.system.mapper.SysUserRoleMapper;
import com.slimadmin.system.security.StpInterfaceImpl;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Pattern;

/**
 * 数据监督报警等级配置、分级通知策略与责任人/角色绑定服务
 */
@Service
@RequiredArgsConstructor
public class SupAlertLevelService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z][A-Z0-9_]{1,24}$");
    private static final Pattern COLOR_PATTERN = Pattern.compile("^#[0-9a-fA-F]{6}$");
    private static final Set<String> VALID_TAG_TYPES = Set.of("danger", "warning", "primary", "info", "success");

    private final SupAlertLevelMapper levelMapper;
    private final SupAlertMapper alertMapper;
    private final SupRuleMapper ruleMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final ObjectMapper objectMapper;

    public record NamedItem(String id, String name) {}

    public record AlertLevelRecord(
            String id,
            String levelCode,
            String levelName,
            String colorHex,
            String tagType,
            int sortNo,
            int defaultSilenceMinutes,
            int slaMinutes,
            boolean notifyInApp,
            String notifyWebhookUrl,
            List<String> handlerRoleIds,
            List<String> handlerUserIds,
            List<NamedItem> handlerRoles,
            List<NamedItem> handlerUsers,
            String routePath,
            String description,
            boolean builtin,
            boolean enabled,
            long openAlertCount,
            long overdueAlertCount,
            long ruleCount,
            boolean canHandle,
            String updateTime
    ) {}

    public record AlertLevelSaveRequest(
            String id,
            @NotBlank(message = "等级编码不能为空") String levelCode,
            @NotBlank(message = "等级名称不能为空") String levelName,
            String colorHex,
            String tagType,
            Integer sortNo,
            Integer defaultSilenceMinutes,
            Integer slaMinutes,
            Boolean notifyInApp,
            String notifyWebhookUrl,
            List<String> handlerRoleIds,
            List<String> handlerUserIds,
            String description,
            Boolean enabled
    ) {}

    /**
     * 兼容历史三级编码（CRITICAL/WARN/INFO）到四色体系（RED/ORANGE/YELLOW/BLUE）的平滑映射
     */
    public String normalizeLevelCode(String raw) {
        if (raw == null || raw.isBlank()) {
            return "ORANGE";
        }
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        return switch (upper) {
            case "CRITICAL" -> "RED";
            case "WARN", "WARNING" -> "ORANGE";
            case "INFO" -> "BLUE";
            default -> upper;
        };
    }

    public List<AlertLevelRecord> listLevels(boolean onlyEnabled) {
        LambdaQueryWrapper<SupAlertLevelEntity> qw = new LambdaQueryWrapper<SupAlertLevelEntity>()
                .eq(onlyEnabled, SupAlertLevelEntity::getEnabled, true)
                .orderByAsc(SupAlertLevelEntity::getSortNo)
                .orderByAsc(SupAlertLevelEntity::getCreateTime);
        List<SupAlertLevelEntity> entities = levelMapper.selectList(qw);
        if (entities.isEmpty()) {
            return List.of();
        }

        // 批量聚合角色名、用户名、待处置预警数、超时预警数、关联规则数
        Map<String, String> roleNameMap = new HashMap<>();
        roleMapper.selectList(null).forEach(r -> roleNameMap.put(r.getId(), r.getRoleName()));

        Map<String, String> userNameMap = new HashMap<>();
        userMapper.selectList(null).forEach(u -> userNameMap.put(
                u.getId(),
                u.getRealName() != null && !u.getRealName().isBlank() ? u.getRealName() : u.getUsername()
        ));

        Map<String, SupAlertLevelEntity> levelByCode = new HashMap<>();
        entities.forEach(e -> levelByCode.put(e.getLevelCode(), e));

        Map<String, Long> openCountMap = new HashMap<>();
        Map<String, Long> overdueCountMap = new HashMap<>();
        LocalDateTime now = LocalDateTime.now();
        List<SupAlertEntity> openAlerts = alertMapper.selectList(
                new LambdaQueryWrapper<SupAlertEntity>()
                        .in(SupAlertEntity::getStatus, List.of("OPEN", "PROCESSING"))
        );
        for (SupAlertEntity a : openAlerts) {
            String code = normalizeLevelCode(a.getSeverity());
            openCountMap.merge(code, 1L, Long::sum);
            SupAlertLevelEntity lv = levelByCode.get(code);
            if (isOverdue(a, lv, now)) {
                overdueCountMap.merge(code, 1L, Long::sum);
            }
        }

        Map<String, Long> ruleCountMap = new HashMap<>();
        ruleMapper.selectList(null).forEach(r -> {
            String code = normalizeLevelCode(r.getSeverity());
            ruleCountMap.merge(code, 1L, Long::sum);
        });

        String currentUserId = safeCurrentUserId();
        boolean isSuperAdmin = isCurrentSuperAdmin();
        Set<String> currentRoleIds = isSuperAdmin ? Set.of() : getUserRoleIds(currentUserId);

        return entities.stream().map(e -> {
            List<String> rIds = parseStringList(e.getHandlerRoleIds());
            List<String> uIds = parseStringList(e.getHandlerUserIds());
            List<NamedItem> roles = rIds.stream()
                    .filter(roleNameMap::containsKey)
                    .map(id -> new NamedItem(id, roleNameMap.get(id)))
                    .toList();
            List<NamedItem> users = uIds.stream()
                    .filter(userNameMap::containsKey)
                    .map(id -> new NamedItem(id, userNameMap.get(id)))
                    .toList();
            boolean canHandle = checkHandlerPermission(isSuperAdmin, currentUserId, currentRoleIds, rIds, uIds);
            return new AlertLevelRecord(
                    e.getId(),
                    e.getLevelCode(),
                    e.getLevelName(),
                    e.getColorHex() == null ? "#2563eb" : e.getColorHex(),
                    e.getTagType() == null ? "primary" : e.getTagType(),
                    e.getSortNo() == null ? 99 : e.getSortNo(),
                    e.getDefaultSilenceMinutes() == null ? 5 : e.getDefaultSilenceMinutes(),
                    e.getSlaMinutes() == null ? 0 : e.getSlaMinutes(),
                    Boolean.TRUE.equals(e.getNotifyInApp()),
                    e.getNotifyWebhookUrl() == null ? "" : e.getNotifyWebhookUrl(),
                    rIds,
                    uIds,
                    roles,
                    users,
                    resolveRoutePath(e),
                    e.getDescription() == null ? "" : e.getDescription(),
                    Boolean.TRUE.equals(e.getBuiltin()),
                    !Boolean.FALSE.equals(e.getEnabled()),
                    openCountMap.getOrDefault(e.getLevelCode(), 0L),
                    overdueCountMap.getOrDefault(e.getLevelCode(), 0L),
                    ruleCountMap.getOrDefault(e.getLevelCode(), 0L),
                    canHandle,
                    e.getUpdateTime() == null ? "" : e.getUpdateTime().format(DT_FMT)
            );
        }).toList();
    }

    public Map<String, SupAlertLevelEntity> loadLevelEntityMap() {
        Map<String, SupAlertLevelEntity> map = new LinkedHashMap<>();
        List<SupAlertLevelEntity> list = levelMapper.selectList(
                new LambdaQueryWrapper<SupAlertLevelEntity>()
                        .orderByAsc(SupAlertLevelEntity::getSortNo)
                        .orderByAsc(SupAlertLevelEntity::getCreateTime)
        );
        for (SupAlertLevelEntity e : list) {
            map.put(e.getLevelCode(), e);
        }
        return map;
    }

    public SupAlertLevelEntity findByCode(String rawCode) {
        String code = normalizeLevelCode(rawCode);
        return levelMapper.selectOne(
                new LambdaQueryWrapper<SupAlertLevelEntity>()
                        .eq(SupAlertLevelEntity::getLevelCode, code)
                        .last("LIMIT 1")
        );
    }

    public String getDisplayName(String rawCode, Map<String, SupAlertLevelEntity> cache) {
        String code = normalizeLevelCode(rawCode);
        SupAlertLevelEntity lv = cache != null ? cache.get(code) : findByCode(code);
        if (lv != null && lv.getLevelName() != null && !lv.getLevelName().isBlank()) {
            return lv.getLevelName();
        }
        return switch (code) {
            case "RED" -> "红色预警";
            case "ORANGE" -> "橙色预警";
            case "YELLOW" -> "黄色预警";
            case "BLUE" -> "蓝色预警";
            default -> code;
        };
    }

    public String getColorHex(String rawCode, Map<String, SupAlertLevelEntity> cache) {
        String code = normalizeLevelCode(rawCode);
        SupAlertLevelEntity lv = cache != null ? cache.get(code) : findByCode(code);
        if (lv != null && lv.getColorHex() != null && !lv.getColorHex().isBlank()) {
            return lv.getColorHex();
        }
        return switch (code) {
            case "RED" -> "#dc2626";
            case "ORANGE" -> "#ea580c";
            case "YELLOW" -> "#ca8a04";
            default -> "#2563eb";
        };
    }

    public String getTagType(String rawCode, Map<String, SupAlertLevelEntity> cache) {
        String code = normalizeLevelCode(rawCode);
        SupAlertLevelEntity lv = cache != null ? cache.get(code) : findByCode(code);
        if (lv != null && lv.getTagType() != null && !lv.getTagType().isBlank()) {
            return lv.getTagType();
        }
        return switch (code) {
            case "RED" -> "danger";
            case "ORANGE", "YELLOW" -> "warning";
            default -> "primary";
        };
    }

    @Transactional(rollbackFor = Exception.class)
    public AlertLevelRecord saveLevel(AlertLevelSaveRequest req) {
        String code = req.levelCode().trim().toUpperCase(Locale.ROOT);
        validateCodeAndStyle(code, req.colorHex(), req.tagType());
        checkCodeUnique(code, null);

        SupAlertLevelEntity entity = new SupAlertLevelEntity();
        applyFields(entity, code, req, false);
        entity.setBuiltin(false);
        levelMapper.insert(entity);
        return listLevels(false).stream()
                .filter(item -> item.id().equals(entity.getId()))
                .findFirst()
                .orElseThrow();
    }

    @Transactional(rollbackFor = Exception.class)
    public AlertLevelRecord updateLevel(AlertLevelSaveRequest req) {
        if (req.id() == null || req.id().isBlank()) {
            throw new BusinessException(400, "等级 ID 不能为空");
        }
        SupAlertLevelEntity existing = levelMapper.selectById(req.id());
        if (existing == null) {
            throw new BusinessException(404, "报警等级不存在");
        }
        boolean builtin = Boolean.TRUE.equals(existing.getBuiltin());
        String code = builtin ? existing.getLevelCode() : req.levelCode().trim().toUpperCase(Locale.ROOT);
        validateCodeAndStyle(code, req.colorHex(), req.tagType());
        checkCodeUnique(code, existing.getId());

        applyFields(existing, code, req, builtin);
        levelMapper.updateById(existing);
        return listLevels(false).stream()
                .filter(item -> item.id().equals(existing.getId()))
                .findFirst()
                .orElseThrow();
    }

    @Transactional(rollbackFor = Exception.class)
    public void toggleStatus(String id, boolean enabled) {
        SupAlertLevelEntity existing = levelMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "报警等级不存在");
        }
        existing.setEnabled(enabled);
        levelMapper.updateById(existing);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteLevel(String id) {
        SupAlertLevelEntity existing = levelMapper.selectById(id);
        if (existing == null) {
            return;
        }
        if (Boolean.TRUE.equals(existing.getBuiltin())) {
            throw new BusinessException(400, "内置四色核心预警等级不可删除，可按需修改策略或停用");
        }
        Long refRules = ruleMapper.selectCount(
                new LambdaQueryWrapper<SupRuleEntity>().eq(SupRuleEntity::getSeverity, existing.getLevelCode())
        );
        if (refRules != null && refRules > 0) {
            throw new BusinessException(400, "仍有 " + refRules + " 条监督规则绑定了该等级，请先调整规则等级后再删除");
        }
        levelMapper.deleteById(id);
    }

    /**
     * 解析某报警等级的全部责任人用户 ID（分管指定人员 ∪ 分管角色下所有启用用户）
     * 返回空集合表示该等级未限定分管人（面向全部有权用户开放）
     */
    public Set<String> resolveResponsibleUserIds(SupAlertLevelEntity level) {
        if (level == null) {
            return Set.of();
        }
        List<String> roleIds = parseStringList(level.getHandlerRoleIds());
        List<String> userIds = parseStringList(level.getHandlerUserIds());
        if (roleIds.isEmpty() && userIds.isEmpty()) {
            return Set.of();
        }
        Set<String> result = new LinkedHashSet<>(userIds);
        if (!roleIds.isEmpty()) {
            List<SysUserRoleEntity> links = userRoleMapper.selectList(
                    new LambdaQueryWrapper<SysUserRoleEntity>().in(SysUserRoleEntity::getRoleId, roleIds)
            );
            for (SysUserRoleEntity link : links) {
                if (link.getUserId() != null && !link.getUserId().isBlank()) {
                    result.add(link.getUserId());
                }
            }
        }
        return result;
    }

    /**
     * 判断当前登录用户是否有权处置指定等级的预警
     */
    public boolean canCurrentUserHandle(String rawLevelCode, Map<String, SupAlertLevelEntity> cache) {
        if (isCurrentSuperAdmin()) {
            return true;
        }
        String code = normalizeLevelCode(rawLevelCode);
        SupAlertLevelEntity level = cache != null ? cache.get(code) : findByCode(code);
        if (level == null) {
            return true;
        }
        List<String> roleIds = parseStringList(level.getHandlerRoleIds());
        List<String> userIds = parseStringList(level.getHandlerUserIds());
        String uid = safeCurrentUserId();
        return checkHandlerPermission(false, uid, getUserRoleIds(uid), roleIds, userIds);
    }

    /**
     * 返回当前登录用户分管的全部报警等级编码集合（超级管理员返回 null 表示不限）
     */
    public Set<String> getManagedLevelCodesForCurrentUser(Map<String, SupAlertLevelEntity> levelMap) {
        if (isCurrentSuperAdmin()) {
            return null;
        }
        String uid = safeCurrentUserId();
        Set<String> myRoleIds = getUserRoleIds(uid);
        Set<String> managed = new LinkedHashSet<>();
        for (SupAlertLevelEntity lv : levelMap.values()) {
            List<String> rIds = parseStringList(lv.getHandlerRoleIds());
            List<String> uIds = parseStringList(lv.getHandlerUserIds());
            if (checkHandlerPermission(false, uid, myRoleIds, rIds, uIds)) {
                managed.add(lv.getLevelCode());
            }
        }
        return managed;
    }

    public boolean isOverdue(SupAlertEntity alert, SupAlertLevelEntity level, LocalDateTime now) {
        if (alert == null || level == null || alert.getCreateTime() == null) {
            return false;
        }
        if ("RESOLVED".equalsIgnoreCase(alert.getStatus()) || "IGNORED".equalsIgnoreCase(alert.getStatus())) {
            return false;
        }
        int sla = level.getSlaMinutes() == null ? 0 : level.getSlaMinutes();
        if (sla <= 0) {
            return false;
        }
        return alert.getCreateTime().plusMinutes(sla).isBefore(now);
    }

    public String computeDeadlineTime(SupAlertEntity alert, SupAlertLevelEntity level) {
        if (alert == null || level == null || alert.getCreateTime() == null) {
            return "";
        }
        int sla = level.getSlaMinutes() == null ? 0 : level.getSlaMinutes();
        if (sla <= 0) {
            return "";
        }
        return alert.getCreateTime().plusMinutes(sla).format(DT_FMT);
    }

    public String buildHandlerScopeSummary(
            SupAlertLevelEntity level,
            Map<String, String> roleNameMap,
            Map<String, String> userNameMap
    ) {
        if (level == null) {
            return "全部有权人员";
        }
        List<String> parts = new ArrayList<>();
        List<String> roleNames = parseStringList(level.getHandlerRoleIds()).stream()
                .map(roleNameMap::get)
                .filter(Objects::nonNull)
                .toList();
        List<String> userNames = parseStringList(level.getHandlerUserIds()).stream()
                .map(userNameMap::get)
                .filter(Objects::nonNull)
                .toList();
        if (!roleNames.isEmpty()) {
            parts.add("角色：" + String.join("、", roleNames));
        }
        if (!userNames.isEmpty()) {
            parts.add("人员：" + String.join("、", userNames));
        }
        return parts.isEmpty() ? "全部有权人员" : String.join("；", parts);
    }

    public List<String> parseStringList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<String> list = objectMapper.readValue(json, new TypeReference<List<String>>() {});
            if (list == null) return List.of();
            return list.stream().filter(s -> s != null && !s.isBlank()).map(String::trim).distinct().toList();
        } catch (Exception e) {
            return List.of();
        }
    }

    private void applyFields(SupAlertLevelEntity e, String code, AlertLevelSaveRequest req, boolean builtin) {
        e.setLevelCode(code);
        e.setLevelName(req.levelName().trim());
        e.setColorHex(req.colorHex() == null || req.colorHex().isBlank() ? "#2563eb" : req.colorHex().trim().toLowerCase(Locale.ROOT));
        String tag = req.tagType() == null || req.tagType().isBlank() ? inferTagType(e.getColorHex()) : req.tagType().trim().toLowerCase(Locale.ROOT);
        e.setTagType(VALID_TAG_TYPES.contains(tag) ? tag : "primary");
        e.setSortNo(req.sortNo() == null ? 10 : Math.max(1, req.sortNo()));
        e.setDefaultSilenceMinutes(req.defaultSilenceMinutes() == null ? 5 : Math.max(0, req.defaultSilenceMinutes()));
        e.setSlaMinutes(req.slaMinutes() == null ? 240 : Math.max(0, req.slaMinutes()));
        e.setNotifyInApp(req.notifyInApp() == null || req.notifyInApp());
        e.setNotifyWebhookUrl(req.notifyWebhookUrl() == null ? "" : req.notifyWebhookUrl().trim());
        e.setHandlerRoleIds(toJsonList(req.handlerRoleIds()));
        e.setHandlerUserIds(toJsonList(req.handlerUserIds()));
        e.setRoutePath("/sup/alerts/" + code);
        e.setDescription(req.description() == null ? "" : req.description().trim());
        if (req.enabled() != null) {
            e.setEnabled(req.enabled());
        } else if (e.getEnabled() == null) {
            e.setEnabled(true);
        }
        if (builtin) {
            e.setBuiltin(true);
        }
    }

    private void validateCodeAndStyle(String code, String colorHex, String tagType) {
        if (!CODE_PATTERN.matcher(code).matches()) {
            throw new BusinessException(400, "等级编码需为大写字母开头的字母/数字/下划线组合（2~25位）");
        }
        if (colorHex != null && !colorHex.isBlank() && !COLOR_PATTERN.matcher(colorHex.trim()).matches()) {
            throw new BusinessException(400, "颜色值格式不正确，请使用 6 位十六进制色值（如 #dc2626）");
        }
        if (tagType != null && !tagType.isBlank() && !VALID_TAG_TYPES.contains(tagType.trim().toLowerCase(Locale.ROOT))) {
            throw new BusinessException(400, "不支持的标签样式：" + tagType);
        }
    }

    private void checkCodeUnique(String code, String excludeId) {
        LambdaQueryWrapper<SupAlertLevelEntity> qw = new LambdaQueryWrapper<SupAlertLevelEntity>()
                .eq(SupAlertLevelEntity::getLevelCode, code);
        if (excludeId != null) {
            qw.ne(SupAlertLevelEntity::getId, excludeId);
        }
        Long cnt = levelMapper.selectCount(qw);
        if (cnt != null && cnt > 0) {
            throw new BusinessException(400, "报警等级编码已存在：" + code);
        }
    }

    private String resolveRoutePath(SupAlertLevelEntity e) {
        if (e.getRoutePath() != null && !e.getRoutePath().isBlank()) {
            return e.getRoutePath();
        }
        return "/sup/alerts/" + e.getLevelCode();
    }

    private String inferTagType(String hex) {
        if (hex == null) return "primary";
        String lower = hex.toLowerCase(Locale.ROOT);
        if (lower.startsWith("#d") || lower.startsWith("#e1") || lower.startsWith("#ef") || lower.startsWith("#f4")) {
            return "danger";
        }
        if (lower.startsWith("#e") || lower.startsWith("#f") || lower.startsWith("#c") || lower.startsWith("#d9")) {
            return "warning";
        }
        return "primary";
    }

    private String toJsonList(List<String> items) {
        if (items == null || items.isEmpty()) {
            return "[]";
        }
        List<String> cleaned = items.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
        try {
            return objectMapper.writeValueAsString(cleaned);
        } catch (Exception e) {
            return "[]";
        }
    }

    private boolean checkHandlerPermission(
            boolean isSuperAdmin,
            String userId,
            Set<String> userRoleIds,
            List<String> handlerRoleIds,
            List<String> handlerUserIds
    ) {
        if (isSuperAdmin) {
            return true;
        }
        if (handlerRoleIds.isEmpty() && handlerUserIds.isEmpty()) {
            return true;
        }
        if (userId != null && !userId.isBlank() && handlerUserIds.contains(userId)) {
            return true;
        }
        for (String rId : handlerRoleIds) {
            if (userRoleIds.contains(rId)) {
                return true;
            }
        }
        return false;
    }

    private Set<String> getUserRoleIds(String userId) {
        if (userId == null || userId.isBlank()) {
            return Set.of();
        }
        Set<String> ids = new HashSet<>();
        userRoleMapper.selectList(
                new LambdaQueryWrapper<SysUserRoleEntity>().eq(SysUserRoleEntity::getUserId, userId)
        ).forEach(ur -> ids.add(ur.getRoleId()));
        return ids;
    }

    private String safeCurrentUserId() {
        try {
            return StpUtil.isLogin() ? StpUtil.getLoginIdAsString() : "";
        } catch (Exception e) {
            return "";
        }
    }

    private boolean isCurrentSuperAdmin() {
        try {
            return StpUtil.isLogin() && StpUtil.hasRole(StpInterfaceImpl.SUPER_ADMIN_ROLE);
        } catch (Exception e) {
            return false;
        }
    }
}
