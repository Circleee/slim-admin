package com.slimadmin.system.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.system.domain.SysConfigEntity;
import com.slimadmin.system.mapper.SysConfigMapper;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.format.DateTimeFormatter;

/**
 * 系统参数配置业务服务
 */
@Service
@RequiredArgsConstructor
public class SysConfigService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final SysConfigMapper configMapper;
    private final SystemCacheService cacheService;

    public record ConfigRecord(
            String id,
            String configName,
            String configKey,
            String configValue,
            boolean isBuiltin,
            String remark,
            String createTime
    ) {
        static ConfigRecord from(SysConfigEntity e) {
            return new ConfigRecord(
                    e.getId(),
                    e.getConfigName(),
                    e.getConfigKey(),
                    e.getConfigValue() == null ? "" : e.getConfigValue(),
                    Boolean.TRUE.equals(e.getIsBuiltin()),
                    e.getRemark() == null ? "" : e.getRemark(),
                    e.getCreateTime() == null ? "" : e.getCreateTime().format(DT_FMT)
            );
        }
    }

    public record ConfigSaveRequest(
            String id,
            @NotBlank(message = "参数名称不能为空") String configName,
            @NotBlank(message = "参数键名不能为空") String configKey,
            @NotBlank(message = "参数键值不能为空") String configValue,
            Boolean isBuiltin,
            String remark
    ) {}

    public PageResult<ConfigRecord> pageConfigs(String configName, String configKey, long pageNum, long pageSize) {
        LambdaQueryWrapper<SysConfigEntity> qw = new LambdaQueryWrapper<SysConfigEntity>()
                .like(configName != null && !configName.isBlank(), SysConfigEntity::getConfigName,
                        configName == null ? null : configName.trim())
                .like(configKey != null && !configKey.isBlank(), SysConfigEntity::getConfigKey,
                        configKey == null ? null : configKey.trim())
                .orderByAsc(SysConfigEntity::getId);
        Page<SysConfigEntity> page = configMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(),
                page.getRecords().stream().map(ConfigRecord::from).toList());
    }

    public String getValue(String configKey) {
        String lower = configKey == null ? "" : configKey.toLowerCase();
        if (lower.contains("password") || lower.contains("secret") || lower.contains("token") || lower.contains("private")) {
            StpUtil.checkPermission("sys:config:list");
        }
        return cacheService.getConfigValue(configKey, "");
    }

    @Transactional(rollbackFor = Exception.class)
    public ConfigRecord saveConfig(ConfigSaveRequest req) {
        String key = req.configKey().trim();
        Long exists = configMapper.selectCount(
                new LambdaQueryWrapper<SysConfigEntity>().eq(SysConfigEntity::getConfigKey, key)
        );
        if (exists != null && exists > 0) {
            throw new BusinessException(400, "参数键名已存在：" + key);
        }
        SysConfigEntity entity = new SysConfigEntity();
        entity.setConfigName(req.configName().trim());
        entity.setConfigKey(key);
        entity.setConfigValue(req.configValue().trim());
        entity.setIsBuiltin(Boolean.TRUE.equals(req.isBuiltin()));
        entity.setRemark(req.remark());
        configMapper.insert(entity);
        evictAfterCommit(key);
        return ConfigRecord.from(configMapper.selectById(entity.getId()));
    }

    @Transactional(rollbackFor = Exception.class)
    public ConfigRecord updateConfig(ConfigSaveRequest req) {
        if (req.id() == null || req.id().isBlank()) {
            throw new BusinessException(400, "参数 ID 不能为空");
        }
        SysConfigEntity existing = configMapper.selectById(req.id());
        if (existing == null) {
            throw new BusinessException(404, "参数不存在");
        }
        String oldKey = existing.getConfigKey();
        String newKey = req.configKey().trim();
        if (!oldKey.equals(newKey)) {
            Long dup = configMapper.selectCount(
                    new LambdaQueryWrapper<SysConfigEntity>()
                            .eq(SysConfigEntity::getConfigKey, newKey)
                            .ne(SysConfigEntity::getId, existing.getId())
            );
            if (dup != null && dup > 0) {
                throw new BusinessException(400, "参数键名已存在：" + newKey);
            }
        }
        existing.setConfigName(req.configName().trim());
        existing.setConfigKey(newKey);
        existing.setConfigValue(req.configValue().trim());
        if (Boolean.TRUE.equals(existing.getIsBuiltin()) && Boolean.FALSE.equals(req.isBuiltin())) {
            throw new BusinessException(400, "系统内置参数不可取消内置标记");
        }
        if (req.isBuiltin() != null) existing.setIsBuiltin(req.isBuiltin());
        if (req.remark() != null) existing.setRemark(req.remark());
        configMapper.updateById(existing);
        evictAfterCommit(oldKey);
        if (!oldKey.equals(newKey)) evictAfterCommit(newKey);
        return ConfigRecord.from(configMapper.selectById(existing.getId()));
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteConfig(String id) {
        SysConfigEntity existing = configMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "参数不存在");
        }
        if (Boolean.TRUE.equals(existing.getIsBuiltin())) {
            throw new BusinessException(400, "系统内置参数不可删除");
        }
        configMapper.deleteById(id);
        evictAfterCommit(existing.getConfigKey());
    }

    private void evictAfterCommit(String key) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            cacheService.evictConfig(key);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                cacheService.evictConfig(key);
            }
        });
    }

    public void refreshCache() {
        cacheService.reloadConfigCache();
    }
}
