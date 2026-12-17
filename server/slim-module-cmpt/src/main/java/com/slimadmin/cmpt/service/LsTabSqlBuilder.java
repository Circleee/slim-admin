package com.slimadmin.cmpt.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.cmpt.domain.*;
import com.slimadmin.cmpt.mapper.CmptLstabFilterMapper;
import com.slimadmin.cmpt.mapper.CmptLstabRuleMapper;
import com.slimadmin.cmpt.service.LsTabRuntimeService.*;
import com.slimadmin.cmpt.service.LsTabSchemaResolver.QuerySchema;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.system.domain.*;
import com.slimadmin.system.mapper.SysOrgMapper;
import com.slimadmin.system.service.DynamicDataSourceManager;
import com.slimadmin.system.service.SystemCacheService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 低代码列表（ls-tab）安全 SQL 构建、行级数据权限过滤与字典翻译引擎
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LsTabSqlBuilder {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final Set<String> SENSITIVE_COLS = Set.of(
            "password_hash", "password", "passwd", "pwd", "secret", "secret_key", "access_secret", "id_card"
    );

    private final CmptLstabFilterMapper lstabFilterMapper;
    private final CmptLstabRuleMapper lstabRuleMapper;
    private final SysUserMapper userMapper;
    private final SysOrgMapper orgMapper;
    private final SystemCacheService cacheService;
    private final DynamicDataSourceManager dsManager;
    private final LsTabSchemaResolver schemaResolver;

    public record PreparedQuery(
            DynamicDataSourceManager.DsMeta dsMeta,
            String baseFrom,
            String whereClause,
            String orderClause,
            String projection,
            MapSqlParameterSource params,
            DataScopeEvalResult dataScopeEval
    ) {}

    public PreparedQuery prepareQuery(
            QuerySchema schema,
            Map<String, Object> queryParams,
            List<String> filterIds,
            String sortField,
            String sortOrder,
            Map<String, Object> extraParams,
            SysUserEntity overrideUser
    ) {
        CmptLstabEntity tab = schema.tab();
        DynamicDataSourceManager.DsMeta dsMeta = dsManager.resolve(schema.resource().getDsId());
        MapSqlParameterSource params = new MapSqlParameterSource();
        String baseFrom = buildBaseFrom(schema.resource(), dsMeta, extraParams, params, overrideUser);

        List<String> whereParts = new ArrayList<>();
        int[] paramSeq = new int[]{0};

        DataScopeEvalResult eval = appendDataPermissionClauses(
                tab, overrideUser, schema.allowedCols(), schema.resFieldMap(), dsMeta.dbType(), whereParts, params, paramSeq
        );

        if (queryParams != null) {
            for (Map.Entry<String, Object> entry : queryParams.entrySet()) {
                String rawKey = entry.getKey();
                Object rawVal = entry.getValue();
                if (rawKey == null || isEmptyValue(rawVal)) continue;
                CmptLstabFieldEntity qf = schema.queryFieldMap().get(rawKey.trim().toLowerCase(Locale.ROOT));
                if (qf == null) continue;
                String colName = qf.getFieldName();
                String dataType = resolveDataType(colName, schema.resFieldMap());
                String op = qf.getQueryOp() == null ? "LIKE" : qf.getQueryOp().toUpperCase(Locale.ROOT);
                appendCondition(whereParts, params, paramSeq, dsMeta.dbType(), colName, op, rawVal, dataType);
            }
        }

        if (filterIds != null && !filterIds.isEmpty()) {
            List<CmptLstabFilterEntity> matchedFilters = lstabFilterMapper.selectList(
                    new LambdaQueryWrapper<CmptLstabFilterEntity>()
                            .eq(CmptLstabFilterEntity::getLstabId, tab.getId())
                            .eq(CmptLstabFilterEntity::getDisabled, false)
                            .in(CmptLstabFilterEntity::getId, filterIds)
            );
            for (CmptLstabFilterEntity fl : matchedFilters) {
                for (FilterCondition cond : schemaResolver.parseFilterConditions(fl.getConditionsJson())) {
                    if (cond.field() == null || !schema.allowedCols().contains(cond.field().toLowerCase(Locale.ROOT))) {
                        continue;
                    }
                    String dataType = resolveDataType(cond.field(), schema.resFieldMap());
                    String op = cond.op() == null ? "EQ" : cond.op().toUpperCase(Locale.ROOT);
                    appendCondition(whereParts, params, paramSeq, dsMeta.dbType(), cond.field(), op, cond.value(), dataType);
                }
            }
        }

        String whereClause = whereParts.isEmpty() ? "" : " WHERE " + String.join(" AND ", whereParts);
        String resolvedSortField = (sortField != null && !sortField.isBlank()) ? sortField.trim() : tab.getDefaultSortField();
        String resolvedSortOrder = (sortOrder != null && !sortOrder.isBlank()) ? sortOrder.trim().toUpperCase(Locale.ROOT) : tab.getDefaultSortOrder();
        String orderClause = "";
        if (resolvedSortField != null && !resolvedSortField.isBlank()
                && schema.allowedCols().contains(resolvedSortField.toLowerCase(Locale.ROOT))) {
            String dir = "ASC".equalsIgnoreCase(resolvedSortOrder) || "ASCENDING".equalsIgnoreCase(resolvedSortOrder) ? "ASC" : "DESC";
            orderClause = " ORDER BY _t." + dsManager.quoteIdent(dsMeta.dbType(), resolvedSortField) + " " + dir;
        }
        String projection = buildSafeProjection(dsMeta.dbType(), tab, schema.colFields(), schema.allowedCols());
        return new PreparedQuery(dsMeta, baseFrom, whereClause, orderClause, projection, params, eval);
    }

    public long countTotal(PreparedQuery prepared) {
        String countSql = "SELECT COUNT(1) FROM " + prepared.baseFrom() + prepared.whereClause();
        Long totalObj = prepared.dsMeta().jdbcTemplate().queryForObject(countSql, prepared.params(), Long.class);
        return totalObj == null ? 0L : totalObj;
    }

    /**
     * 基于相同的筛选条件与行级数据权限，计算全量数据的聚合汇总行（SUM / AVG / COUNT）
     */
    public Map<String, Object> executeSummary(
            PreparedQuery prepared,
            List<CmptLstabFieldEntity> colFields,
            Set<String> allowedCols
    ) {
        String dbType = prepared.dsMeta().dbType();
        List<String> exprs = new ArrayList<>();
        List<String> fieldNames = new ArrayList<>();
        for (CmptLstabFieldEntity col : colFields) {
            if (col.getFieldName() == null || col.getFieldName().isBlank()) continue;
            String fn = col.getFieldName().trim();
            if (isSensitiveColumn(fn)) continue;
            if (allowedCols != null && !allowedCols.contains(fn.toLowerCase(Locale.ROOT))) continue;
            String sumType = col.getSummaryType() == null ? "" : col.getSummaryType().trim().toUpperCase(Locale.ROOT);
            if (sumType.isEmpty() || "NONE".equals(sumType)) continue;

            String qCol = "_t." + dsManager.quoteIdent(dbType, fn);
            String alias = dsManager.quoteIdent(dbType, fn);
            String aggExpr = switch (sumType) {
                case "SUM" -> "COALESCE(SUM(" + qCol + "), 0) AS " + alias;
                case "AVG" -> "MYSQL".equalsIgnoreCase(dbType)
                        ? "COALESCE(ROUND(AVG(" + qCol + "), 2), 0) AS " + alias
                        : "COALESCE(ROUND(AVG(" + qCol + ")::numeric, 2), 0) AS " + alias;
                case "COUNT" -> "COUNT(" + qCol + ") AS " + alias;
                default -> null;
            };
            if (aggExpr != null) {
                exprs.add(aggExpr);
                fieldNames.add(fn);
            }
        }
        if (exprs.isEmpty()) {
            return Map.of();
        }
        String sql = "SELECT " + String.join(", ", exprs) + " FROM " + prepared.baseFrom() + prepared.whereClause();
        MapSqlParameterSource summaryParams = new MapSqlParameterSource(prepared.params().getValues());
        try {
            List<Map<String, Object>> rows = prepared.dsMeta().jdbcTemplate().queryForList(sql, summaryParams);
            if (rows.isEmpty()) return Map.of();
            Map<String, Object> raw = rows.get(0);
            Map<String, Object> out = new LinkedHashMap<>();
            for (String fn : fieldNames) {
                Object val = raw.get(fn);
                if (val == null) {
                    val = raw.get(fn.toLowerCase(Locale.ROOT));
                }
                if (val instanceof BigDecimal bd) {
                    out.put(fn, bd.stripTrailingZeros().scale() <= 0 ? bd.longValue() : bd.doubleValue());
                } else if (val != null) {
                    out.put(fn, val);
                } else {
                    out.put(fn, 0);
                }
            }
            return out;
        } catch (Exception e) {
            return Map.of();
        }
    }

    boolean isSensitiveColumn(String fieldName) {
        return fieldName != null && SENSITIVE_COLS.contains(fieldName.trim().toLowerCase(Locale.ROOT));
    }

    public List<Map<String, Object>> executePagedRows(PreparedQuery prepared, List<CmptLstabFieldEntity> colFields, long limit, Long offset) {
        String selectSql = "SELECT " + prepared.projection() + " FROM " + prepared.baseFrom()
                + prepared.whereClause() + prepared.orderClause()
                + (offset == null ? " LIMIT :_limit" : " LIMIT :_limit OFFSET :_offset");
        prepared.params().addValue("_limit", limit);
        if (offset != null) {
            prepared.params().addValue("_offset", offset);
        }
        return executeAndFormatRows(prepared.dsMeta(), selectSql, prepared.params(), colFields);
    }

    private String buildSafeProjection(
            String dbType,
            CmptLstabEntity tab,
            List<CmptLstabFieldEntity> colFields,
            Set<String> allowedCols
    ) {
        LinkedHashSet<String> cols = new LinkedHashSet<>();
        if (tab.getRowKey() != null && !tab.getRowKey().isBlank()) {
            String rk = tab.getRowKey().trim();
            if (!SENSITIVE_COLS.contains(rk.toLowerCase(Locale.ROOT))) {
                cols.add(rk);
            }
        }
        for (CmptLstabFieldEntity c : colFields) {
            if (c.getFieldName() == null || c.getFieldName().isBlank()) continue;
            String fn = c.getFieldName().trim();
            if (!SENSITIVE_COLS.contains(fn.toLowerCase(Locale.ROOT))) {
                cols.add(fn);
            }
        }
        if (cols.isEmpty() && allowedCols != null) {
            for (String ac : allowedCols) {
                if (!SENSITIVE_COLS.contains(ac.toLowerCase(Locale.ROOT))) {
                    cols.add(ac);
                }
            }
        }
        if (cols.isEmpty()) {
            return "_t.*";
        }
        return cols.stream()
                .map(c -> "_t." + dsManager.quoteIdent(dbType, c))
                .collect(Collectors.joining(", "));
    }

    private List<Map<String, Object>> executeAndFormatRows(
            DynamicDataSourceManager.DsMeta dsMeta,
            String sql,
            MapSqlParameterSource params,
            List<CmptLstabFieldEntity> colFields
    ) {
        Map<String, Map<String, SysDictDataEntity>> dictMaps = new HashMap<>();
        Map<String, Map<String, StaticOption>> staticMaps = new HashMap<>();
        for (CmptLstabFieldEntity col : colFields) {
            if (col.getDictType() != null && !col.getDictType().isBlank()) {
                List<SysDictDataEntity> items = cacheService.getDictData(col.getDictType());
                Map<String, SysDictDataEntity> m = new HashMap<>();
                for (SysDictDataEntity it : items) {
                    m.put(it.getDictValue(), it);
                }
                dictMaps.put(col.getFieldName(), m);
            } else if (col.getStaticOptions() != null && !col.getStaticOptions().isBlank()) {
                Map<String, StaticOption> m = new HashMap<>();
                for (StaticOption opt : schemaResolver.parseStaticOptions(col.getStaticOptions())) {
                    m.put(opt.value(), opt);
                }
                staticMaps.put(col.getFieldName(), m);
            }
        }

        List<Map<String, Object>> rawRows;
        try {
            rawRows = dsMeta.jdbcTemplate().queryForList(sql, params);
        } catch (Exception e) {
            throw new BusinessException("列表查询执行失败：" + (e.getCause() != null ? e.getCause().getMessage() : e.getMessage()));
        }

        List<Map<String, Object>> formatted = new ArrayList<>(rawRows.size());
        for (Map<String, Object> raw : rawRows) {
            Map<String, Object> row = new LinkedHashMap<>();
            for (Map.Entry<String, Object> entry : raw.entrySet()) {
                if (entry.getKey() != null && SENSITIVE_COLS.contains(entry.getKey().toLowerCase(Locale.ROOT))) {
                    continue;
                }
                Object val = entry.getValue();
                if (val instanceof Timestamp ts) {
                    val = ts.toLocalDateTime().format(DT_FMT);
                } else if (val instanceof Date d) {
                    val = d.toLocalDate().format(DATE_FMT);
                }
                row.put(entry.getKey(), val);
            }
            for (CmptLstabFieldEntity col : colFields) {
                String fn = col.getFieldName();
                Object val = row.get(fn);
                if (val == null) continue;
                String strVal = String.valueOf(val);
                if (dictMaps.containsKey(fn)) {
                    SysDictDataEntity hit = dictMaps.get(fn).get(strVal);
                    if (hit != null) {
                        row.put(fn + "__label", hit.getDictLabel());
                        row.put(fn + "__tagType", hit.getTagType() == null ? "" : hit.getTagType());
                    }
                } else if (staticMaps.containsKey(fn)) {
                    StaticOption hit = staticMaps.get(fn).get(strVal);
                    if (hit != null) {
                        row.put(fn + "__label", hit.label());
                        row.put(fn + "__tagType", hit.tagType() == null ? "" : hit.tagType());
                    }
                }
            }
            formatted.add(row);
        }
        return formatted;
    }

    private String buildBaseFrom(
            CmptResourceEntity res,
            DynamicDataSourceManager.DsMeta dsMeta,
            Map<String, Object> extraParams,
            MapSqlParameterSource params,
            SysUserEntity overrideUser
    ) {
        if ("SQL".equalsIgnoreCase(res.getResType())) {
            String cleanSql = dsManager.validateReadOnlySql(res.getSqlText());
            Map<String, Object> ctx = buildCurrentUserContext(extraParams, overrideUser);
            DynamicDataSourceManager.BoundSql bound = dsManager.bindSqlTemplate(cleanSql, ctx);
            bound.params().getValues().forEach(params::addValue);
            return "(" + bound.sql() + ") _t";
        }
        String qualified = dsManager.quoteQualifiedTable(dsMeta.dbType(), dsMeta.schemaName(), res.getTableName());
        return qualified + " _t";
    }

    DataScopeEvalResult appendDataPermissionClauses(
            CmptLstabEntity tab,
            SysUserEntity overrideUser,
            Set<String> allowedCols,
            Map<String, CmptResourceFieldEntity> resFieldMap,
            String dbType,
            List<String> whereParts,
            MapSqlParameterSource params,
            int[] paramSeq
    ) {
        List<CmptLstabRuleEntity> allRules = lstabRuleMapper.selectList(
                new LambdaQueryWrapper<CmptLstabRuleEntity>()
                        .eq(CmptLstabRuleEntity::getLstabId, tab.getId())
                        .eq(CmptLstabRuleEntity::getDisabled, false)
                        .orderByDesc(CmptLstabRuleEntity::getPriority)
                        .orderByAsc(CmptLstabRuleEntity::getId)
        );
        if (allRules.isEmpty()) {
            return new DataScopeEvalResult(true, false, List.of(), "未配置启用中的数据权限规则，默认放行全部数据");
        }

        SysUserEntity user = overrideUser;
        if (user == null && StpUtil.isLogin()) {
            user = userMapper.selectById(StpUtil.getLoginIdAsString());
        }
        if (user == null) {
            whereParts.add("1 = 0");
            return new DataScopeEvalResult(false, true, List.of(), "未识别当前用户身份，已拦截数据访问");
        }

        List<SysRoleEntity> roles = schemaResolver.loadUserActiveRoles(user.getId());
        boolean isSuperAdmin = roles.stream().anyMatch(r -> "ROLE_ADMIN".equalsIgnoreCase(r.getRoleCode()));
        if (isSuperAdmin) {
            return new DataScopeEvalResult(true, false, List.of(), "超级管理员角色自动放行全部数据");
        }

        Set<String> userRoleIds = roles.stream().map(SysRoleEntity::getId).collect(Collectors.toSet());
        List<CmptLstabRuleEntity> roleMatched = allRules.stream()
                .filter(r -> r.getRoleId() != null && !r.getRoleId().isBlank() && userRoleIds.contains(r.getRoleId().trim()))
                .toList();

        List<CmptLstabRuleEntity> effectiveRules;
        if (!roleMatched.isEmpty()) {
            int maxPriority = roleMatched.stream()
                    .mapToInt(r -> r.getPriority() == null ? 0 : r.getPriority())
                    .max()
                    .orElse(0);
            effectiveRules = roleMatched.stream()
                    .filter(r -> (r.getPriority() == null ? 0 : r.getPriority()) == maxPriority)
                    .toList();
        } else {
            effectiveRules = allRules.stream()
                    .filter(r -> r.getRoleId() == null || r.getRoleId().isBlank())
                    .toList();
        }

        if (effectiveRules.isEmpty()) {
            whereParts.add("1 = 0");
            return new DataScopeEvalResult(false, true, List.of(), "当前用户角色未命中任何数据权限规则，且未配置默认兜底规则，已拦截全部数据");
        }

        List<String> matchedNames = effectiveRules.stream().map(CmptLstabRuleEntity::getRuleName).toList();
        List<String> orFragments = new ArrayList<>();
        List<String> descParts = new ArrayList<>();

        for (CmptLstabRuleEntity rule : effectiveRules) {
            if ("CONDITIONS".equalsIgnoreCase(rule.getRuleMode())) {
                List<String> condClauses = new ArrayList<>();
                for (FilterCondition cond : schemaResolver.parseFilterConditions(rule.getConditionsJson())) {
                    if (cond.field() == null || !allowedCols.contains(cond.field().toLowerCase(Locale.ROOT))) {
                        continue;
                    }
                    Object resolvedVal = resolveRulePlaceholder(cond.value(), user);
                    String op = cond.op() == null ? "EQ" : cond.op().toUpperCase(Locale.ROOT);
                    if (!"IS_NULL".equals(op) && !"IS_NOT_NULL".equals(op) && isEmptyValue(resolvedVal)) {
                        continue;
                    }
                    appendCondition(
                            condClauses, params, paramSeq, dbType,
                            cond.field(), op, resolvedVal, resolveDataType(cond.field(), resFieldMap)
                    );
                }
                if (!condClauses.isEmpty()) {
                    orFragments.add("(" + String.join(" AND ", condClauses) + ")");
                    descParts.add(rule.getRuleName() + "（条件过滤）");
                }
            } else {
                String scope = rule.getDataScope() == null ? "3" : rule.getDataScope().trim();
                String orgCol = (rule.getOrgColumn() == null || rule.getOrgColumn().isBlank()) ? "org_id" : rule.getOrgColumn().trim();
                String userCol = (rule.getUserColumn() == null || rule.getUserColumn().isBlank()) ? "id" : rule.getUserColumn().trim();

                switch (scope) {
                    case "1" -> {
                        return new DataScopeEvalResult(true, false, matchedNames, "命中规则「" + rule.getRuleName() + "」（全部数据），放行全部行");
                    }
                    case "2" -> {
                        List<String> customOrgs = schemaResolver.parseStringList(rule.getCustomOrgIds());
                        if (!customOrgs.isEmpty() && allowedCols.contains(orgCol.toLowerCase(Locale.ROOT))) {
                            String p = "dp_" + (paramSeq[0]++);
                            params.addValue(p, customOrgs);
                            orFragments.add("_t." + dsManager.quoteIdent(dbType, orgCol) + " IN (:" + p + ")");
                            descParts.add(rule.getRuleName() + "（自定机构 " + customOrgs.size() + " 个）");
                        } else {
                            orFragments.add("1 = 0");
                            descParts.add(rule.getRuleName() + "（未配置机构或机构列不匹配）");
                        }
                    }
                    case "3" -> {
                        if (user.getOrgId() != null && !user.getOrgId().isBlank() && allowedCols.contains(orgCol.toLowerCase(Locale.ROOT))) {
                            String p = "dp_" + (paramSeq[0]++);
                            params.addValue(p, user.getOrgId());
                            orFragments.add("_t." + dsManager.quoteIdent(dbType, orgCol) + " = :" + p);
                            descParts.add(rule.getRuleName() + "（仅本机构）");
                        } else {
                            orFragments.add("1 = 0");
                            descParts.add(rule.getRuleName() + "（用户无所属机构或机构列不匹配）");
                        }
                    }
                    case "4" -> {
                        Set<String> orgIds = collectOrgAndDescendants(user.getOrgId());
                        if (!orgIds.isEmpty() && allowedCols.contains(orgCol.toLowerCase(Locale.ROOT))) {
                            String p = "dp_" + (paramSeq[0]++);
                            params.addValue(p, new ArrayList<>(orgIds));
                            orFragments.add("_t." + dsManager.quoteIdent(dbType, orgCol) + " IN (:" + p + ")");
                            descParts.add(rule.getRuleName() + "（本机构及以下 " + orgIds.size() + " 个机构）");
                        } else {
                            orFragments.add("1 = 0");
                            descParts.add(rule.getRuleName() + "（用户无所属机构或机构列不匹配）");
                        }
                    }
                    case "5" -> {
                        if (allowedCols.contains(userCol.toLowerCase(Locale.ROOT))) {
                            String p = "dp_" + (paramSeq[0]++);
                            if ("create_by".equalsIgnoreCase(userCol)) {
                                List<String> selfMarkers = new ArrayList<>();
                                if (user.getId() != null && !user.getId().isBlank()) selfMarkers.add(user.getId());
                                if (user.getUsername() != null && !user.getUsername().isBlank()) selfMarkers.add(user.getUsername());
                                params.addValue(p, selfMarkers);
                                orFragments.add("_t." + dsManager.quoteIdent(dbType, userCol) + " IN (:" + p + ")");
                            } else {
                                Object bindVal = "username".equalsIgnoreCase(userCol) ? user.getUsername() : user.getId();
                                params.addValue(p, bindVal);
                                orFragments.add("_t." + dsManager.quoteIdent(dbType, userCol) + " = :" + p);
                            }
                            descParts.add(rule.getRuleName() + "（仅本人数据）");
                        } else {
                            orFragments.add("1 = 0");
                            descParts.add(rule.getRuleName() + "（用户列不匹配）");
                        }
                    }
                    default -> orFragments.add("1 = 0");
                }
            }
        }

        if (orFragments.isEmpty()) {
            whereParts.add("1 = 0");
            return new DataScopeEvalResult(false, true, matchedNames, "命中规则但未生成有效条件，已拦截数据访问");
        }
        whereParts.add("(" + String.join(" OR ", orFragments) + ")");
        return new DataScopeEvalResult(false, false, matchedNames, "命中规则：" + String.join("；", descParts));
    }

    private void appendCondition(
            List<String> whereParts,
            MapSqlParameterSource params,
            int[] seq,
            String dbType,
            String fieldName,
            String op,
            Object rawVal,
            String dataType
    ) {
        String colExpr = "_t." + dsManager.quoteIdent(dbType, fieldName);
        switch (op) {
            case "IS_NULL" -> whereParts.add(colExpr + " IS NULL");
            case "IS_NOT_NULL" -> whereParts.add(colExpr + " IS NOT NULL");
            case "LIKE" -> {
                String p = "p_" + (seq[0]++);
                params.addValue(p, "%" + String.valueOf(rawVal).trim() + "%");
                whereParts.add("MYSQL".equalsIgnoreCase(dbType)
                        ? "CAST(" + colExpr + " AS CHAR) LIKE :" + p
                        : "CAST(" + colExpr + " AS TEXT) ILIKE :" + p);
            }
            case "LEFT_LIKE" -> {
                String p = "p_" + (seq[0]++);
                params.addValue(p, String.valueOf(rawVal).trim() + "%");
                whereParts.add("MYSQL".equalsIgnoreCase(dbType)
                        ? "CAST(" + colExpr + " AS CHAR) LIKE :" + p
                        : "CAST(" + colExpr + " AS TEXT) ILIKE :" + p);
            }
            case "IN" -> {
                List<Object> list = toValueList(rawVal, dataType);
                if (!list.isEmpty()) {
                    String p = "p_" + (seq[0]++);
                    params.addValue(p, list);
                    whereParts.add(colExpr + " IN (:" + p + ")");
                }
            }
            case "BETWEEN" -> {
                if (rawVal instanceof List<?> arr && arr.size() >= 2) {
                    Object start = arr.get(0);
                    Object end = arr.get(1);
                    if (!isEmptyValue(start)) {
                        String p1 = "p_" + (seq[0]++);
                        params.addValue(p1, coerceValue(start, dataType, false));
                        whereParts.add(colExpr + " >= :" + p1);
                    }
                    if (!isEmptyValue(end)) {
                        String p2 = "p_" + (seq[0]++);
                        params.addValue(p2, coerceValue(end, dataType, true));
                        whereParts.add(colExpr + " <= :" + p2);
                    }
                }
            }
            case "NE" -> {
                String p = "p_" + (seq[0]++);
                params.addValue(p, coerceValue(rawVal, dataType, false));
                whereParts.add(colExpr + " <> :" + p);
            }
            case "GT" -> {
                String p = "p_" + (seq[0]++);
                params.addValue(p, coerceValue(rawVal, dataType, false));
                whereParts.add(colExpr + " > :" + p);
            }
            case "GTE" -> {
                String p = "p_" + (seq[0]++);
                params.addValue(p, coerceValue(rawVal, dataType, false));
                whereParts.add(colExpr + " >= :" + p);
            }
            case "LT" -> {
                String p = "p_" + (seq[0]++);
                params.addValue(p, coerceValue(rawVal, dataType, false));
                whereParts.add(colExpr + " < :" + p);
            }
            case "LTE" -> {
                String p = "p_" + (seq[0]++);
                params.addValue(p, coerceValue(rawVal, dataType, true));
                whereParts.add(colExpr + " <= :" + p);
            }
            default -> {
                String p = "p_" + (seq[0]++);
                params.addValue(p, coerceValue(rawVal, dataType, false));
                whereParts.add(colExpr + " = :" + p);
            }
        }
    }

    Object coerceValue(Object rawVal, String dataType, boolean isEndBound) {
        if (rawVal == null) return null;
        if ("BOOLEAN".equalsIgnoreCase(dataType)) {
            if (rawVal instanceof Boolean b) return b;
            String s = String.valueOf(rawVal).trim().toLowerCase(Locale.ROOT);
            return "true".equals(s) || "1".equals(s);
        }
        if ("NUMBER".equalsIgnoreCase(dataType)) {
            if (rawVal instanceof Number) return rawVal;
            try {
                return new BigDecimal(String.valueOf(rawVal).trim());
            } catch (Exception e) {
                log.debug("数值筛选条件解析失败，按原值传递：raw={}, err={}", rawVal, e.getMessage());
                return rawVal;
            }
        }
        if ("DATE".equalsIgnoreCase(dataType)) {
            String s = String.valueOf(rawVal).trim();
            if (s.length() >= 10) {
                try {
                    return Date.valueOf(LocalDate.parse(s.substring(0, 10), DATE_FMT));
                } catch (Exception e) {
                    log.debug("日期筛选条件解析失败，按原值传递：raw={}, err={}", s, e.getMessage());
                    return s;
                }
            }
        }
        if ("DATETIME".equalsIgnoreCase(dataType)) {
            String s = String.valueOf(rawVal).trim();
            try {
                if (s.length() == 10) {
                    LocalDate ld = LocalDate.parse(s, DATE_FMT);
                    LocalDateTime ldt = isEndBound ? ld.atTime(23, 59, 59) : ld.atStartOfDay();
                    return Timestamp.valueOf(ldt);
                }
                if (s.length() >= 19) {
                    return Timestamp.valueOf(LocalDateTime.parse(s.substring(0, 19).replace('T', ' '), DT_FMT));
                }
            } catch (Exception e) {
                log.debug("日期时间筛选条件解析失败，按原值传递：raw={}, err={}", s, e.getMessage());
                return s;
            }
        }
        return rawVal instanceof String s ? s.trim() : rawVal;
    }

    private List<Object> toValueList(Object rawVal, String dataType) {
        List<Object> list = new ArrayList<>();
        if (rawVal instanceof Collection<?> col) {
            for (Object item : col) {
                if (!isEmptyValue(item)) list.add(coerceValue(item, dataType, false));
            }
        } else if (rawVal != null) {
            for (String part : String.valueOf(rawVal).split(",")) {
                if (!part.isBlank()) list.add(coerceValue(part.trim(), dataType, false));
            }
        }
        return list;
    }

    private Set<String> collectOrgAndDescendants(String rootOrgId) {
        if (rootOrgId == null || rootOrgId.isBlank()) return Set.of();
        List<SysOrgEntity> allOrgs = orgMapper.selectList(null);
        Map<String, List<String>> childrenMap = new HashMap<>();
        for (SysOrgEntity o : allOrgs) {
            if (o.getParentId() != null && !o.getParentId().isBlank()) {
                childrenMap.computeIfAbsent(o.getParentId(), k -> new ArrayList<>()).add(o.getId());
            }
        }
        Set<String> result = new LinkedHashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        queue.add(rootOrgId);
        while (!queue.isEmpty()) {
            String cur = queue.poll();
            if (result.add(cur)) {
                for (String child : childrenMap.getOrDefault(cur, List.of())) {
                    if (!result.contains(child)) {
                        queue.add(child);
                    }
                }
            }
        }
        return result;
    }

    private Object resolveRulePlaceholder(Object rawVal, SysUserEntity user) {
        if (!(rawVal instanceof String s)) return rawVal;
        String t = s.trim();
        return switch (t) {
            case "#{user.id}" -> user.getId();
            case "#{user.username}" -> user.getUsername();
            case "#{user.realName}" -> user.getRealName();
            case "#{user.orgId}" -> user.getOrgId();
            case "#{user.orgCode}" -> user.getOrgCode();
            case "#{user.orgName}" -> user.getOrgName();
            default -> rawVal;
        };
    }

    private Map<String, Object> buildCurrentUserContext(Map<String, Object> extraParams, SysUserEntity overrideUser) {
        Map<String, Object> ctx = new HashMap<>();
        SysUserEntity user = overrideUser;
        if (user == null && StpUtil.isLogin()) {
            String userId = StpUtil.getLoginIdAsString();
            user = userMapper.selectById(userId);
        }
        if (user != null) {
            ctx.put("user.id", user.getId());
            ctx.put("user.username", user.getUsername());
            ctx.put("user.realName", user.getRealName());
            ctx.put("user.orgId", user.getOrgId());
            ctx.put("user.orgCode", user.getOrgCode());
            ctx.put("user.orgName", user.getOrgName());
        }
        if (extraParams != null) {
            extraParams.forEach((k, v) -> ctx.put("params." + k, v));
        }
        return ctx;
    }

    private String resolveDataType(String fieldName, Map<String, CmptResourceFieldEntity> resFieldMap) {
        CmptResourceFieldEntity rf = resFieldMap.get(fieldName.toLowerCase(Locale.ROOT));
        return rf == null || rf.getDataType() == null ? "STRING" : rf.getDataType();
    }

    private boolean isEmptyValue(Object val) {
        if (val == null) return true;
        if (val instanceof String s) return s.isBlank();
        if (val instanceof Collection<?> c) return c.isEmpty();
        return false;
    }
}
