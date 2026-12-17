package com.slimadmin.cmpt.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.slimadmin.cmpt.domain.CmptDialogEntity;
import com.slimadmin.cmpt.domain.CmptResourceEntity;
import com.slimadmin.cmpt.domain.CmptResourceFieldEntity;
import com.slimadmin.cmpt.mapper.CmptDialogMapper;
import com.slimadmin.cmpt.mapper.CmptResourceFieldMapper;
import com.slimadmin.cmpt.mapper.CmptResourceMapper;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.system.domain.SysDictDataEntity;
import com.slimadmin.system.service.DynamicDataSourceManager;
import com.slimadmin.system.service.SystemCacheService;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 自定义选择弹窗模型配置与运行时查询引擎服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CmptDialogService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Set<String> SENSITIVE_DIALOG_COLS = Set.of(
            "password_hash", "password", "passwd", "pwd", "secret", "secret_key", "access_secret", "id_card"
    );

    private final CmptDialogMapper dialogMapper;
    private final CmptResourceMapper resourceMapper;
    private final CmptResourceFieldMapper resourceFieldMapper;
    private final DynamicDataSourceManager dsManager;
    private final SystemCacheService cacheService;
    private final CmptResourceService resourceService;
    private final ObjectMapper objectMapper;

    public record DialogSummary(
            String id,
            String dialogCode,
            String dialogName,
            String resId,
            String resName,
            String resType,
            String selectionMode,
            String valueField,
            String labelField,
            String dialogWidth,
            int pageSize,
            boolean disabled,
            String remark,
            String createTime
    ) {}

    public record DialogColumnItem(
            String fieldName,
            String label,
            String width,
            String minWidth,
            String dictType
    ) {}

    public record DialogSearchItem(
            String fieldName,
            String label,
            String queryOp,
            String controlType,
            String dictType,
            String placeholder
    ) {}

    public record DialogFullConfig(
            String id,
            @NotBlank(message = "弹窗标识不能为空") String dialogCode,
            @NotBlank(message = "弹窗名称不能为空") String dialogName,
            @NotBlank(message = "请绑定数据资源") String resId,
            String selectionMode,
            @NotBlank(message = "键值字段不能为空") String valueField,
            @NotBlank(message = "显示名字段不能为空") String labelField,
            List<String> returnFields,
            List<DialogColumnItem> displayColumns,
            List<DialogSearchItem> searchFields,
            String dialogWidth,
            Integer pageSize,
            Boolean disabled,
            String remark
    ) {}

    public record DialogDataRequest(
            @NotBlank(message = "弹窗标识不能为空") String dialogCode,
            Integer pageNum,
            Integer pageSize,
            Map<String, Object> queryParams,
            Map<String, Object> extraParams
    ) {}

    public record ResolveLabelsRequest(
            @NotBlank(message = "弹窗标识不能为空") String dialogCode,
            List<String> values
    ) {}

    private record BaseSource(String fromExpr, MapSqlParameterSource params) {}

    public PageResult<DialogSummary> page(
            String dialogName, String dialogCode, String selectionMode, long pageNum, long pageSize
    ) {
        LambdaQueryWrapper<CmptDialogEntity> qw = new LambdaQueryWrapper<CmptDialogEntity>()
                .like(dialogName != null && !dialogName.isBlank(), CmptDialogEntity::getDialogName, dialogName == null ? null : dialogName.trim())
                .like(dialogCode != null && !dialogCode.isBlank(), CmptDialogEntity::getDialogCode, dialogCode == null ? null : dialogCode.trim())
                .eq(selectionMode != null && !selectionMode.isBlank(), CmptDialogEntity::getSelectionMode, selectionMode == null ? null : selectionMode.trim().toUpperCase(Locale.ROOT))
                .orderByDesc(CmptDialogEntity::getCreateTime);
        Page<CmptDialogEntity> page = dialogMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        Map<String, CmptResourceEntity> resMap = resourceMapper.selectList(null).stream()
                .collect(Collectors.toMap(CmptResourceEntity::getId, r -> r, (a, b) -> a));

        List<DialogSummary> records = page.getRecords().stream().map(e -> {
            CmptResourceEntity res = resMap.get(e.getResId());
            return new DialogSummary(
                    e.getId(),
                    e.getDialogCode(),
                    e.getDialogName(),
                    e.getResId(),
                    res == null ? "-" : res.getResName(),
                    res == null ? "TABLE" : res.getResType(),
                    e.getSelectionMode() == null ? "SINGLE" : e.getSelectionMode(),
                    e.getValueField() == null ? "id" : e.getValueField(),
                    e.getLabelField() == null ? "name" : e.getLabelField(),
                    e.getDialogWidth() == null ? "860px" : e.getDialogWidth(),
                    e.getPageSize() == null ? 10 : e.getPageSize(),
                    Boolean.TRUE.equals(e.getDisabled()),
                    e.getRemark() == null ? "" : e.getRemark(),
                    e.getCreateTime() == null ? "" : e.getCreateTime().format(DT_FMT)
            );
        }).toList();
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), records);
    }

    public DialogFullConfig detail(String id) {
        CmptDialogEntity e = dialogMapper.selectById(id);
        if (e == null) {
            throw new BusinessException(404, "选择弹窗不存在");
        }
        return toFullConfig(e);
    }

    @Transactional(rollbackFor = Exception.class)
    public DialogFullConfig save(DialogFullConfig req) {
        String code = req.dialogCode().trim();
        CmptResourceEntity res = resourceMapper.selectById(req.resId().trim());
        if (res == null) {
            throw new BusinessException(400, "绑定的数据资源不存在");
        }
        CmptDialogEntity entity;
        boolean isUpdate = req.id() != null && !req.id().isBlank();
        if (isUpdate) {
            entity = dialogMapper.selectById(req.id().trim());
            if (entity == null) {
                throw new BusinessException(404, "选择弹窗不存在");
            }
            checkCodeUnique(code, entity.getId());
        } else {
            checkCodeUnique(code, null);
            entity = new CmptDialogEntity();
        }
        entity.setDialogCode(code);
        entity.setDialogName(req.dialogName().trim());
        entity.setResId(res.getId());
        entity.setSelectionMode("MULTIPLE".equalsIgnoreCase(req.selectionMode()) ? "MULTIPLE" : "SINGLE");
        entity.setValueField(dsManager.validateIdentifier(req.valueField(), "键值字段"));
        entity.setLabelField(dsManager.validateIdentifier(req.labelField(), "显示名字段"));
        entity.setReturnFields(writeJson(req.returnFields() == null ? List.of() : req.returnFields()));
        entity.setDisplayColumns(writeJson(req.displayColumns() == null ? List.of() : req.displayColumns()));
        entity.setSearchFields(writeJson(req.searchFields() == null ? List.of() : req.searchFields()));
        entity.setDialogWidth(req.dialogWidth() == null || req.dialogWidth().isBlank() ? "860px" : req.dialogWidth().trim());
        entity.setPageSize(req.pageSize() == null || req.pageSize() < 5 ? 10 : Math.min(req.pageSize(), 100));
        entity.setDisabled(Boolean.TRUE.equals(req.disabled()));
        entity.setRemark(req.remark() == null ? "" : req.remark().trim());

        if (isUpdate) {
            dialogMapper.updateById(entity);
        } else {
            dialogMapper.insert(entity);
        }
        return toFullConfig(dialogMapper.selectById(entity.getId()));
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        dialogMapper.deleteById(id);
    }

    public DialogFullConfig runtimeConfig(String dialogCode) {
        return toFullConfig(requireActiveDialog(dialogCode));
    }

    public PageResult<Map<String, Object>> runtimeData(DialogDataRequest req) {
        CmptDialogEntity dialog = requireActiveDialog(req.dialogCode());
        CmptResourceEntity res = requireResource(dialog.getResId());
        DynamicDataSourceManager.DsMeta ds = dsManager.resolve(res.getDsId());
        DialogFullConfig cfg = toFullConfig(dialog);

        Set<String> allowedFields = loadAllowedFields(res, cfg);
        BaseSource source = buildBaseSource(ds, res, req.extraParams());

        List<String> whereClauses = new ArrayList<>();
        MapSqlParameterSource params = source.params();
        if ("TABLE".equalsIgnoreCase(res.getResType()) && allowedFields.contains("deleted")) {
            whereClauses.add(dsManager.quoteIdent(ds.dbType(), "deleted") + " = 0");
        }

        Map<String, DialogSearchItem> searchMap = cfg.searchFields().stream()
                .collect(Collectors.toMap(DialogSearchItem::fieldName, s -> s, (a, b) -> a));
        int pIdx = 0;
        if (req.queryParams() != null) {
            for (Map.Entry<String, Object> entry : req.queryParams().entrySet()) {
                String fname = entry.getKey();
                Object val = entry.getValue();
                if (val == null || String.valueOf(val).isBlank() || !allowedFields.contains(fname)) {
                    continue;
                }
                DialogSearchItem sf = searchMap.get(fname);
                String op = (sf == null || sf.queryOp() == null) ? "LIKE" : sf.queryOp().toUpperCase(Locale.ROOT);
                String qCol = dsManager.quoteIdent(ds.dbType(), fname);
                String pName = "_dp_" + (pIdx++);
                if ("EQ".equals(op)) {
                    whereClauses.add(qCol + " = :" + pName);
                    params.addValue(pName, val);
                } else {
                    String castCol = "POSTGRESQL".equalsIgnoreCase(ds.dbType()) ? "CAST(" + qCol + " AS TEXT)" : qCol;
                    whereClauses.add(castCol + " LIKE :" + pName);
                    params.addValue(pName, "%" + String.valueOf(val).trim() + "%");
                }
            }
        }

        String whereSql = whereClauses.isEmpty() ? "" : " WHERE " + String.join(" AND ", whereClauses);
        long total = Optional.ofNullable(
                ds.jdbcTemplate().queryForObject("SELECT COUNT(*) FROM " + source.fromExpr() + whereSql, params, Long.class)
        ).orElse(0L);

        int pNum = req.pageNum() == null || req.pageNum() < 1 ? 1 : req.pageNum();
        int pSize = req.pageSize() == null || req.pageSize() < 1 ? cfg.pageSize() : Math.min(req.pageSize(), 100);
        int offset = (pNum - 1) * pSize;
        String orderCol = dsManager.quoteIdent(ds.dbType(), cfg.valueField());
        String projection = buildSafeProjection(ds.dbType(), cfg);
        String dataSql = "SELECT " + projection + " FROM " + source.fromExpr() + whereSql + " ORDER BY " + orderCol + " ASC LIMIT " + pSize + " OFFSET " + offset;

        List<Map<String, Object>> rows = ds.jdbcTemplate().queryForList(dataSql, params);
        stripSensitiveFields(rows);
        formatAndTranslateRows(rows, cfg.displayColumns());
        return PageResult.of(total, pNum, pSize, rows);
    }

    public Map<String, String> resolveLabels(ResolveLabelsRequest req) {
        if (req.values() == null || req.values().isEmpty()) {
            return Map.of();
        }
        List<String> cleanVals = req.values().stream()
                .filter(v -> v != null && !v.isBlank())
                .map(String::trim)
                .distinct()
                .limit(200)
                .toList();
        if (cleanVals.isEmpty()) {
            return Map.of();
        }
        CmptDialogEntity dialog = requireActiveDialog(req.dialogCode());
        CmptResourceEntity res = requireResource(dialog.getResId());
        DynamicDataSourceManager.DsMeta ds = dsManager.resolve(res.getDsId());
        BaseSource source = buildBaseSource(ds, res, Map.of());

        String valCol = dsManager.quoteIdent(ds.dbType(), dialog.getValueField());
        String lblCol = dsManager.quoteIdent(ds.dbType(), dialog.getLabelField());
        String castVal = "POSTGRESQL".equalsIgnoreCase(ds.dbType()) ? "CAST(" + valCol + " AS TEXT)" : valCol;
        MapSqlParameterSource params = source.params();
        params.addValue("_vals", cleanVals);

        String sql = "SELECT " + valCol + " AS _k, " + lblCol + " AS _v FROM " + source.fromExpr()
                + " WHERE " + castVal + " IN (:_vals)";
        List<Map<String, Object>> rows = ds.jdbcTemplate().queryForList(sql, params);
        Map<String, String> out = new LinkedHashMap<>();
        for (Map<String, Object> r : rows) {
            if (r.get("_k") != null) {
                out.put(String.valueOf(r.get("_k")), r.get("_v") == null ? String.valueOf(r.get("_k")) : String.valueOf(r.get("_v")));
            }
        }
        return out;
    }

    private String buildSafeProjection(String dbType, DialogFullConfig cfg) {
        LinkedHashSet<String> cols = new LinkedHashSet<>();
        if (cfg.valueField() != null && !cfg.valueField().isBlank()) cols.add(cfg.valueField().trim());
        if (cfg.labelField() != null && !cfg.labelField().isBlank()) cols.add(cfg.labelField().trim());
        if (cfg.displayColumns() != null) {
            for (DialogColumnItem col : cfg.displayColumns()) {
                if (col.fieldName() != null && !col.fieldName().isBlank()) {
                    cols.add(col.fieldName().trim());
                }
            }
        }
        if (cfg.returnFields() != null) {
            for (String rf : cfg.returnFields()) {
                if (rf != null && !rf.isBlank()) {
                    cols.add(rf.trim());
                }
            }
        }
        List<String> safeCols = cols.stream()
                .filter(c -> !SENSITIVE_DIALOG_COLS.contains(c.toLowerCase(Locale.ROOT)))
                .map(c -> dsManager.quoteIdent(dbType, c))
                .toList();
        return safeCols.isEmpty() ? "*" : String.join(", ", safeCols);
    }

    private void stripSensitiveFields(List<Map<String, Object>> rows) {
        if (rows == null) return;
        for (Map<String, Object> row : rows) {
            row.keySet().removeIf(k -> k != null && SENSITIVE_DIALOG_COLS.contains(k.toLowerCase(Locale.ROOT)));
        }
    }

    private BaseSource buildBaseSource(DynamicDataSourceManager.DsMeta ds, CmptResourceEntity res, Map<String, Object> extraParams) {
        if ("SQL".equalsIgnoreCase(res.getResType())) {
            String cleanSql = dsManager.validateReadOnlySql(res.getSqlText());
            Map<String, Object> ctx = resourceService.buildCurrentUserContext(extraParams);
            DynamicDataSourceManager.BoundSql bound = dsManager.bindSqlTemplate(cleanSql, ctx);
            return new BaseSource("(" + bound.sql() + ") _dlg_src", bound.params());
        }
        String qualified = dsManager.quoteQualifiedTable(ds.dbType(), ds.schemaName(), res.getTableName());
        return new BaseSource(qualified, new MapSqlParameterSource());
    }

    private Set<String> loadAllowedFields(CmptResourceEntity res, DialogFullConfig cfg) {
        Set<String> set = new LinkedHashSet<>();
        resourceFieldMapper.selectList(
                new LambdaQueryWrapper<CmptResourceFieldEntity>().eq(CmptResourceFieldEntity::getResId, res.getId())
        ).forEach(f -> set.add(f.getFieldName()));
        set.add(cfg.valueField());
        set.add(cfg.labelField());
        cfg.displayColumns().forEach(c -> set.add(c.fieldName()));
        cfg.searchFields().forEach(s -> set.add(s.fieldName()));
        return set;
    }

    private void formatAndTranslateRows(List<Map<String, Object>> rows, List<DialogColumnItem> columns) {
        Map<String, Map<String, SysDictDataEntity>> dictMaps = new HashMap<>();
        for (DialogColumnItem col : columns) {
            if (col.dictType() != null && !col.dictType().isBlank()) {
                dictMaps.computeIfAbsent(col.dictType(), dt ->
                        cacheService.getDictData(dt).stream()
                                .collect(Collectors.toMap(SysDictDataEntity::getDictValue, d -> d, (a, b) -> a))
                );
            }
        }
        for (Map<String, Object> row : rows) {
            for (Map.Entry<String, Object> e : row.entrySet()) {
                if (e.getValue() instanceof Timestamp ts) {
                    e.setValue(ts.toLocalDateTime().format(DT_FMT));
                }
            }
            for (DialogColumnItem col : columns) {
                if (col.dictType() != null && !col.dictType().isBlank()) {
                    Object raw = row.get(col.fieldName());
                    if (raw != null) {
                        SysDictDataEntity d = dictMaps.getOrDefault(col.dictType(), Map.of()).get(String.valueOf(raw));
                        if (d != null) {
                            row.put(col.fieldName() + "__label", d.getDictLabel());
                            row.put(col.fieldName() + "__tagType", d.getTagType() == null ? "" : d.getTagType());
                        }
                    }
                }
            }
        }
    }

    private CmptDialogEntity requireActiveDialog(String dialogCode) {
        CmptDialogEntity entity = dialogMapper.selectOne(
                new LambdaQueryWrapper<CmptDialogEntity>().eq(CmptDialogEntity::getDialogCode, dialogCode.trim()).last("LIMIT 1")
        );
        if (entity == null) {
            throw new BusinessException(404, "选择弹窗不存在：" + dialogCode);
        }
        if (Boolean.TRUE.equals(entity.getDisabled())) {
            throw new BusinessException(400, "选择弹窗已停用：" + dialogCode);
        }
        return entity;
    }

    private CmptResourceEntity requireResource(String resId) {
        CmptResourceEntity res = resourceMapper.selectById(resId);
        if (res == null) {
            throw new BusinessException(404, "关联的数据资源不存在");
        }
        return res;
    }

    private void checkCodeUnique(String code, String excludeId) {
        LambdaQueryWrapper<CmptDialogEntity> qw = new LambdaQueryWrapper<CmptDialogEntity>()
                .eq(CmptDialogEntity::getDialogCode, code);
        if (excludeId != null) {
            qw.ne(CmptDialogEntity::getId, excludeId);
        }
        Long dup = dialogMapper.selectCount(qw);
        if (dup != null && dup > 0) {
            throw new BusinessException(400, "弹窗标识已存在：" + code);
        }
    }

    private DialogFullConfig toFullConfig(CmptDialogEntity e) {
        return new DialogFullConfig(
                e.getId(),
                e.getDialogCode(),
                e.getDialogName(),
                e.getResId(),
                e.getSelectionMode() == null ? "SINGLE" : e.getSelectionMode(),
                e.getValueField() == null ? "id" : e.getValueField(),
                e.getLabelField() == null ? "name" : e.getLabelField(),
                readJson(e.getReturnFields(), new TypeReference<>() {}),
                readJson(e.getDisplayColumns(), new TypeReference<>() {}),
                readJson(e.getSearchFields(), new TypeReference<>() {}),
                e.getDialogWidth() == null ? "860px" : e.getDialogWidth(),
                e.getPageSize() == null ? 10 : e.getPageSize(),
                Boolean.TRUE.equals(e.getDisabled()),
                e.getRemark() == null ? "" : e.getRemark()
        );
    }

    private <T> List<T> readJson(String raw, TypeReference<List<T>> typeRef) {
        if (raw == null || raw.isBlank()) return List.of();
        try {
            return objectMapper.readValue(raw, typeRef);
        } catch (Exception e) {
            log.warn("解析选择弹窗配置 JSON 失败：raw={}, err={}", raw, e.getMessage());
            return List.of();
        }
    }

    private String writeJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            throw new IllegalStateException("序列化选择弹窗配置 JSON 失败", e);
        }
    }
}
