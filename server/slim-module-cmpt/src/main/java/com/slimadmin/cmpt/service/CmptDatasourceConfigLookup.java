package com.slimadmin.cmpt.service;

import com.slimadmin.cmpt.domain.CmptDatasourceEntity;
import com.slimadmin.cmpt.mapper.CmptDatasourceMapper;
import com.slimadmin.system.service.DynamicDataSourceManager.DatasourceConfig;
import com.slimadmin.system.service.DynamicDataSourceManager.DatasourceConfigLookup;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 动态数据源配置查询桥接器（实现 system 底座的 DatasourceConfigLookup SPI，避免 system 反向依赖 cmpt）
 */
@Component
@RequiredArgsConstructor
public class CmptDatasourceConfigLookup implements DatasourceConfigLookup {

    private final CmptDatasourceMapper datasourceMapper;

    @Override
    public DatasourceConfig findById(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        CmptDatasourceEntity entity = datasourceMapper.selectById(id.trim());
        if (entity == null) {
            return null;
        }
        return new DatasourceConfig(
                entity.getId(),
                entity.getDsCode(),
                entity.getDsName(),
                entity.getDbType(),
                entity.getJdbcUrl(),
                entity.getSchemaName(),
                entity.getUsername(),
                entity.getPassword(),
                entity.getIsDefault(),
                entity.getDisabled()
        );
    }
}
