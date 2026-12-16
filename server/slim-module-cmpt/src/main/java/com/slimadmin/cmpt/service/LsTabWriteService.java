package com.slimadmin.cmpt.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.cmpt.domain.CmptLstabActionEntity;
import com.slimadmin.cmpt.domain.CmptLstabEntity;
import com.slimadmin.cmpt.domain.CmptLstabFieldEntity;
import com.slimadmin.cmpt.domain.CmptResourceEntity;
import com.slimadmin.cmpt.domain.CmptResourceFieldEntity;
import com.slimadmin.cmpt.mapper.CmptLstabActionMapper;
import com.slimadmin.cmpt.service.LsTabSchemaResolver.QuerySchema;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.system.service.DynamicDataSourceManager;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 低代码列表（ls-tab）受控单表写入服务：
 * 仅对显式开启 allowWrite 的物理表资源开放，强制执行字段白名单、必填校验、按钮权限与行级数据权限防越权检查。
 */
@Service
@RequiredArgsConstructor
public class LsTabWriteService {

    private static final Set<String> AUDIT_COLUMNS = Set.of(
            "create_by", "update_by", "create_time", "update_time", "deleted"
    );

    private final LsTabSchemaResolver schemaResolver;
    private final LsTabSqlBuilder sqlBuilder;
    private final DynamicDataSourceManager dsManager;
    private final CmptLstabActionMapper actionMapper;
    private final SysUserMapper userMapper;

    public record RuntimeSaveRequest(
            String listCode,
            Map<String, Object> data
    ) {}

    public record RuntimeUpdateRequest(
            String listCode,
            Object pkValue,
            Map<String, Object> data
    ) {}

