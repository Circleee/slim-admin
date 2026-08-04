package com.slimadmin.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.system.domain.SysDictDataEntity;
import com.slimadmin.system.domain.SysDictTypeEntity;
import com.slimadmin.system.mapper.SysDictDataMapper;
import com.slimadmin.system.mapper.SysDictTypeMapper;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 数据字典管理业务服务（静态字典 + 树形字典 + 动态表字典 + 缓存联动）
 */
@Service
@RequiredArgsConstructor
public class SysDictService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final SysDictTypeMapper dictTypeMapper;
    private final SysDictDataMapper dictDataMapper;
    private final SystemCacheService cacheService;
    private final DynamicDataSourceManager dsManager;

    public record DictTypeRecord(
            String id,
            String dictName,
            String dictType,
            String sourceType,
            boolean isTree,
            String dsId,
            String tableName,
            String valueCol,
            String labelCol,
            String parentCol,
            String sortCol,
            boolean filterDeleted,
            boolean disabled,
            String remark,
            String createTime
    ) {
        public static DictTypeRecord from(SysDictTypeEntity e) {
            return new DictTypeRecord(
                    e.getId(),
                    e.getDictName(),
                    e.getDictType(),
                    e.getSourceType() == null || e.getSourceType().isBlank() ? "STATIC" : e.getSourceType(),
                    Boolean.TRUE.equals(e.getIsTree()),
                    e.getDsId() == null || e.getDsId().isBlank() ? "DEFAULT" : e.getDsId(),
                    e.getTableName() == null ? "" : e.getTableName(),
                    e.getValueCol() == null ? "" : e.getValueCol(),
                    e.getLabelCol() == null ? "" : e.getLabelCol(),
                    e.getParentCol() == null ? "" : e.getParentCol(),
                    e.getSortCol() == null ? "" : e.getSortCol(),
                    e.getFilterDeleted() == null || Boolean.TRUE.equals(e.getFilterDeleted()),
                    Boolean.TRUE.equals(e.getDisabled()),
                    e.getRemark() == null ? "" : e.getRemark(),
                    e.getCreateTime() == null ? "" : e.getCreateTime().format(DT_FMT)
            );
        }
    }

    public record DictTypeSaveRequest(
            String id,
            @NotBlank(message = "字典名称不能为空") String dictName,
            @NotBlank(message = "字典类型编码不能为空") String dictType,
            String sourceType,
            Boolean isTree,
            String dsId,
            String tableName,
            String valueCol,
            String labelCol,
            String parentCol,
            String sortCol,
            Boolean filterDeleted,
            Boolean disabled,
            String remark
    ) {}

    public record DictDataRecord(
            String id,
            String dictType,
            String parentId,
            String dictLabel,
            String dictValue,
            String tagType,
            int sortNo,
            boolean isDefault,
            boolean disabled,
            String remark,
            String createTime
    ) {
        public static DictDataRecord from(SysDictDataEntity e) {
            return new DictDataRecord(
                    e.getId(),
                    e.getDictType(),
                    e.getParentId() == null || e.getParentId().isBlank() ? "0" : e.getParentId(),
                    e.getDictLabel(),
                    e.getDictValue(),
                    e.getTagType() == null ? "" : e.getTagType(),
                    e.getSortNo() == null ? 0 : e.getSortNo(),
                    Boolean.TRUE.equals(e.getIsDefault()),
                    Boolean.TRUE.equals(e.getDisabled()),
                    e.getRemark() == null ? "" : e.getRemark(),
                    e.getCreateTime() == null ? "" : e.getCreateTime().format(DT_FMT)
            );
        }
    }

    public record DictDataSaveRequest(
            String id,
            @NotBlank(message = "字典类型不能为空") String dictType,
            String parentId,
            @NotBlank(message = "字典标签不能为空") String dictLabel,
            @NotBlank(message = "字典键值不能为空") String dictValue,
            String tagType,
            Integer sortNo,
            Boolean isDefault,
            Boolean disabled,
            String remark
    ) {}

    public PageResult<DictTypeRecord> pageTypes(String dictName, String dictType, long pageNum, long pageSize) {
        LambdaQueryWrapper<SysDictTypeEntity> qw = new LambdaQueryWrapper<SysDictTypeEntity>()
                .like(dictName != null && !dictName.isBlank(), SysDictTypeEntity::getDictName, dictName == null ? null : dictName.trim())
                .like(dictType != null && !dictType.isBlank(), SysDictTypeEntity::getDictType, dictType == null ? null : dictType.trim())
                .orderByAsc(SysDictTypeEntity::getId);
        Page<SysDictTypeEntity> page = dictTypeMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(),
                page.getRecords().stream().map(DictTypeRecord::from).toList());
    }

    @Transactional(rollbackFor = Exception.class)
    public DictTypeRecord saveType(DictTypeSaveRequest req) {
        String code = req.dictType().trim();
        Long exists = dictTypeMapper.selectCount(
                new LambdaQueryWrapper<SysDictTypeEntity>().eq(SysDictTypeEntity::getDictType, code)
        );
        if (exists != null && exists > 0) {
            throw new BusinessException(400, "字典类型编码已存在：" + code);
        }
        SysDictTypeEntity entity = new SysDictTypeEntity();
        entity.setDictName(req.dictName().trim());
        entity.setDictType(code);
        applySourceFields(entity, req);
        entity.setDisabled(Boolean.TRUE.equals(req.disabled()));
        entity.setRemark(req.remark());
        dictTypeMapper.insert(entity);
        cacheService.evictDict(code);
        return DictTypeRecord.from(dictTypeMapper.selectById(entity.getId()));
    }

    @Transactional(rollbackFor = Exception.class)
    public DictTypeRecord updateType(DictTypeSaveRequest req) {
        if (req.id() == null || req.id().isBlank()) {
            throw new BusinessException(400, "字典类型 ID 不能为空");
        }
        SysDictTypeEntity existing = dictTypeMapper.selectById(req.id());
        if (existing == null) {
            throw new BusinessException(404, "字典类型不存在");
        }
        String oldType = existing.getDictType();
        String newType = req.dictType().trim();
        if (!oldType.equals(newType)) {
            Long dup = dictTypeMapper.selectCount(
                    new LambdaQueryWrapper<SysDictTypeEntity>()
                            .eq(SysDictTypeEntity::getDictType, newType)
                            .ne(SysDictTypeEntity::getId, existing.getId())
            );
            if (dup != null && dup > 0) {
                throw new BusinessException(400, "字典类型编码已存在：" + newType);
            }
        }
        existing.setDictName(req.dictName().trim());
        existing.setDictType(newType);
        applySourceFields(existing, req);
        if (req.disabled() != null) existing.setDisabled(req.disabled());
        if (req.remark() != null) existing.setRemark(req.remark());
        dictTypeMapper.updateById(existing);
        if (!oldType.equals(newType)) {
            List<SysDictDataEntity> items = dictDataMapper.selectList(
                    new LambdaQueryWrapper<SysDictDataEntity>().eq(SysDictDataEntity::getDictType, oldType)
            );
            for (SysDictDataEntity item : items) {
                item.setDictType(newType);
                dictDataMapper.updateById(item);
            }
        }
        cacheService.evictDict(oldType);
        cacheService.evictDict(newType);
        return DictTypeRecord.from(dictTypeMapper.selectById(existing.getId()));
    }

    public List<String> listTableColumns(String dsId, String tableName) {
        DynamicDataSourceManager.DsMeta meta = dsManager.resolve(dsId);
        dsManager.validateTableName(tableName);
        return List.copyOf(cacheService.inspectTableColumns(meta, tableName));
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteType(String id) {
        SysDictTypeEntity existing = dictTypeMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "字典类型不存在");
        }
        dictDataMapper.delete(new LambdaQueryWrapper<SysDictDataEntity>().eq(SysDictDataEntity::getDictType, existing.getDictType()));
        dictTypeMapper.deleteById(id);
        cacheService.evictDict(existing.getDictType());
    }

    public List<DictDataRecord> listData(String dictType) {
        String code = dictType.trim();
        SysDictTypeEntity typeMeta = dictTypeMapper.selectOne(
                new LambdaQueryWrapper<SysDictTypeEntity>().eq(SysDictTypeEntity::getDictType, code).last("LIMIT 1")
        );
        if (typeMeta != null && "TABLE".equalsIgnoreCase(typeMeta.getSourceType())) {
            return cacheService.queryTableDictData(typeMeta).stream().map(DictDataRecord::from).toList();
        }
        List<SysDictDataEntity> items = dictDataMapper.selectList(
                new LambdaQueryWrapper<SysDictDataEntity>()
                        .eq(SysDictDataEntity::getDictType, code)
                        .orderByAsc(SysDictDataEntity::getSortNo)
        );
        return items.stream().map(DictDataRecord::from).toList();
    }

    public List<DictDataRecord> getByType(String dictType) {
        return cacheService.getDictData(dictType).stream().map(DictDataRecord::from).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public DictDataRecord saveData(DictDataSaveRequest req) {
        String typeCode = req.dictType().trim();
        String val = req.dictValue().trim();
        Long dup = dictDataMapper.selectCount(
                new LambdaQueryWrapper<SysDictDataEntity>()
                        .eq(SysDictDataEntity::getDictType, typeCode)
                        .eq(SysDictDataEntity::getDictValue, val)
        );
        if (dup != null && dup > 0) {
            throw new BusinessException(400, "该字典类型下已存在键值：" + val);
        }
        SysDictDataEntity entity = new SysDictDataEntity();
        entity.setDictType(typeCode);
        entity.setParentId(req.parentId() == null || req.parentId().isBlank() ? "0" : req.parentId().trim());
        entity.setDictLabel(req.dictLabel().trim());
        entity.setDictValue(val);
        entity.setTagType(req.tagType() == null ? "" : req.tagType().trim());
        entity.setSortNo(req.sortNo() == null ? 10 : req.sortNo());
        entity.setIsDefault(Boolean.TRUE.equals(req.isDefault()));
        entity.setDisabled(Boolean.TRUE.equals(req.disabled()));
        entity.setRemark(req.remark());
        dictDataMapper.insert(entity);
        cacheService.evictDict(entity.getDictType());
        return DictDataRecord.from(dictDataMapper.selectById(entity.getId()));
    }

    @Transactional(rollbackFor = Exception.class)
    public DictDataRecord updateData(DictDataSaveRequest req) {
        if (req.id() == null || req.id().isBlank()) {
            throw new BusinessException(400, "字典项 ID 不能为空");
        }
        SysDictDataEntity existing = dictDataMapper.selectById(req.id());
        if (existing == null) {
            throw new BusinessException(404, "字典项不存在");
        }
        String newVal = req.dictValue().trim();
        Long dup = dictDataMapper.selectCount(
                new LambdaQueryWrapper<SysDictDataEntity>()
                        .eq(SysDictDataEntity::getDictType, existing.getDictType())
                        .eq(SysDictDataEntity::getDictValue, newVal)
                        .ne(SysDictDataEntity::getId, existing.getId())
        );
        if (dup != null && dup > 0) {
            throw new BusinessException(400, "该字典类型下已存在键值：" + newVal);
        }
        if (req.parentId() != null) {
            String targetPid = req.parentId().isBlank() ? "0" : req.parentId().trim();
            if (targetPid.equals(existing.getId())) {
                throw new BusinessException(400, "上级字典项不能选择自身");
            }
            if (!"0".equals(targetPid) && isDescendantDictItem(existing.getDictType(), existing.getId(), targetPid)) {
                throw new BusinessException(400, "上级字典项不能选择当前节点的下级项");
            }
            existing.setParentId(targetPid);
        }
        existing.setDictLabel(req.dictLabel().trim());
        existing.setDictValue(newVal);
        if (req.tagType() != null) existing.setTagType(req.tagType().trim());
        if (req.sortNo() != null) existing.setSortNo(req.sortNo());
        if (req.isDefault() != null) existing.setIsDefault(req.isDefault());
        if (req.disabled() != null) existing.setDisabled(req.disabled());
        if (req.remark() != null) existing.setRemark(req.remark());
        dictDataMapper.updateById(existing);
        cacheService.evictDict(existing.getDictType());
        return DictDataRecord.from(dictDataMapper.selectById(existing.getId()));
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteData(String id) {
        SysDictDataEntity existing = dictDataMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "字典项不存在");
        }
        Long childCnt = dictDataMapper.selectCount(
                new LambdaQueryWrapper<SysDictDataEntity>()
                        .eq(SysDictDataEntity::getDictType, existing.getDictType())
                        .eq(SysDictDataEntity::getParentId, existing.getId())
        );
        if (childCnt != null && childCnt > 0) {
            throw new BusinessException(400, "该字典项下存在 " + childCnt + " 个子项，请先删除子项");
        }
        dictDataMapper.deleteById(id);
        cacheService.evictDict(existing.getDictType());
    }

    public void refreshCache() {
        cacheService.reloadDictCache();
    }

    private void applySourceFields(SysDictTypeEntity entity, DictTypeSaveRequest req) {
        String sourceType = (req.sourceType() == null || req.sourceType().isBlank())
                ? "STATIC"
                : req.sourceType().trim().toUpperCase(Locale.ROOT);
        entity.setSourceType("TABLE".equals(sourceType) ? "TABLE" : "STATIC");
        entity.setIsTree(Boolean.TRUE.equals(req.isTree()));
        if ("TABLE".equals(entity.getSourceType())) {
            String dsId = (req.dsId() == null || req.dsId().isBlank()) ? "DEFAULT" : req.dsId().trim();
            if (req.tableName() == null || req.tableName().isBlank()
                    || req.valueCol() == null || req.valueCol().isBlank()
                    || req.labelCol() == null || req.labelCol().isBlank()) {
                throw new BusinessException(400, "动态表字典必须指定物理表、键值列与标签列");
            }
            entity.setDsId(dsId);
            entity.setTableName(dsManager.validateTableName(req.tableName()));
            entity.setValueCol(dsManager.validateIdentifier(req.valueCol(), "键值列"));
            entity.setLabelCol(dsManager.validateIdentifier(req.labelCol(), "标签列"));
            entity.setParentCol(Boolean.TRUE.equals(entity.getIsTree()) && req.parentCol() != null && !req.parentCol().isBlank()
                    ? dsManager.validateIdentifier(req.parentCol(), "上级列")
                    : "");
            entity.setSortCol(req.sortCol() == null || req.sortCol().isBlank()
                    ? ""
                    : dsManager.validateIdentifier(req.sortCol(), "排序列"));
            entity.setFilterDeleted(req.filterDeleted() == null || req.filterDeleted());
        } else {
            entity.setDsId("DEFAULT");
            entity.setTableName("");
            entity.setValueCol("");
            entity.setLabelCol("");
            entity.setParentCol("");
            entity.setSortCol("");
            entity.setFilterDeleted(true);
        }
    }

    private boolean isDescendantDictItem(String dictType, String itemId, String candidateParentId) {
        List<SysDictDataEntity> all = dictDataMapper.selectList(
                new LambdaQueryWrapper<SysDictDataEntity>().eq(SysDictDataEntity::getDictType, dictType)
        );
        Map<String, String> parentMap = new HashMap<>();
        for (SysDictDataEntity d : all) {
            parentMap.put(d.getId(), d.getParentId());
        }
        Set<String> seen = new HashSet<>();
        String cur = candidateParentId;
        while (cur != null && !cur.isBlank() && !"0".equals(cur) && seen.add(cur)) {
            if (itemId.equals(cur)) {
                return true;
            }
            cur = parentMap.get(cur);
        }
        return false;
    }
}
