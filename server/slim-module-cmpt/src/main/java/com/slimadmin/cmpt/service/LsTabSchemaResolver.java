package com.slimadmin.cmpt.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.slimadmin.cmpt.domain.*;
import com.slimadmin.cmpt.mapper.*;
import com.slimadmin.cmpt.service.LsTabRuntimeService.*;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.system.domain.*;
import com.slimadmin.system.mapper.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 低代码列表（ls-tab）元数据解析、访问权限校验与配置反序列化组件
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LsTabSchemaResolver {

    private static final Map<String, String> BUILTIN_LIST_PERMS = Map.of(
            "sys:login-log", "sys:loginlog:list",
            "sys:oper-log", "sys:operlog:list",
            "sys:notify-log", "sys:notify:log:list"
    );

    private final CmptLstabMapper lstabMapper;
    private final CmptLstabFieldMapper lstabFieldMapper;
    private final CmptLstabFilterMapper lstabFilterMapper;
    private final CmptLstabActionMapper lstabActionMapper;
    private final CmptLstabRuleMapper lstabRuleMapper;
    private final CmptResourceMapper resourceMapper;
    private final CmptResourceFieldMapper resourceFieldMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMapper roleMapper;
    private final SysRoleMenuMapper roleMenuMapper;
    private final SysMenuMapper menuMapper;
    private final ObjectMapper objectMapper;

    public record QuerySchema(
            CmptLstabEntity tab,
            CmptResourceEntity resource,
            Map<String, CmptResourceFieldEntity> resFieldMap,
            List<CmptLstabFieldEntity> colFields,
            Map<String, CmptLstabFieldEntity> queryFieldMap,
            Set<String> allowedCols
    ) {}

    public RuntimeConfig buildRuntimeConfig(String listCode) {
        CmptLstabEntity tab = loadActiveLstab(listCode);
        assertCanAccessLstab(tab);
        CmptResourceEntity res = loadResource(tab.getResId());

        List<CmptLstabFieldEntity> allFields = lstabFieldMapper.selectList(
                new LambdaQueryWrapper<CmptLstabFieldEntity>()
                        .eq(CmptLstabFieldEntity::getLstabId, tab.getId())
                        .orderByAsc(CmptLstabFieldEntity::getSortNo)
                        .orderByAsc(CmptLstabFieldEntity::getId)
        );
        List<RuntimeColumn> columns = allFields.stream()
                .filter(f -> "COLUMN".equalsIgnoreCase(f.getFieldUsage()))
                .map(f -> new RuntimeColumn(
                        f.getFieldName(),
                        f.getLabel() == null || f.getLabel().isBlank() ? f.getFieldName() : f.getLabel(),
                        !Boolean.FALSE.equals(f.getVisible()),
                        f.getWidth() == null ? "" : f.getWidth(),
                        f.getMinWidth() == null ? "" : f.getMinWidth(),
                        f.getAlign() == null || f.getAlign().isBlank() ? "left" : f.getAlign(),
                        f.getFixed() == null ? "" : f.getFixed(),
                        Boolean.TRUE.equals(f.getSortable()),
                        !Boolean.FALSE.equals(f.getExportable()),
                        f.getRenderType() == null || f.getRenderType().isBlank() ? "TEXT" : f.getRenderType(),
                        f.getDictType() == null ? "" : f.getDictType(),
                        parseStaticOptions(f.getStaticOptions()),
                        f.getFormatExpr() == null ? "" : f.getFormatExpr(),
                        f.getSummaryType() == null ? "" : f.getSummaryType().trim().toUpperCase(Locale.ROOT),
                        !Boolean.FALSE.equals(f.getDetailVisible()),
                        Boolean.TRUE.equals(f.getFormVisible()),
                        Boolean.TRUE.equals(f.getFormRequired()),
                        Boolean.TRUE.equals(f.getFormReadonly()),
                        f.getFormControlType() == null || f.getFormControlType().isBlank() ? "INPUT" : f.getFormControlType().trim().toUpperCase(Locale.ROOT),
                        f.getDefaultValue() == null ? "" : f.getDefaultValue(),
                        f.getPlaceholder() == null ? "" : f.getPlaceholder(),
                        f.getExtraProps() == null ? "" : f.getExtraProps()
                )).toList();

        List<RuntimeQueryField> queryFields = allFields.stream()
                .filter(f -> "QUERY".equalsIgnoreCase(f.getFieldUsage()))
                .map(f -> new RuntimeQueryField(
                        f.getFieldName(),
                        f.getLabel() == null || f.getLabel().isBlank() ? f.getFieldName() : f.getLabel(),
                        !Boolean.FALSE.equals(f.getVisible()),
                        f.getQueryOp() == null || f.getQueryOp().isBlank() ? "LIKE" : f.getQueryOp(),
                        f.getControlType() == null || f.getControlType().isBlank() ? "INPUT" : f.getControlType(),
                        f.getDictType() == null ? "" : f.getDictType(),
                        parseStaticOptions(f.getStaticOptions()),
                        f.getDefaultValue() == null ? "" : f.getDefaultValue(),
                        f.getPlaceholder() == null ? "" : f.getPlaceholder()
                )).toList();

        List<RuntimeFilterItem> quickFilters = lstabFilterMapper.selectList(
                new LambdaQueryWrapper<CmptLstabFilterEntity>()
                        .eq(CmptLstabFilterEntity::getLstabId, tab.getId())
                        .eq(CmptLstabFilterEntity::getDisabled, false)
                        .orderByAsc(CmptLstabFilterEntity::getSortNo)
        ).stream().map(fl -> new RuntimeFilterItem(
                fl.getId(),
                fl.getGroupName() == null || fl.getGroupName().isBlank() ? "快捷筛选" : fl.getGroupName(),
                fl.getLabel(),
                Boolean.TRUE.equals(fl.getIsDefault())
        )).toList();

        List<CmptLstabActionEntity> actions = lstabActionMapper.selectList(
                new LambdaQueryWrapper<CmptLstabActionEntity>()
                        .eq(CmptLstabActionEntity::getLstabId, tab.getId())
                        .eq(CmptLstabActionEntity::getDisabled, false)
                        .orderByAsc(CmptLstabActionEntity::getSortNo)
        );
        List<RuntimeAction> allowed = actions.stream()
                .filter(a -> a.getPermCode() == null || a.getPermCode().isBlank() || !StpUtil.isLogin() || StpUtil.hasPermission(a.getPermCode().trim()))
                .map(a -> new RuntimeAction(
                        a.getId(),
                        a.getActionCode(),
                        a.getActionName(),
                        a.getPosition() == null ? "TOOLBAR" : a.getPosition(),
                        a.getBtnType() == null || a.getBtnType().isBlank() ? "primary" : a.getBtnType(),
                        a.getIcon() == null ? "" : a.getIcon(),
                        a.getActionType() == null ? "EMIT" : a.getActionType(),
                        a.getActionTarget() == null ? "" : a.getActionTarget(),
                        a.getConfirmText() == null ? "" : a.getConfirmText()
                )).toList();

        List<RuntimeAction> toolbarActions = allowed.stream().filter(a -> "TOOLBAR".equalsIgnoreCase(a.position())).toList();
        List<RuntimeAction> rowActions = allowed.stream().filter(a -> "ROW".equalsIgnoreCase(a.position())).toList();

        boolean canWrite = Boolean.TRUE.equals(tab.getAllowWrite())
                && "TABLE".equalsIgnoreCase(res.getResType())
                && !Boolean.TRUE.equals(res.getIsView());

        return new RuntimeConfig(
                tab.getId(),
                tab.getListCode(),
                tab.getListName(),
                res.getResType(),
                tab.getRowKey() == null || tab.getRowKey().isBlank() ? "id" : tab.getRowKey(),
                !Boolean.FALSE.equals(tab.getShowSearch()),
                tab.getQueryCols() == null || tab.getQueryCols() <= 0 ? 4 : tab.getQueryCols(),
                !Boolean.FALSE.equals(tab.getShowIndex()),
                Boolean.TRUE.equals(tab.getShowSelection()),
                !Boolean.FALSE.equals(tab.getShowPager()),
                tab.getPageSize() == null || tab.getPageSize() <= 0 ? 20 : tab.getPageSize(),
                parsePageSizes(tab.getPageSizes()),
                tab.getDefaultSortField() == null ? "" : tab.getDefaultSortField(),
                tab.getDefaultSortOrder() == null || tab.getDefaultSortOrder().isBlank() ? "DESC" : tab.getDefaultSortOrder(),
                !Boolean.FALSE.equals(tab.getEnableExport()),
                canWrite,
                Boolean.TRUE.equals(tab.getShowSummary()),
                tab.getOperColWidth() == null ? 160 : tab.getOperColWidth(),
                !Boolean.FALSE.equals(tab.getFixedOper()),
                columns,
                queryFields,
                quickFilters,
                toolbarActions,
                rowActions
        );
    }

    public QuerySchema loadQuerySchema(CmptLstabEntity tab, boolean exportColumnsOnly) {
        CmptResourceEntity res = loadResource(tab.getResId());
        List<CmptResourceFieldEntity> resFields = resourceFieldMapper.selectList(
                new LambdaQueryWrapper<CmptResourceFieldEntity>().eq(CmptResourceFieldEntity::getResId, res.getId())
        );
        Map<String, CmptResourceFieldEntity> resFieldMap = resFields.stream()
                .collect(Collectors.toMap(f -> f.getFieldName().toLowerCase(Locale.ROOT), f -> f, (a, b) -> a));

        List<CmptLstabFieldEntity> tabFields = lstabFieldMapper.selectList(
                new LambdaQueryWrapper<CmptLstabFieldEntity>()
                        .eq(CmptLstabFieldEntity::getLstabId, tab.getId())
                        .orderByAsc(CmptLstabFieldEntity::getSortNo)
        );
        List<CmptLstabFieldEntity> colFields = tabFields.stream()
                .filter(f -> "COLUMN".equalsIgnoreCase(f.getFieldUsage()))
                .filter(f -> !exportColumnsOnly || (!Boolean.FALSE.equals(f.getExportable()) && !Boolean.FALSE.equals(f.getVisible())))
                .toList();
        Map<String, CmptLstabFieldEntity> queryFieldMap = tabFields.stream()
                .filter(f -> "QUERY".equalsIgnoreCase(f.getFieldUsage()))
                .collect(Collectors.toMap(f -> f.getFieldName().toLowerCase(Locale.ROOT), f -> f, (a, b) -> a));

        Set<String> allowedCols = new HashSet<>(resFieldMap.keySet());
        colFields.forEach(c -> allowedCols.add(c.getFieldName().toLowerCase(Locale.ROOT)));
        if (tab.getRowKey() != null && !tab.getRowKey().isBlank()) {
            allowedCols.add(tab.getRowKey().toLowerCase(Locale.ROOT));
        }
        return new QuerySchema(tab, res, resFieldMap, colFields, queryFieldMap, allowedCols);
    }

    public CmptLstabEntity loadActiveLstab(String listCode) {
        if (listCode == null || listCode.isBlank()) {
            throw new BusinessException("列表标识不能为空");
        }
        CmptLstabEntity tab = lstabMapper.selectOne(
                new LambdaQueryWrapper<CmptLstabEntity>()
                        .eq(CmptLstabEntity::getListCode, listCode.trim())
                        .last("LIMIT 1")
        );
        if (tab == null) {
            throw new BusinessException("未找到列表模型：" + listCode);
        }
        if (Boolean.TRUE.equals(tab.getDisabled())) {
            throw new BusinessException("该列表模型已停用：" + tab.getListName());
        }
        return tab;
    }

    public CmptLstabEntity loadLstabById(String lstabId) {
        CmptLstabEntity tab = lstabMapper.selectById(lstabId);
        if (tab == null) {
            throw new BusinessException("列表模型不存在");
        }
        return tab;
    }

    public CmptResourceEntity loadResource(String resId) {
        CmptResourceEntity res = resourceMapper.selectById(resId);
        if (res == null) {
            throw new BusinessException("列表绑定的数据资源不存在");
        }
        return res;
    }

    public void assertCanAccessLstab(CmptLstabEntity tab) {
        if (!StpUtil.isLogin()) {
            throw new BusinessException(401, "未登录或会话已过期");
        }
        if (StpUtil.hasPermission("*")
                || StpUtil.hasPermission("cmpt:lstab:list")
                || StpUtil.hasPermission("cmpt:help:view")) {
            return;
        }
        String requiredBuiltinPerm = BUILTIN_LIST_PERMS.get(tab.getListCode());
        if (requiredBuiltinPerm != null && StpUtil.hasPermission(requiredBuiltinPerm)) {
            return;
        }
        String userId = StpUtil.getLoginIdAsString();
        List<SysRoleEntity> activeRoles = loadUserActiveRoles(userId);
        if (activeRoles.stream().anyMatch(r -> "ROLE_ADMIN".equalsIgnoreCase(r.getRoleCode()))) {
            return;
        }
        Set<String> activeRoleIds = activeRoles.stream().map(SysRoleEntity::getId).collect(Collectors.toSet());
        if (!activeRoleIds.isEmpty()) {
            String code = tab.getListCode();
            List<String> expectedPaths = List.of(
                    "/table?key=" + code,
                    "/table?code=" + code,
                    "/cmpt/list/" + code
            );
            List<SysMenuEntity> matchedMenus = menuMapper.selectList(
                    new LambdaQueryWrapper<SysMenuEntity>()
                            .in(SysMenuEntity::getPath, expectedPaths)
                            .eq(SysMenuEntity::getDisabled, false)
            );
            if (!matchedMenus.isEmpty()) {
                Set<String> menuIds = matchedMenus.stream().map(SysMenuEntity::getId).collect(Collectors.toSet());
                Long granted = roleMenuMapper.selectCount(
                        new LambdaQueryWrapper<SysRoleMenuEntity>()
                                .in(SysRoleMenuEntity::getRoleId, activeRoleIds)
                                .in(SysRoleMenuEntity::getMenuId, menuIds)
                );
                if (granted != null && granted > 0) {
                    return;
                }
            }
        }
        Long ruleCount = lstabRuleMapper.selectCount(
                new LambdaQueryWrapper<CmptLstabRuleEntity>()
                        .eq(CmptLstabRuleEntity::getLstabId, tab.getId())
                        .eq(CmptLstabRuleEntity::getDisabled, false)
        );
        if (ruleCount != null && ruleCount > 0) {
            return;
        }
        throw new BusinessException(403, "无权访问该数据列表：" + tab.getListName());
    }

    public List<SysRoleEntity> loadUserActiveRoles(String userId) {
        List<SysUserRoleEntity> links = userRoleMapper.selectList(
                new LambdaQueryWrapper<SysUserRoleEntity>().eq(SysUserRoleEntity::getUserId, userId)
        );
        if (links.isEmpty()) return List.of();
        List<String> roleIds = links.stream().map(SysUserRoleEntity::getRoleId).distinct().toList();
        return roleMapper.selectList(
                new LambdaQueryWrapper<SysRoleEntity>()
                        .in(SysRoleEntity::getId, roleIds)
                        .eq(SysRoleEntity::getDisabled, false)
        );
    }

    public List<StaticOption> parseStaticOptions(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, new TypeReference<List<StaticOption>>() {});
        } catch (Exception e) {
            log.warn("解析 ls-tab 静态选项 JSON 失败：json={}, err={}", json, e.getMessage());
            return List.of();
        }
    }

    public List<FilterCondition> parseFilterConditions(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, new TypeReference<List<FilterCondition>>() {});
        } catch (Exception e) {
            log.warn("解析 ls-tab 数据权限条件 JSON 失败：json={}, err={}", json, e.getMessage());
            return List.of();
        }
    }

    public List<String> parseStringList(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {});
        } catch (Exception e) {
            log.debug("解析字符串列表 JSON 失败，按逗号分隔解析：raw={}, err={}", json, e.getMessage());
            return Arrays.stream(json.split(",")).map(String::trim).filter(s -> !s.isBlank()).toList();
        }
    }

    private List<Integer> parsePageSizes(String str) {
        if (str == null || str.isBlank()) return List.of(10, 20, 50, 100);
        List<Integer> res = new ArrayList<>();
        for (String p : str.split(",")) {
            try {
                int v = Integer.parseInt(p.trim());
                if (v > 0) res.add(v);
            } catch (Exception e) {
                log.debug("忽略非法分页大小配置项：token={}", p);
            }
        }
        return res.isEmpty() ? List.of(10, 20, 50, 100) : res;
    }
}
