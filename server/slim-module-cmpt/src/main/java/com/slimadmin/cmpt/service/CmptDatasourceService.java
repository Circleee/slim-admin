package com.slimadmin.cmpt.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.slimadmin.cmpt.domain.CmptDatasourceEntity;
import com.slimadmin.cmpt.domain.CmptResourceEntity;
import com.slimadmin.cmpt.mapper.CmptDatasourceMapper;
import com.slimadmin.cmpt.mapper.CmptResourceMapper;
import com.slimadmin.framework.crypto.SecretCryptoUtil;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.system.domain.SysDictTypeEntity;
import com.slimadmin.system.mapper.SysDictTypeMapper;
import com.slimadmin.system.service.DynamicDataSourceManager;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * 数据源配置管理服务（支持内置主库 + 多外部 PostgreSQL / MySQL 连接）
 */
@Service
@RequiredArgsConstructor
public class CmptDatasourceService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final CmptDatasourceMapper datasourceMapper;
    private final CmptResourceMapper resourceMapper;
    private final SysDictTypeMapper dictTypeMapper;
    private final DynamicDataSourceManager dsManager;

    public record DatasourceRecord(
            String id,
            String dsCode,
            String dsName,
            String dbType,
            String jdbcUrl,
            String schemaName,
            String username,
            boolean hasPassword,
            boolean isDefault,
            boolean disabled,
            String remark,
            String createTime
    ) {
        static DatasourceRecord from(CmptDatasourceEntity e) {
            return new DatasourceRecord(
                    e.getId(),
                    e.getDsCode(),
                    e.getDsName(),
                    e.getDbType(),
                    e.getJdbcUrl(),
                    e.getSchemaName() == null ? "" : e.getSchemaName(),
                    e.getUsername() == null ? "" : e.getUsername(),
                    e.getPassword() != null && !e.getPassword().isEmpty(),
                    Boolean.TRUE.equals(e.getIsDefault()),
                    Boolean.TRUE.equals(e.getDisabled()),
                    e.getRemark() == null ? "" : e.getRemark(),
                    e.getCreateTime() == null ? "" : e.getCreateTime().format(DT_FMT)
            );
        }
    }

    public record DatasourceOption(
            String id,
            String dsCode,
            String dsName,
            String dbType,
            String schemaName,
            boolean isDefault
    ) {}

    public record DatasourceSaveRequest(
            String id,
            @NotBlank(message = "数据源编码不能为空") String dsCode,
            @NotBlank(message = "数据源名称不能为空") String dsName,
            @NotBlank(message = "数据库类型不能为空") String dbType,
            @NotBlank(message = "连接地址不能为空") String jdbcUrl,
            String schemaName,
            String username,
            String password,
            Boolean disabled,
            String remark
    ) {}

    public record DatasourceTestRequest(
            String id,
            String dbType,
            String jdbcUrl,
            String username,
            String password
    ) {}

    public PageResult<DatasourceRecord> page(String dsName, String dbType, long pageNum, long pageSize) {
        LambdaQueryWrapper<CmptDatasourceEntity> qw = new LambdaQueryWrapper<CmptDatasourceEntity>()
                .like(dsName != null && !dsName.isBlank(), CmptDatasourceEntity::getDsName,
                        dsName == null ? null : dsName.trim())
                .eq(dbType != null && !dbType.isBlank(), CmptDatasourceEntity::getDbType,
                        dbType == null ? null : dbType.trim())
                .orderByDesc(CmptDatasourceEntity::getIsDefault)
                .orderByAsc(CmptDatasourceEntity::getCreateTime);
        Page<CmptDatasourceEntity> res = datasourceMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        List<DatasourceRecord> records = res.getRecords().stream().map(DatasourceRecord::from).toList();
        return PageResult.of(res.getTotal(), res.getCurrent(), res.getSize(), records);
    }

    public List<DatasourceOption> options() {
        List<CmptDatasourceEntity> list = datasourceMapper.selectList(
                new LambdaQueryWrapper<CmptDatasourceEntity>()
                        .eq(CmptDatasourceEntity::getDisabled, false)
                        .orderByDesc(CmptDatasourceEntity::getIsDefault)
                        .orderByAsc(CmptDatasourceEntity::getCreateTime)
        );
        return list.stream().map(e -> new DatasourceOption(
                e.getId(),
                e.getDsCode(),
                e.getDsName(),
                e.getDbType(),
                e.getSchemaName() == null ? "" : e.getSchemaName(),
                Boolean.TRUE.equals(e.getIsDefault())
        )).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public DatasourceRecord save(DatasourceSaveRequest req) {
        String code = req.dsCode().trim();
        Long dup = datasourceMapper.selectCount(new LambdaQueryWrapper<CmptDatasourceEntity>()
                .eq(CmptDatasourceEntity::getDsCode, code));
        if (dup != null && dup > 0) {
            throw new BusinessException("数据源编码已存在：" + code);
        }
        String dbType = req.dbType().trim().toUpperCase(Locale.ROOT);
        String safeJdbcUrl = dsManager.validateJdbcUrl(dbType, req.jdbcUrl());
        CmptDatasourceEntity e = new CmptDatasourceEntity();
        e.setDsCode(code);
        e.setDsName(req.dsName().trim());
        e.setDbType(dbType);
        e.setJdbcUrl(safeJdbcUrl);
        e.setSchemaName(req.schemaName() == null ? "" : req.schemaName().trim());
        e.setUsername(req.username() == null ? "" : req.username().trim());
        e.setPassword(req.password() == null || req.password().isEmpty() ? "" : SecretCryptoUtil.encrypt(req.password()));
        e.setIsDefault(false);
        e.setDisabled(Boolean.TRUE.equals(req.disabled()));
        e.setRemark(req.remark() == null ? "" : req.remark().trim());
        datasourceMapper.insert(e);
        return DatasourceRecord.from(e);
    }

    @Transactional(rollbackFor = Exception.class)
    public DatasourceRecord update(DatasourceSaveRequest req) {
        if (req.id() == null || req.id().isBlank()) {
            throw new BusinessException("数据源 ID 不能为空");
        }
        CmptDatasourceEntity existed = datasourceMapper.selectById(req.id().trim());
        if (existed == null) {
            throw new BusinessException("数据源不存在");
        }
        if (Boolean.TRUE.equals(existed.getIsDefault())) {
            existed.setDsName(req.dsName().trim());
            existed.setSchemaName(req.schemaName() == null ? "slim_admin" : req.schemaName().trim());
            existed.setRemark(req.remark() == null ? "" : req.remark().trim());
            datasourceMapper.updateById(existed);
            return DatasourceRecord.from(existed);
        }
        String code = req.dsCode().trim();
        Long dup = datasourceMapper.selectCount(new LambdaQueryWrapper<CmptDatasourceEntity>()
                .eq(CmptDatasourceEntity::getDsCode, code)
                .ne(CmptDatasourceEntity::getId, existed.getId()));
        if (dup != null && dup > 0) {
            throw new BusinessException("数据源编码已存在：" + code);
        }
        String dbType = req.dbType().trim().toUpperCase(Locale.ROOT);
        String safeJdbcUrl = dsManager.validateJdbcUrl(dbType, req.jdbcUrl());
        existed.setDsCode(code);
        existed.setDsName(req.dsName().trim());
        existed.setDbType(dbType);
        existed.setJdbcUrl(safeJdbcUrl);
        existed.setSchemaName(req.schemaName() == null ? "" : req.schemaName().trim());
        existed.setUsername(req.username() == null ? "" : req.username().trim());
        if (req.password() != null && !req.password().isEmpty()) {
            existed.setPassword(SecretCryptoUtil.encrypt(req.password()));
        }
        existed.setDisabled(Boolean.TRUE.equals(req.disabled()));
        existed.setRemark(req.remark() == null ? "" : req.remark().trim());
        datasourceMapper.updateById(existed);
        dsManager.evict(existed.getId());
        return DatasourceRecord.from(existed);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        CmptDatasourceEntity existed = datasourceMapper.selectById(id);
        if (existed == null) {
            return;
        }
        if (Boolean.TRUE.equals(existed.getIsDefault()) || DynamicDataSourceManager.DEFAULT_DS_ID.equalsIgnoreCase(id)) {
            throw new BusinessException("内置主数据源不允许删除");
        }
        Long used = resourceMapper.selectCount(new LambdaQueryWrapper<CmptResourceEntity>()
                .eq(CmptResourceEntity::getDsId, id));
        if (used != null && used > 0) {
            throw new BusinessException("该数据源已被 " + used + " 个资源引用，请先解除引用");
        }
        Long dictUsed = dictTypeMapper.selectCount(new LambdaQueryWrapper<SysDictTypeEntity>()
                .eq(SysDictTypeEntity::getDsId, id));
        if (dictUsed != null && dictUsed > 0) {
            throw new BusinessException("该数据源已被 " + dictUsed + " 个动态表字典引用，请先解除引用");
        }
        datasourceMapper.deleteById(id);
        dsManager.evict(id);
    }

    public DynamicDataSourceManager.ConnectionTestResult testConnection(DatasourceTestRequest req) {
        return dsManager.testConnection(req.id(), req.dbType(), req.jdbcUrl(), req.username(), req.password());
    }
}
