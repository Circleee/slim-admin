package com.slimadmin.cmpt.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.cmpt.domain.CmptDatasourceEntity;
import com.slimadmin.cmpt.domain.CmptDialogEntity;
import com.slimadmin.cmpt.domain.CmptLstabEntity;
import com.slimadmin.cmpt.domain.CmptResourceEntity;
import com.slimadmin.cmpt.domain.CmptResourceFieldEntity;
import com.slimadmin.cmpt.mapper.CmptDatasourceMapper;
import com.slimadmin.cmpt.mapper.CmptDialogMapper;
import com.slimadmin.cmpt.mapper.CmptLstabMapper;
import com.slimadmin.cmpt.mapper.CmptResourceFieldMapper;
import com.slimadmin.cmpt.mapper.CmptResourceMapper;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.system.service.DynamicDataSourceManager;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 数据资源管理核心服务（物理表引用、字段增量同步、只读 SQL 脚本验证与预览）
 */
@Service
@RequiredArgsConstructor
public class CmptResourceService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final CmptResourceMapper resourceMapper;
    private final CmptResourceFieldMapper fieldMapper;
    private final CmptDatasourceMapper datasourceMapper;
    private final CmptLstabMapper lstabMapper;
    private final CmptDialogMapper dialogMapper;
    private final SysUserMapper userMapper;
    private final DynamicDataSourceManager dsManager;

    public record ResourceRecord(
            String id,
            String resCode,
            String resName,
            String resType,
            String dsId,
            String dsName,
            String tableName,
            boolean isView,
            String sqlText,
            String pkField,
            long fieldCount,
            String remark,
            String createTime
    ) {}

    public record ResourceFieldRecord(
            String id,
            String resId,
            String fieldName,
            String fieldLabel,
            String dataType,
            String jdbcType,
            int fieldLength,
            boolean isPk,
            String defaultOp,
            int sortNo
    ) {
        public static ResourceFieldRecord from(CmptResourceFieldEntity e) {
            return new ResourceFieldRecord(
                    e.getId(),
                    e.getResId(),
                    e.getFieldName(),
                    e.getFieldLabel() == null ? e.getFieldName() : e.getFieldLabel(),
                    e.getDataType() == null ? "STRING" : e.getDataType(),
                    e.getJdbcType() == null ? "" : e.getJdbcType(),
                    e.getFieldLength() == null ? 0 : e.getFieldLength(),
                    Boolean.TRUE.equals(e.getIsPk()),
                    e.getDefaultOp() == null ? "EQ" : e.getDefaultOp(),
                    e.getSortNo() == null ? 0 : e.getSortNo()
            );
        }
    }

    public record ResourceDetail(ResourceRecord resource, List<ResourceFieldRecord> fields) {}

    public record DbTableItem(String tableName, String tableType, String remarks, boolean imported) {}

    public record ImportTableRequest(
            String dsId,
            @NotBlank(message = "物理表名不能为空") String tableName,
            String resCode,
            String resName,
            Boolean isView,
            String remark
    ) {}

    public record SqlResourceSaveRequest(
            String id,
            @NotBlank(message = "资源编码不能为空") String resCode,
            @NotBlank(message = "资源名称不能为空") String resName,
            String dsId,
            @NotBlank(message = "SQL 脚本不能为空") String sqlText,
            String pkField,
            String remark,
            List<ResourceFieldSaveItem> fields
    ) {}

    public record ResourceUpdateRequest(
            @NotBlank(message = "资源 ID 不能为空") String id,
            @NotBlank(message = "资源编码不能为空") String resCode,
            @NotBlank(message = "资源名称不能为空") String resName,
            String dsId,
            String sqlText,
            String pkField,
            String remark
    ) {}

    public record ResourceFieldSaveItem(
            String id,
            @NotBlank(message = "字段名不能为空") String fieldName,
            String fieldLabel,
            String dataType,
            String jdbcType,
            Integer fieldLength,
            Boolean isPk,
            String defaultOp,
            Integer sortNo
    ) {}

    public record SqlTestRequest(
            String dsId,
            @NotBlank(message = "SQL 语句不能为空") String sqlText,
            Map<String, Object> extraParams
    ) {}

    public record SqlTestResult(
            List<ResourceFieldRecord> columns,
            List<Map<String, Object>> rows,
            long costMs
    ) {}

    public record SyncDiffPreview(
            List<ResourceFieldRecord> added,
            List<ResourceFieldRecord> updated,
            List<ResourceFieldRecord> removed
    ) {}

    public PageResult<ResourceRecord> page(String resType, String dsId, String resName, String resCode, long pageNum, long pageSize) {
        LambdaQueryWrapper<CmptResourceEntity> qw = new LambdaQueryWrapper<CmptResourceEntity>()
                .eq(resType != null && !resType.isBlank(), CmptResourceEntity::getResType, resType == null ? null : resType.trim().toUpperCase(Locale.ROOT))
                .eq(dsId != null && !dsId.isBlank(), CmptResourceEntity::getDsId, dsId == null ? null : dsId.trim())
                .like(resName != null && !resName.isBlank(), CmptResourceEntity::getResName, resName == null ? null : resName.trim())
                .like(resCode != null && !resCode.isBlank(), CmptResourceEntity::getResCode, resCode == null ? null : resCode.trim())
                .orderByDesc(CmptResourceEntity::getCreateTime);
        Page<CmptResourceEntity> res = resourceMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        return PageResult.of(res.getTotal(), res.getCurrent(), res.getSize(), toRecords(res.getRecords()));
    }

    public List<ResourceRecord> options(String resType) {
        List<CmptResourceEntity> list = resourceMapper.selectList(
                new LambdaQueryWrapper<CmptResourceEntity>()
                        .eq(resType != null && !resType.isBlank(), CmptResourceEntity::getResType, resType == null ? null : resType.trim().toUpperCase(Locale.ROOT))
                        .orderByAsc(CmptResourceEntity::getResType)
                        .orderByDesc(CmptResourceEntity::getCreateTime)
        );
        return toRecords(list);
    }

    public ResourceDetail detail(String id) {
        CmptResourceEntity entity = resourceMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException("数据资源不存在");
        }
        return new ResourceDetail(toRecords(List.of(entity)).get(0), loadFields(id));
    }

    public List<DbTableItem> listDbTables(String dsId, String keyword, boolean includeViews) {
        DynamicDataSourceManager.DsMeta meta = dsManager.resolve(dsId);
        Set<String> imported = resourceMapper.selectList(
                        new LambdaQueryWrapper<CmptResourceEntity>()
                                .eq(CmptResourceEntity::getDsId, meta.dsId())
                                .eq(CmptResourceEntity::getResType, "TABLE")
                ).stream()
                .map(CmptResourceEntity::getTableName)
                .filter(Objects::nonNull)
                .map(s -> s.toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());

        List<DbTableItem> items = new ArrayList<>();
        String[] types = includeViews ? new String[]{"TABLE", "VIEW"} : new String[]{"TABLE"};
        String kw = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);

        try (Connection conn = meta.dataSource().getConnection()) {
            DatabaseMetaData dbMeta = conn.getMetaData();
            String catalog = "MYSQL".equalsIgnoreCase(meta.dbType()) ? conn.getCatalog() : null;
            String schema = "MYSQL".equalsIgnoreCase(meta.dbType()) ? null : (meta.schemaName().isBlank() ? null : meta.schemaName());
            try (ResultSet rs = dbMeta.getTables(catalog, schema, "%", types)) {
                while (rs.next()) {
                    String name = rs.getString("TABLE_NAME");
                    String type = rs.getString("TABLE_TYPE");
                    String remarks = rs.getString("REMARKS");
                    if (name == null || name.isBlank()) continue;
                    if (!kw.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(kw)
                            && (remarks == null || !remarks.toLowerCase(Locale.ROOT).contains(kw))) {
                        continue;
                    }
                    items.add(new DbTableItem(
                            name,
                            type == null ? "TABLE" : type,
                            remarks == null ? "" : remarks,
                            imported.contains(name.toLowerCase(Locale.ROOT))
                    ));
                }
            }
        } catch (SQLException e) {
            throw new BusinessException("读取物理表列表失败：" + e.getMessage());
        }
        items.sort(Comparator.comparing(DbTableItem::tableName));
        return items;
    }

    @Transactional(rollbackFor = Exception.class)
    public ResourceDetail importTable(ImportTableRequest req) {
        DynamicDataSourceManager.DsMeta meta = dsManager.resolve(req.dsId());
        String tableName = dsManager.validateTableName(req.tableName());
        String resCode = (req.resCode() == null || req.resCode().isBlank())
                ? ("table:" + (DynamicDataSourceManager.DEFAULT_DS_ID.equals(meta.dsId()) ? "" : meta.dsId() + ":") + tableName)
                : req.resCode().trim();
        checkResCodeUnique(resCode, null);

        List<ResourceFieldRecord> physicalFields = inspectPhysicalColumns(meta, tableName);
        if (physicalFields.isEmpty()) {
            throw new BusinessException("未在目标数据源读取到表字段：" + tableName);
        }
        String pkField = physicalFields.stream()
                .filter(ResourceFieldRecord::isPk)
                .map(ResourceFieldRecord::fieldName)
                .findFirst()
                .orElse(physicalFields.get(0).fieldName());

        CmptResourceEntity res = new CmptResourceEntity();
        res.setResCode(resCode);
        res.setResName((req.resName() == null || req.resName().isBlank()) ? tableName : req.resName().trim());
        res.setResType("TABLE");
        res.setDsId(meta.dsId());
        res.setTableName(tableName);
        res.setIsView(Boolean.TRUE.equals(req.isView()));
        res.setSqlText("");
        res.setPkField(pkField);
        res.setRemark(req.remark() == null ? "" : req.remark().trim());
        resourceMapper.insert(res);

        for (ResourceFieldRecord pf : physicalFields) {
            CmptResourceFieldEntity f = new CmptResourceFieldEntity();
            f.setResId(res.getId());
            f.setFieldName(pf.fieldName());
            f.setFieldLabel(pf.fieldLabel());
            f.setDataType(pf.dataType());
            f.setJdbcType(pf.jdbcType());
            f.setFieldLength(pf.fieldLength());
            f.setIsPk(pf.isPk());
            f.setDefaultOp(pf.defaultOp());
            f.setSortNo(pf.sortNo());
            fieldMapper.insert(f);
        }
        return new ResourceDetail(toRecords(List.of(res)).get(0), loadFields(res.getId()));
    }

    @Transactional(rollbackFor = Exception.class)
    public ResourceDetail saveSql(SqlResourceSaveRequest req) {
        DynamicDataSourceManager.DsMeta meta = dsManager.resolve(req.dsId());
        String cleanSql = dsManager.validateReadOnlySql(req.sqlText());
        String resCode = req.resCode().trim();

        CmptResourceEntity res;
        boolean isUpdate = req.id() != null && !req.id().isBlank();
        if (isUpdate) {
            res = resourceMapper.selectById(req.id().trim());
            if (res == null) {
                throw new BusinessException("SQL 资源不存在");
            }
            checkResCodeUnique(resCode, res.getId());
        } else {
            checkResCodeUnique(resCode, null);
            res = new CmptResourceEntity();
            res.setResType("SQL");
        }
        res.setResCode(resCode);
        res.setResName(req.resName().trim());
        res.setDsId(meta.dsId());
        res.setTableName("");
        res.setIsView(false);
        res.setSqlText(cleanSql);
        res.setPkField((req.pkField() == null || req.pkField().isBlank()) ? "id" : req.pkField().trim());
        res.setRemark(req.remark() == null ? "" : req.remark().trim());

        if (isUpdate) {
            resourceMapper.updateById(res);
        } else {
            resourceMapper.insert(res);
        }

        if (req.fields() != null && !req.fields().isEmpty()) {
            replaceFields(res.getId(), req.fields());
        } else if (!isUpdate) {
            try {
                SqlTestResult probed = executeSqlTest(meta, cleanSql, Map.of());
                List<ResourceFieldSaveItem> derived = probed.columns().stream().map(c ->
                        new ResourceFieldSaveItem(null, c.fieldName(), c.fieldLabel(), c.dataType(), c.jdbcType(),
                                c.fieldLength(), c.fieldName().equalsIgnoreCase(res.getPkField()), c.defaultOp(), c.sortNo())
                ).toList();
                replaceFields(res.getId(), derived);
            } catch (Exception ignored) {
                // 允许先保存脚本后续手动测试同步字段
            }
        }
        return new ResourceDetail(toRecords(List.of(res)).get(0), loadFields(res.getId()));
    }

    @Transactional(rollbackFor = Exception.class)
    public ResourceRecord update(ResourceUpdateRequest req) {
        CmptResourceEntity existed = resourceMapper.selectById(req.id().trim());
        if (existed == null) {
            throw new BusinessException("数据资源不存在");
        }
        checkResCodeUnique(req.resCode().trim(), existed.getId());
        existed.setResCode(req.resCode().trim());
        existed.setResName(req.resName().trim());
        if (req.dsId() != null && !req.dsId().isBlank()) {
            existed.setDsId(req.dsId().trim());
        }
        if ("SQL".equalsIgnoreCase(existed.getResType()) && req.sqlText() != null) {
            existed.setSqlText(dsManager.validateReadOnlySql(req.sqlText()));
        }
        if (req.pkField() != null && !req.pkField().isBlank()) {
            existed.setPkField(req.pkField().trim());
        }
        existed.setRemark(req.remark() == null ? "" : req.remark().trim());
        resourceMapper.updateById(existed);
        return toRecords(List.of(existed)).get(0);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        Long used = lstabMapper.selectCount(new LambdaQueryWrapper<CmptLstabEntity>()
                .eq(CmptLstabEntity::getResId, id));
        if (used != null && used > 0) {
            throw new BusinessException("该资源已被 " + used + " 个列表模型使用，请先解除绑定");
        }
        Long dialogUsed = dialogMapper.selectCount(new LambdaQueryWrapper<CmptDialogEntity>()
                .eq(CmptDialogEntity::getResId, id));
        if (dialogUsed != null && dialogUsed > 0) {
            throw new BusinessException("该资源已被 " + dialogUsed + " 个选择弹窗使用，请先解除绑定");
        }
        resourceMapper.deleteById(id);
        fieldMapper.delete(new LambdaQueryWrapper<CmptResourceFieldEntity>().eq(CmptResourceFieldEntity::getResId, id));
    }

    public List<ResourceFieldRecord> getFields(String id) {
        return loadFields(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public List<ResourceFieldRecord> saveFields(String id, List<ResourceFieldSaveItem> items) {
        CmptResourceEntity res = resourceMapper.selectById(id);
        if (res == null) {
            throw new BusinessException("数据资源不存在");
        }
        replaceFields(id, items);
        items.stream().filter(i -> Boolean.TRUE.equals(i.isPk())).findFirst().ifPresent(pk -> {
            res.setPkField(pk.fieldName().trim());
            resourceMapper.updateById(res);
        });
        return loadFields(id);
    }

    public SyncDiffPreview syncPreview(String id) {
        CmptResourceEntity res = resourceMapper.selectById(id);
        if (res == null || !"TABLE".equalsIgnoreCase(res.getResType())) {
            throw new BusinessException("仅物理表资源支持字段结构同步");
        }
        DynamicDataSourceManager.DsMeta meta = dsManager.resolve(res.getDsId());
        List<ResourceFieldRecord> physical = inspectPhysicalColumns(meta, res.getTableName());
        List<ResourceFieldRecord> existing = loadFields(id);
        Map<String, ResourceFieldRecord> existingMap = existing.stream()
                .collect(Collectors.toMap(f -> f.fieldName().toLowerCase(Locale.ROOT), f -> f, (a, b) -> a));
        Map<String, ResourceFieldRecord> physicalMap = physical.stream()
                .collect(Collectors.toMap(f -> f.fieldName().toLowerCase(Locale.ROOT), f -> f, (a, b) -> a));

        List<ResourceFieldRecord> added = new ArrayList<>();
        List<ResourceFieldRecord> updated = new ArrayList<>();
        List<ResourceFieldRecord> removed = new ArrayList<>();

        for (ResourceFieldRecord pf : physical) {
            ResourceFieldRecord ex = existingMap.get(pf.fieldName().toLowerCase(Locale.ROOT));
            if (ex == null) {
                added.add(pf);
            } else if (!Objects.equals(ex.dataType(), pf.dataType())
                    || !Objects.equals(ex.jdbcType(), pf.jdbcType())
                    || ex.fieldLength() != pf.fieldLength()
                    || ex.isPk() != pf.isPk()) {
                updated.add(pf);
            }
        }
        for (ResourceFieldRecord ex : existing) {
            if (!physicalMap.containsKey(ex.fieldName().toLowerCase(Locale.ROOT))) {
                removed.add(ex);
            }
        }
        return new SyncDiffPreview(added, updated, removed);
    }

    @Transactional(rollbackFor = Exception.class)
    public List<ResourceFieldRecord> syncFields(String id, boolean removeMissing) {
        CmptResourceEntity res = resourceMapper.selectById(id);
        if (res == null || !"TABLE".equalsIgnoreCase(res.getResType())) {
            throw new BusinessException("仅物理表资源支持字段结构同步");
        }
        DynamicDataSourceManager.DsMeta meta = dsManager.resolve(res.getDsId());
        List<ResourceFieldRecord> physical = inspectPhysicalColumns(meta, res.getTableName());
        List<CmptResourceFieldEntity> existing = fieldMapper.selectList(
                new LambdaQueryWrapper<CmptResourceFieldEntity>().eq(CmptResourceFieldEntity::getResId, id)
        );
        Map<String, CmptResourceFieldEntity> existingMap = existing.stream()
                .collect(Collectors.toMap(f -> f.getFieldName().toLowerCase(Locale.ROOT), f -> f, (a, b) -> a));
        Set<String> physicalKeys = new HashSet<>();

        int maxSort = existing.stream().mapToInt(f -> f.getSortNo() == null ? 0 : f.getSortNo()).max().orElse(0);
        for (ResourceFieldRecord pf : physical) {
            String key = pf.fieldName().toLowerCase(Locale.ROOT);
            physicalKeys.add(key);
            CmptResourceFieldEntity ex = existingMap.get(key);
            if (ex == null) {
                CmptResourceFieldEntity nf = new CmptResourceFieldEntity();
                nf.setResId(id);
                nf.setFieldName(pf.fieldName());
                nf.setFieldLabel(pf.fieldLabel());
                nf.setDataType(pf.dataType());
                nf.setJdbcType(pf.jdbcType());
                nf.setFieldLength(pf.fieldLength());
                nf.setIsPk(pf.isPk());
                nf.setDefaultOp(pf.defaultOp());
                nf.setSortNo(++maxSort);
                fieldMapper.insert(nf);
            } else {
                ex.setDataType(pf.dataType());
                ex.setJdbcType(pf.jdbcType());
                ex.setFieldLength(pf.fieldLength());
                ex.setIsPk(pf.isPk());
                if (ex.getFieldLabel() == null || ex.getFieldLabel().isBlank() || ex.getFieldLabel().equals(ex.getFieldName())) {
                    ex.setFieldLabel(pf.fieldLabel());
                }
                fieldMapper.updateById(ex);
            }
        }
        if (removeMissing) {
            for (CmptResourceFieldEntity ex : existing) {
                if (!physicalKeys.contains(ex.getFieldName().toLowerCase(Locale.ROOT))) {
                    fieldMapper.deleteById(ex.getId());
                }
            }
        }
        return loadFields(id);
    }

    public SqlTestResult testSql(SqlTestRequest req) {
        DynamicDataSourceManager.DsMeta meta = dsManager.resolve(req.dsId());
        String cleanSql = dsManager.validateReadOnlySql(req.sqlText());
        return executeSqlTest(meta, cleanSql, req.extraParams());
    }

    public Map<String, Object> buildCurrentUserContext(Map<String, Object> extraParams) {
        Map<String, Object> ctx = new HashMap<>();
        if (StpUtil.isLogin()) {
            String userId = StpUtil.getLoginIdAsString();
            SysUserEntity user = userMapper.selectById(userId);
            if (user != null) {
                ctx.put("user.id", user.getId());
                ctx.put("user.username", user.getUsername());
                ctx.put("user.realName", user.getRealName());
                ctx.put("user.orgId", user.getOrgId());
                ctx.put("user.orgCode", user.getOrgCode());
                ctx.put("user.orgName", user.getOrgName());
            }
        }
        if (extraParams != null) {
            extraParams.forEach((k, v) -> ctx.put("params." + k, v));
        }
        return ctx;
    }

    private SqlTestResult executeSqlTest(DynamicDataSourceManager.DsMeta meta, String cleanSql, Map<String, Object> extraParams) {
        long start = System.currentTimeMillis();
        Map<String, Object> ctx = buildCurrentUserContext(extraParams);
        DynamicDataSourceManager.BoundSql bound = dsManager.bindSqlTemplate(cleanSql, ctx);
        String wrapped = "SELECT * FROM (" + bound.sql() + ") _fast_preview LIMIT 10";

        List<ResourceFieldRecord> columns = new ArrayList<>();
        List<Map<String, Object>> rows = new ArrayList<>();
        try {
            meta.jdbcTemplate().query(wrapped, bound.params(), rs -> {
                ResultSetMetaData rmd = rs.getMetaData();
                int colCount = rmd.getColumnCount();
                if (columns.isEmpty()) {
                    for (int i = 1; i <= colCount; i++) {
                        String label = rmd.getColumnLabel(i);
                        if (label == null || label.isBlank()) {
                            label = rmd.getColumnName(i);
                        }
                        String typeName = rmd.getColumnTypeName(i);
                        int jdbcType = rmd.getColumnType(i);
                        String dataType = dsManager.mapJdbcToDataType(jdbcType, typeName);
                        String defaultOp = "STRING".equals(dataType) ? "LIKE" : ("DATE".equals(dataType) || "DATETIME".equals(dataType) ? "BETWEEN" : "EQ");
                        columns.add(new ResourceFieldRecord(
                                null, null, label, label, dataType, typeName == null ? "" : typeName,
                                Math.max(0, rmd.getPrecision(i)), "id".equalsIgnoreCase(label), defaultOp, i
                        ));
                    }
                }
                Map<String, Object> row = new LinkedHashMap<>();
                for (int i = 1; i <= colCount; i++) {
                    String label = rmd.getColumnLabel(i);
                    if (label == null || label.isBlank()) label = rmd.getColumnName(i);
                    Object val = rs.getObject(i);
                    row.put(label, val instanceof Timestamp ts ? ts.toLocalDateTime().format(DT_FMT) : val);
                }
                rows.add(row);
            });
        } catch (Exception e) {
            throw new BusinessException("SQL 执行失败：" + (e.getCause() != null ? e.getCause().getMessage() : e.getMessage()));
        }
        return new SqlTestResult(columns, rows, System.currentTimeMillis() - start);
    }

    private List<ResourceFieldRecord> inspectPhysicalColumns(DynamicDataSourceManager.DsMeta meta, String tableName) {
        List<ResourceFieldRecord> result = new ArrayList<>();
        try (Connection conn = meta.dataSource().getConnection()) {
            DatabaseMetaData dbMeta = conn.getMetaData();
            String catalog = "MYSQL".equalsIgnoreCase(meta.dbType()) ? conn.getCatalog() : null;
            String schema = "MYSQL".equalsIgnoreCase(meta.dbType()) ? null : (meta.schemaName().isBlank() ? null : meta.schemaName());
            String pureTable = tableName;
            if (tableName.contains(".")) {
                String[] parts = tableName.split("\\.");
                schema = parts[0];
                pureTable = parts[1];
            }
            Set<String> pks = new HashSet<>();
            try (ResultSet pkRs = dbMeta.getPrimaryKeys(catalog, schema, pureTable)) {
                while (pkRs.next()) {
                    String pkCol = pkRs.getString("COLUMN_NAME");
                    if (pkCol != null) pks.add(pkCol.toLowerCase(Locale.ROOT));
                }
            }
            int idx = 1;
            try (ResultSet colRs = dbMeta.getColumns(catalog, schema, pureTable, "%")) {
                while (colRs.next()) {
                    String colName = colRs.getString("COLUMN_NAME");
                    String remarks = colRs.getString("REMARKS");
                    int jdbcType = colRs.getInt("DATA_TYPE");
                    String typeName = colRs.getString("TYPE_NAME");
                    int colSize = colRs.getInt("COLUMN_SIZE");
                    String dataType = dsManager.mapJdbcToDataType(jdbcType, typeName);
                    boolean isPk = pks.contains(colName.toLowerCase(Locale.ROOT));
                    String defaultOp = "STRING".equals(dataType) ? "LIKE" : ("DATE".equals(dataType) || "DATETIME".equals(dataType) ? "BETWEEN" : "EQ");
                    result.add(new ResourceFieldRecord(
                            null, null, colName,
                            (remarks == null || remarks.isBlank()) ? colName : remarks.trim(),
                            dataType, typeName == null ? "" : typeName,
                            Math.max(0, colSize), isPk, defaultOp, idx++
                    ));
                }
            }
        } catch (SQLException e) {
            throw new BusinessException("读取物理表字段失败：" + e.getMessage());
        }
        return result;
    }

    private void replaceFields(String resId, List<ResourceFieldSaveItem> items) {
        fieldMapper.delete(new LambdaQueryWrapper<CmptResourceFieldEntity>().eq(CmptResourceFieldEntity::getResId, resId));
        int idx = 1;
        for (ResourceFieldSaveItem item : items) {
            CmptResourceFieldEntity e = new CmptResourceFieldEntity();
            e.setResId(resId);
            e.setFieldName(item.fieldName().trim());
            e.setFieldLabel((item.fieldLabel() == null || item.fieldLabel().isBlank()) ? item.fieldName().trim() : item.fieldLabel().trim());
            e.setDataType((item.dataType() == null || item.dataType().isBlank()) ? "STRING" : item.dataType().trim().toUpperCase(Locale.ROOT));
            e.setJdbcType(item.jdbcType() == null ? "" : item.jdbcType().trim());
            e.setFieldLength(item.fieldLength() == null ? 0 : item.fieldLength());
            e.setIsPk(Boolean.TRUE.equals(item.isPk()));
            e.setDefaultOp((item.defaultOp() == null || item.defaultOp().isBlank()) ? "EQ" : item.defaultOp().trim().toUpperCase(Locale.ROOT));
            e.setSortNo(item.sortNo() == null ? idx : item.sortNo());
            fieldMapper.insert(e);
            idx++;
        }
    }

    private List<ResourceFieldRecord> loadFields(String resId) {
        return fieldMapper.selectList(
                new LambdaQueryWrapper<CmptResourceFieldEntity>()
                        .eq(CmptResourceFieldEntity::getResId, resId)
                        .orderByAsc(CmptResourceFieldEntity::getSortNo)
                        .orderByAsc(CmptResourceFieldEntity::getId)
        ).stream().map(ResourceFieldRecord::from).toList();
    }

    private List<ResourceRecord> toRecords(List<CmptResourceEntity> list) {
        if (list.isEmpty()) return List.of();
        Map<String, String> dsNameMap = datasourceMapper.selectList(null).stream()
                .collect(Collectors.toMap(CmptDatasourceEntity::getId, CmptDatasourceEntity::getDsName, (a, b) -> a));
        List<String> ids = list.stream().map(CmptResourceEntity::getId).toList();
        Map<String, Long> countMap = fieldMapper.selectList(
                        new LambdaQueryWrapper<CmptResourceFieldEntity>().in(CmptResourceFieldEntity::getResId, ids)
                ).stream()
                .collect(Collectors.groupingBy(CmptResourceFieldEntity::getResId, Collectors.counting()));
        return list.stream().map(e -> new ResourceRecord(
                e.getId(),
                e.getResCode(),
                e.getResName(),
                e.getResType(),
                e.getDsId(),
                dsNameMap.getOrDefault(e.getDsId(), e.getDsId()),
                e.getTableName() == null ? "" : e.getTableName(),
                Boolean.TRUE.equals(e.getIsView()),
                e.getSqlText() == null ? "" : e.getSqlText(),
                e.getPkField() == null ? "id" : e.getPkField(),
                countMap.getOrDefault(e.getId(), 0L),
                e.getRemark() == null ? "" : e.getRemark(),
                e.getCreateTime() == null ? "" : e.getCreateTime().format(DT_FMT)
        )).toList();
    }

    private void checkResCodeUnique(String resCode, String excludeId) {
        LambdaQueryWrapper<CmptResourceEntity> qw = new LambdaQueryWrapper<CmptResourceEntity>()
                .eq(CmptResourceEntity::getResCode, resCode);
        if (excludeId != null) {
            qw.ne(CmptResourceEntity::getId, excludeId);
        }
        Long dup = resourceMapper.selectCount(qw);
        if (dup != null && dup > 0) {
            throw new BusinessException("资源编码已存在：" + resCode);
        }
    }
}