    public record RuntimeDeleteRequest(
            String listCode,
            Object pkValue,
            List<Object> pkValues
    ) {}

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createRow(RuntimeSaveRequest req) {
        if (req == null || req.listCode() == null || req.listCode().isBlank()) {
            throw new BusinessException("列表标识不能为空");
        }
        QuerySchema schema = loadWritableSchema(req.listCode(), "OPEN_CREATE");
        CmptLstabEntity tab = schema.tab();
        CmptResourceEntity res = schema.resource();
        DynamicDataSourceManager.DsMeta dsMeta = dsManager.resolve(res.getDsId());
        String dbType = dsMeta.dbType();
        String qualifiedTable = dsManager.quoteQualifiedTable(dbType, dsMeta.schemaName(), res.getTableName());

        Map<String, Object> input = req.data() == null ? Map.of() : req.data();
        Map<String, CmptResourceFieldEntity> resFieldMap = schema.resFieldMap();
        String pkCol = resolvePkColumn(tab, res);

        LinkedHashMap<String, Object> valuesToWrite = new LinkedHashMap<>();
        List<CmptLstabFieldEntity> formCols = schema.colFields().stream()
                .filter(c -> Boolean.TRUE.equals(c.getFormVisible()))
                .toList();
        if (formCols.isEmpty()) {
            throw new BusinessException("当前列表模型尚未配置可填写的表单字段");
        }

        for (CmptLstabFieldEntity col : formCols) {
            String fn = col.getFieldName() == null ? "" : col.getFieldName().trim();
            if (fn.isEmpty()) continue;
            String lower = fn.toLowerCase(Locale.ROOT);
            if (sqlBuilder.isSensitiveColumn(fn) || AUDIT_COLUMNS.contains(lower)) continue;
            CmptResourceFieldEntity rf = resFieldMap.get(lower);
            if (rf == null) continue;

            Object raw = findInputValue(input, fn);
            if (isBlankValue(raw) && col.getDefaultValue() != null && !col.getDefaultValue().isBlank()) {
                raw = col.getDefaultValue().trim();
            }
            if (Boolean.TRUE.equals(col.getFormRequired()) && isBlankValue(raw)) {
                String label = (col.getLabel() == null || col.getLabel().isBlank()) ? fn : col.getLabel();
                throw new BusinessException("请填写「" + label + "」");
            }
            if (!isBlankValue(raw)) {
                valuesToWrite.put(rf.getFieldName(), sqlBuilder.coerceValue(raw, rf.getDataType(), false));
            }
        }

        // 若主键列为字符串且未提供，自动生成雪花 ID（兼容 SlimAdmin VARCHAR(32) 主键规范）
        CmptResourceFieldEntity pkMeta = resFieldMap.get(pkCol.toLowerCase(Locale.ROOT));
        Object generatedPk = null;
        if (pkMeta != null) {
            Object providedPk = findInputValue(valuesToWrite, pkMeta.getFieldName());
            if (isBlankValue(providedPk) && "STRING".equalsIgnoreCase(pkMeta.getDataType())) {
                generatedPk = IdWorker.getIdStr();
                valuesToWrite.put(pkMeta.getFieldName(), generatedPk);
            } else if (!isBlankValue(providedPk)) {
                generatedPk = providedPk;
            }
        }

        String operator = currentOperatorName();
        Timestamp now = Timestamp.valueOf(LocalDateTime.now());
        putIfResourceHas(valuesToWrite, resFieldMap, "create_by", operator);
        putIfResourceHas(valuesToWrite, resFieldMap, "update_by", operator);
        putIfResourceHas(valuesToWrite, resFieldMap, "create_time", now);
        putIfResourceHas(valuesToWrite, resFieldMap, "update_time", now);
        if (resFieldMap.containsKey("deleted")) {
            CmptResourceFieldEntity delMeta = resFieldMap.get("deleted");
            valuesToWrite.put(delMeta.getFieldName(), 0);
        }

        if (valuesToWrite.isEmpty()) {
            throw new BusinessException("没有可写入的有效字段");
        }

        List<String> colsSql = new ArrayList<>();
        List<String> paramsSql = new ArrayList<>();
        MapSqlParameterSource params = new MapSqlParameterSource();
        int idx = 0;
        for (Map.Entry<String, Object> entry : valuesToWrite.entrySet()) {
            String pName = "w_" + (idx++);
            colsSql.add(dsManager.quoteIdent(dbType, entry.getKey()));
            paramsSql.add(":" + pName);
            params.addValue(pName, entry.getValue());
        }

        String sql = "INSERT INTO " + qualifiedTable
                + " (" + String.join(", ", colsSql) + ")"
                + " VALUES (" + String.join(", ", paramsSql) + ")";
        try {
            dsMeta.jdbcTemplate().update(sql, params);
        } catch (Exception e) {
            throw new BusinessException("新增记录失败：" + extractRootMessage(e));
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("pkField", pkCol);
        result.put("pkValue", generatedPk);
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateRow(RuntimeUpdateRequest req) {
        if (req == null || req.listCode() == null || req.listCode().isBlank()) {
            throw new BusinessException("列表标识不能为空");
        }
        if (isBlankValue(req.pkValue())) {
            throw new BusinessException("缺少记录主键值");
        }
        QuerySchema schema = loadWritableSchema(req.listCode(), "OPEN_EDIT");
        CmptLstabEntity tab = schema.tab();
        CmptResourceEntity res = schema.resource();
        DynamicDataSourceManager.DsMeta dsMeta = dsManager.resolve(res.getDsId());
        String dbType = dsMeta.dbType();
        String qualifiedTable = dsManager.quoteQualifiedTable(dbType, dsMeta.schemaName(), res.getTableName());

        Map<String, CmptResourceFieldEntity> resFieldMap = schema.resFieldMap();
        String pkCol = resolvePkColumn(tab, res);
        CmptResourceFieldEntity pkMeta = resFieldMap.get(pkCol.toLowerCase(Locale.ROOT));
        if (pkMeta == null) {
            throw new BusinessException("主键字段未在数据表元数据中登记：" + pkCol);
        }
        Object coercedPk = sqlBuilder.coerceValue(req.pkValue(), pkMeta.getDataType(), false);

        // 先校验该行在当前用户行级数据权限内可见，防止水平越权篡改
        assertRowsInScope(schema, dsMeta, qualifiedTable, pkMeta, List.of(coercedPk));

        Map<String, Object> input = req.data() == null ? Map.of() : req.data();
        LinkedHashMap<String, Object> updates = new LinkedHashMap<>();
        List<CmptLstabFieldEntity> editableCols = schema.colFields().stream()
                .filter(c -> Boolean.TRUE.equals(c.getFormVisible()) && !Boolean.TRUE.equals(c.getFormReadonly()))
                .toList();
        if (editableCols.isEmpty()) {
            throw new BusinessException("当前列表模型未配置可编辑的表单字段");
        }

        for (CmptLstabFieldEntity col : editableCols) {
            String fn = col.getFieldName() == null ? "" : col.getFieldName().trim();
            if (fn.isEmpty()) continue;
            String lower = fn.toLowerCase(Locale.ROOT);
            if (lower.equals(pkMeta.getFieldName().toLowerCase(Locale.ROOT))) continue;
            if (sqlBuilder.isSensitiveColumn(fn) || AUDIT_COLUMNS.contains(lower)) continue;
            CmptResourceFieldEntity rf = resFieldMap.get(lower);
            if (rf == null) continue;
            if (!hasInputKey(input, fn)) continue;

            Object raw = findInputValue(input, fn);
            if (Boolean.TRUE.equals(col.getFormRequired()) && isBlankValue(raw)) {
                String label = (col.getLabel() == null || col.getLabel().isBlank()) ? fn : col.getLabel();
                throw new BusinessException("请填写「" + label + "」");
            }
            Object coerced = isBlankValue(raw)
                    ? ("STRING".equalsIgnoreCase(rf.getDataType()) ? "" : null)
                    : sqlBuilder.coerceValue(raw, rf.getDataType(), false);
            updates.put(rf.getFieldName(), coerced);
        }

        if (updates.isEmpty()) {
            throw new BusinessException("未提交任何可修改字段");
        }

        putIfResourceHas(updates, resFieldMap, "update_by", currentOperatorName());
        putIfResourceHas(updates, resFieldMap, "update_time", Timestamp.valueOf(LocalDateTime.now()));

        List<String> sets = new ArrayList<>();
        MapSqlParameterSource params = new MapSqlParameterSource();
        int idx = 0;
        for (Map.Entry<String, Object> entry : updates.entrySet()) {
            String pName = "u_" + (idx++);
            sets.add(dsManager.quoteIdent(dbType, entry.getKey()) + " = :" + pName);
            params.addValue(pName, entry.getValue());
        }
        params.addValue("_pk", coercedPk);

        StringBuilder sql = new StringBuilder("UPDATE ")
                .append(qualifiedTable)
                .append(" SET ")
                .append(String.join(", ", sets))
                .append(" WHERE ")
                .append(dsManager.quoteIdent(dbType, pkMeta.getFieldName()))
                .append(" = :_pk");
        if (resFieldMap.containsKey("deleted")) {
            sql.append(" AND ").append(dsManager.quoteIdent(dbType, resFieldMap.get("deleted").getFieldName())).append(" = 0");
        }

        try {
            int affected = dsMeta.jdbcTemplate().update(sql.toString(), params);
            if (affected <= 0) {
                throw new BusinessException("未找到待更新的目标记录");
            }
        } catch (BusinessException be) {
            throw be;
        } catch (Exception e) {
            throw new BusinessException("更新记录失败：" + extractRootMessage(e));
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public int deleteRows(RuntimeDeleteRequest req) {
        if (req == null || req.listCode() == null || req.listCode().isBlank()) {
            throw new BusinessException("列表标识不能为空");
        }
        List<Object> rawIds = new ArrayList<>();
        if (req.pkValues() != null) {
            for (Object id : req.pkValues()) {
                if (!isBlankValue(id)) rawIds.add(id);
            }
        }
        if (!isBlankValue(req.pkValue())) {
            rawIds.add(req.pkValue());
        }
        if (rawIds.isEmpty()) {
            throw new BusinessException("请选择需要删除的记录");
        }
        if (rawIds.size() > 200) {
            throw new BusinessException("单次最多批量删除 200 条记录");
        }

        QuerySchema schema = loadWritableSchema(req.listCode(), "DELETE_ROW");
        CmptLstabEntity tab = schema.tab();
        CmptResourceEntity res = schema.resource();
        DynamicDataSourceManager.DsMeta dsMeta = dsManager.resolve(res.getDsId());
        String dbType = dsMeta.dbType();
        String qualifiedTable = dsManager.quoteQualifiedTable(dbType, dsMeta.schemaName(), res.getTableName());

        Map<String, CmptResourceFieldEntity> resFieldMap = schema.resFieldMap();
        String pkCol = resolvePkColumn(tab, res);
        CmptResourceFieldEntity pkMeta = resFieldMap.get(pkCol.toLowerCase(Locale.ROOT));
        if (pkMeta == null) {
            throw new BusinessException("主键字段未在数据表元数据中登记：" + pkCol);
        }

        List<Object> coercedIds = rawIds.stream()
                .map(id -> sqlBuilder.coerceValue(id, pkMeta.getDataType(), false))
                .distinct()
                .toList();

        assertRowsInScope(schema, dsMeta, qualifiedTable, pkMeta, coercedIds);

        MapSqlParameterSource params = new MapSqlParameterSource();
        params.addValue("_pks", coercedIds);
        String pkIdent = dsManager.quoteIdent(dbType, pkMeta.getFieldName());

        String sql;
        if (resFieldMap.containsKey("deleted")) {
            List<String> sets = new ArrayList<>();
            sets.add(dsManager.quoteIdent(dbType, resFieldMap.get("deleted").getFieldName()) + " = 1");
            if (resFieldMap.containsKey("update_by")) {
                sets.add(dsManager.quoteIdent(dbType, resFieldMap.get("update_by").getFieldName()) + " = :_op");
                params.addValue("_op", currentOperatorName());
            }
            if (resFieldMap.containsKey("update_time")) {
                sets.add(dsManager.quoteIdent(dbType, resFieldMap.get("update_time").getFieldName()) + " = :_now");
                params.addValue("_now", Timestamp.valueOf(LocalDateTime.now()));
            }
            sql = "UPDATE " + qualifiedTable + " SET " + String.join(", ", sets)
                    + " WHERE " + pkIdent + " IN (:_pks)";
        } else {
            sql = "DELETE FROM " + qualifiedTable + " WHERE " + pkIdent + " IN (:_pks)";
        }

        try {
            return dsMeta.jdbcTemplate().update(sql, params);
        } catch (Exception e) {
            throw new BusinessException("删除记录失败：" + extractRootMessage(e));
        }
    }

    private QuerySchema loadWritableSchema(String listCode, String actionType) {
        CmptLstabEntity tab = schemaResolver.loadActiveLstab(listCode);
        schemaResolver.assertCanAccessLstab(tab);
        if (!Boolean.TRUE.equals(tab.getAllowWrite())) {
            throw new BusinessException(403, "当前列表未开启单表增删改权限");
        }
        QuerySchema schema = schemaResolver.loadQuerySchema(tab, false);
        CmptResourceEntity res = schema.resource();
        if (!"TABLE".equalsIgnoreCase(res.getResType()) || Boolean.TRUE.equals(res.getIsView())) {
            throw new BusinessException(400, "仅物理数据表资源支持单表写入，视图与 SQL 脚本仅限只读查询");
        }
        assertActionPermission(tab.getId(), actionType);
        return schema;
    }

    private void assertActionPermission(String lstabId, String actionType) {
        if (StpUtil.hasPermission("*")) return;
        List<CmptLstabActionEntity> actions = actionMapper.selectList(
                new LambdaQueryWrapper<CmptLstabActionEntity>()
                        .eq(CmptLstabActionEntity::getLstabId, lstabId)
                        .eq(CmptLstabActionEntity::getActionType, actionType)
                        .eq(CmptLstabActionEntity::getDisabled, false)
        );
        if (actions.isEmpty()) return;
        boolean hasAnyPublic = actions.stream().anyMatch(a -> a.getPermCode() == null || a.getPermCode().isBlank());
        if (hasAnyPublic) return;
        boolean permitted = actions.stream()
                .map(a -> a.getPermCode().trim())
                .anyMatch(StpUtil::hasPermission);
        if (!permitted) {
            throw new BusinessException(403, "当前账号缺少执行该操作的按钮权限");
        }
    }

    private void assertRowsInScope(
            QuerySchema schema,
            DynamicDataSourceManager.DsMeta dsMeta,
            String qualifiedTable,
            CmptResourceFieldEntity pkMeta,
            List<Object> pkValues
    ) {
        List<String> whereParts = new ArrayList<>();
        MapSqlParameterSource params = new MapSqlParameterSource();
        int[] seq = new int[]{0};

        sqlBuilder.appendDataPermissionClauses(
                schema.tab(), null, schema.allowedCols(), schema.resFieldMap(), dsMeta.dbType(), whereParts, params, seq
        );
        if (schema.resFieldMap().containsKey("deleted")) {
            whereParts.add("_t." + dsManager.quoteIdent(dsMeta.dbType(), schema.resFieldMap().get("deleted").getFieldName()) + " = 0");
        }
        params.addValue("_scope_pks", pkValues);
        whereParts.add("_t." + dsManager.quoteIdent(dsMeta.dbType(), pkMeta.getFieldName()) + " IN (:_scope_pks)");

        String checkSql = "SELECT COUNT(1) FROM " + qualifiedTable + " _t WHERE " + String.join(" AND ", whereParts);
        Long cnt = dsMeta.jdbcTemplate().queryForObject(checkSql, params, Long.class);
        if (cnt == null || cnt < pkValues.size()) {
            throw new BusinessException(403, "目标记录不存在或超出当前账号的数据权限范围");
        }
    }

    private String resolvePkColumn(CmptLstabEntity tab, CmptResourceEntity res) {
        if (tab.getRowKey() != null && !tab.getRowKey().isBlank()) return tab.getRowKey().trim();
        if (res.getPkField() != null && !res.getPkField().isBlank()) return res.getPkField().trim();
        return "id";
    }

    private String currentOperatorName() {
        if (!StpUtil.isLogin()) return "system";
        String uid = StpUtil.getLoginIdAsString();
        SysUserEntity u = userMapper.selectById(uid);
        return (u != null && u.getUsername() != null && !u.getUsername().isBlank()) ? u.getUsername() : uid;
    }

    private void putIfResourceHas(
            Map<String, Object> target,
            Map<String, CmptResourceFieldEntity> resFieldMap,
            String lowerKey,
            Object val
    ) {
        CmptResourceFieldEntity rf = resFieldMap.get(lowerKey);
        if (rf != null) {
            target.put(rf.getFieldName(), val);
        }
    }

    private boolean hasInputKey(Map<String, Object> input, String fieldName) {
        if (input.containsKey(fieldName)) return true;
        for (String k : input.keySet()) {
            if (k != null && k.equalsIgnoreCase(fieldName)) return true;
        }
        return false;
    }

    private Object findInputValue(Map<String, Object> input, String fieldName) {
        if (input.containsKey(fieldName)) return input.get(fieldName);
        for (Map.Entry<String, Object> entry : input.entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(fieldName)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private boolean isBlankValue(Object val) {
        if (val == null) return true;
        if (val instanceof String s) return s.isBlank();
        return false;
    }

    private String extractRootMessage(Exception e) {
        Throwable cur = e;
        while (cur.getCause() != null) {
            cur = cur.getCause();
        }
        return cur.getMessage() == null ? e.getClass().getSimpleName() : cur.getMessage();
    }
}
