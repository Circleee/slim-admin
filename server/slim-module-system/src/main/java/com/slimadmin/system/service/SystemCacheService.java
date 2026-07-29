package com.slimadmin.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.slimadmin.system.domain.SysConfigEntity;
import com.slimadmin.system.domain.SysDictDataEntity;
import com.slimadmin.system.domain.SysDictTypeEntity;
import com.slimadmin.system.mapper.SysConfigMapper;
import com.slimadmin.system.mapper.SysDictDataMapper;
import com.slimadmin.system.mapper.SysDictTypeMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 进程内字典（支持静态字典 + 引用物理表动态字典）与系统参数缓存服务
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SystemCacheService {

    private final SysDictTypeMapper dictTypeMapper;
    private final SysDictDataMapper dictDataMapper;
    private final SysConfigMapper configMapper;
    private final DynamicDataSourceManager dsManager;

    private final Map<String, List<SysDictDataEntity>> dictCache = new ConcurrentHashMap<>();
    private final Map<String, String> configCache = new ConcurrentHashMap<>();

    public List<SysDictDataEntity> getDictData(String dictType) {
        if (dictType == null || dictType.isBlank()) {
            return List.of();
        }
        String key = dictType.trim();
        SysDictTypeEntity typeMeta = dictTypeMapper.selectOne(
                new LambdaQueryWrapper<SysDictTypeEntity>()
                        .eq(SysDictTypeEntity::getDictType, key)
                        .last("LIMIT 1")
        );
        if (typeMeta != null && Boolean.TRUE.equals(typeMeta.getDisabled())) {
            return List.of();
        }
        if (typeMeta != null && "TABLE".equalsIgnoreCase(typeMeta.getSourceType())) {
            return queryTableDictData(typeMeta);
        }
        return dictCache.computeIfAbsent(key, k ->
                dictDataMapper.selectList(
                        new LambdaQueryWrapper<SysDictDataEntity>()
                                .eq(SysDictDataEntity::getDictType, k)
                                .eq(SysDictDataEntity::getDisabled, false)
                                .orderByAsc(SysDictDataEntity::getSortNo)
                )
        );
    }

    /**
     * 安全执行动态表字典查询（严格标识符白名单校验，无自由 SQL 拼接）
     */
    public List<SysDictDataEntity> queryTableDictData(SysDictTypeEntity typeMeta) {
        if (typeMeta == null
                || typeMeta.getTableName() == null || typeMeta.getTableName().isBlank()
                || typeMeta.getValueCol() == null || typeMeta.getValueCol().isBlank()
                || typeMeta.getLabelCol() == null || typeMeta.getLabelCol().isBlank()) {
            return List.of();
        }
        try {
            DynamicDataSourceManager.DsMeta ds = dsManager.resolve(typeMeta.getDsId());
            String dbType = ds.dbType();
            String qualifiedTable = dsManager.quoteQualifiedTable(dbType, ds.schemaName(), typeMeta.getTableName());
            String valCol = dsManager.quoteIdent(dbType, typeMeta.getValueCol());
            String lblCol = dsManager.quoteIdent(dbType, typeMeta.getLabelCol());
            boolean useTreeParent = Boolean.TRUE.equals(typeMeta.getIsTree())
                    && typeMeta.getParentCol() != null && !typeMeta.getParentCol().isBlank();

            StringBuilder sql = new StringBuilder();
            sql.append("SELECT ").append(valCol).append(" AS dict_val, ")
                    .append(lblCol).append(" AS dict_lbl");
            if (useTreeParent) {
                sql.append(", ").append(dsManager.quoteIdent(dbType, typeMeta.getParentCol())).append(" AS dict_pid");
            }
            sql.append(" FROM ").append(qualifiedTable);

            if (Boolean.TRUE.equals(typeMeta.getFilterDeleted())) {
                Set<String> cols = inspectTableColumns(ds, typeMeta.getTableName());
                List<String> conds = new ArrayList<>();
                if (cols.contains("deleted")) {
                    conds.add(dsManager.quoteIdent(dbType, "deleted") + " = 0");
                }
                if (cols.contains("disabled")) {
                    conds.add(dsManager.quoteIdent(dbType, "disabled") + " = FALSE");
                }
                if (!conds.isEmpty()) {
                    sql.append(" WHERE ").append(String.join(" AND ", conds));
                }
            }

            if (typeMeta.getSortCol() != null && !typeMeta.getSortCol().isBlank()) {
                sql.append(" ORDER BY ").append(dsManager.quoteIdent(dbType, typeMeta.getSortCol())).append(" ASC");
            } else {
                sql.append(" ORDER BY ").append(valCol).append(" ASC");
            }
            sql.append(" LIMIT 500");

            List<Map<String, Object>> rows = ds.jdbcTemplate().queryForList(sql.toString(), new MapSqlParameterSource());
            List<SysDictDataEntity> out = new ArrayList<>(rows.size());
            int idx = 1;
            for (Map<String, Object> row : rows) {
                Object v = row.get("dict_val");
                Object l = row.get("dict_lbl");
                if (v == null) continue;
                String valStr = String.valueOf(v);
                Object pidObj = useTreeParent ? row.get("dict_pid") : null;
                String pidStr = (pidObj == null || String.valueOf(pidObj).isBlank()) ? "0" : String.valueOf(pidObj);
                SysDictDataEntity item = new SysDictDataEntity();
                item.setId(useTreeParent ? valStr : (typeMeta.getId() + "_" + idx));
                item.setDictType(typeMeta.getDictType());
                item.setParentId(pidStr);
                item.setDictValue(valStr);
                item.setDictLabel(l == null ? valStr : String.valueOf(l));
                item.setTagType("primary");
                item.setSortNo(idx++);
                item.setIsDefault(false);
                item.setDisabled(false);
                item.setRemark("来自数据表 " + typeMeta.getTableName());
                out.add(item);
            }
            return out;
        } catch (Exception e) {
            log.warn("加载动态表字典失败: dictType={}, err={}", typeMeta.getDictType(), e.getMessage());
            return List.of();
        }
    }

    public Set<String> inspectTableColumns(DynamicDataSourceManager.DsMeta meta, String tableName) {
        Set<String> cols = new LinkedHashSet<>();
        try (Connection conn = meta.dataSource().getConnection()) {
            DatabaseMetaData dbMeta = conn.getMetaData();
            String catalog = "MYSQL".equalsIgnoreCase(meta.dbType()) ? conn.getCatalog() : null;
            String schema = "MYSQL".equalsIgnoreCase(meta.dbType()) ? null : (meta.schemaName().isBlank() ? null : meta.schemaName());
            String pureTable = tableName.trim();
            if (pureTable.contains(".")) {
                String[] parts = pureTable.split("\\.");
                schema = parts[0];
                pureTable = parts[1];
            }
            try (ResultSet rs = dbMeta.getColumns(catalog, schema, pureTable, "%")) {
                while (rs.next()) {
                    String name = rs.getString("COLUMN_NAME");
                    if (name != null) cols.add(name.toLowerCase(Locale.ROOT));
                }
            }
        } catch (Exception ignored) {
        }
        return cols;
    }

    public String getConfigValue(String configKey, String defaultValue) {
        if (configKey == null || configKey.isBlank()) {
            return defaultValue;
        }
        String cached = configCache.get(configKey.trim());
        if (cached != null) {
            return cached;
        }
        SysConfigEntity entity = configMapper.selectOne(
                new LambdaQueryWrapper<SysConfigEntity>()
                        .eq(SysConfigEntity::getConfigKey, configKey.trim())
                        .last("LIMIT 1")
        );
        if (entity == null || entity.getConfigValue() == null) {
            return defaultValue;
        }
        configCache.put(configKey.trim(), entity.getConfigValue());
        return entity.getConfigValue();
    }

    public void evictDict(String dictType) {
        if (dictType == null || dictType.isBlank()) {
            dictCache.clear();
        } else {
            dictCache.remove(dictType.trim());
        }
    }

    public void evictConfig(String configKey) {
        if (configKey == null || configKey.isBlank()) {
            configCache.clear();
        } else {
            configCache.remove(configKey.trim());
        }
    }

    public void reloadDictCache() {
        dictCache.clear();
        List<SysDictDataEntity> all = dictDataMapper.selectList(
                new LambdaQueryWrapper<SysDictDataEntity>()
                        .eq(SysDictDataEntity::getDisabled, false)
                        .orderByAsc(SysDictDataEntity::getSortNo)
        );
        Map<String, List<SysDictDataEntity>> grouped = new LinkedHashMap<>();
        for (SysDictDataEntity item : all) {
            grouped.computeIfAbsent(item.getDictType(), k -> new ArrayList<>()).add(item);
        }
        dictCache.putAll(grouped);
    }

    public void reloadConfigCache() {
        configCache.clear();
        List<SysConfigEntity> all = configMapper.selectList(null);
        for (SysConfigEntity cfg : all) {
            if (cfg.getConfigKey() != null && cfg.getConfigValue() != null) {
                configCache.put(cfg.getConfigKey(), cfg.getConfigValue());
            }
        }
    }
}
