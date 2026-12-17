package com.slimadmin.cmpt.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.slimadmin.cmpt.domain.*;
import com.slimadmin.cmpt.mapper.*;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.system.event.RoleDeletedEvent;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 低代码列表模型（ls-tab）设计态配置与管理服务
 */
@Service
@RequiredArgsConstructor
public class CmptLstabService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final CmptLstabMapper lstabMapper;
    private final CmptLstabFieldMapper fieldMapper;
    private final CmptLstabFilterMapper filterMapper;
    private final CmptLstabActionMapper actionMapper;
    private final CmptLstabRuleMapper ruleMapper;
    private final CmptResourceMapper resourceMapper;

    public record LstabOption(
            String id,
            String listCode,
            String listName,
            String resType
    ) {}

    public record LstabSummary(
            String id,
            String listCode,
            String listName,
            String resId,
            String resName,
            String resType,
            boolean showSearch,
            boolean showPager,
            boolean enableExport,
            boolean allowWrite,
            boolean showSummary,
            boolean builtin,
            boolean disabled,
            String remark,
            String createTime
    ) {}

    public record LstabFieldDto(
            String id,
            String fieldUsage,
            String fieldName,
            String label,
            Boolean visible,
            Integer sortNo,
            String width,
            String minWidth,
            String align,
            String fixed,
            Boolean sortable,
            Boolean exportable,
            String renderType,
            String dictType,
            String staticOptions,
            String formatExpr,
            String queryOp,
            String controlType,
            String defaultValue,
            String placeholder,
            String extraProps,
            String summaryType,
            Boolean detailVisible,
            Boolean formVisible,
            Boolean formRequired,
            Boolean formReadonly,
            String formControlType
    ) {
        public static LstabFieldDto from(CmptLstabFieldEntity e) {
            return new LstabFieldDto(
                    e.getId(), e.getFieldUsage(), e.getFieldName(), e.getLabel(),
                    !Boolean.FALSE.equals(e.getVisible()), e.getSortNo() == null ? 0 : e.getSortNo(),
                    e.getWidth() == null ? "" : e.getWidth(), e.getMinWidth() == null ? "" : e.getMinWidth(),
                    e.getAlign() == null ? "left" : e.getAlign(), e.getFixed() == null ? "" : e.getFixed(),
                    Boolean.TRUE.equals(e.getSortable()), !Boolean.FALSE.equals(e.getExportable()),
                    e.getRenderType() == null ? "TEXT" : e.getRenderType(),
                    e.getDictType() == null ? "" : e.getDictType(),
                    e.getStaticOptions() == null ? "" : e.getStaticOptions(),
                    e.getFormatExpr() == null ? "" : e.getFormatExpr(),
                    e.getQueryOp() == null ? "LIKE" : e.getQueryOp(),
                    e.getControlType() == null ? "INPUT" : e.getControlType(),
                    e.getDefaultValue() == null ? "" : e.getDefaultValue(),
                    e.getPlaceholder() == null ? "" : e.getPlaceholder(),
                    e.getExtraProps() == null ? "" : e.getExtraProps(),
                    e.getSummaryType() == null ? "" : e.getSummaryType(),
                    !Boolean.FALSE.equals(e.getDetailVisible()),
                    Boolean.TRUE.equals(e.getFormVisible()),
                    Boolean.TRUE.equals(e.getFormRequired()),
                    Boolean.TRUE.equals(e.getFormReadonly()),
                    e.getFormControlType() == null || e.getFormControlType().isBlank() ? "INPUT" : e.getFormControlType()
            );
        }
    }

    public record LstabFilterDto(
            String id,
            String groupName,
            String label,
            String conditionsJson,
            Boolean isDefault,
            Integer sortNo,
            Boolean disabled
    ) {
        public static LstabFilterDto from(CmptLstabFilterEntity e) {
            return new LstabFilterDto(
                    e.getId(), e.getGroupName(), e.getLabel(),
                    e.getConditionsJson() == null ? "[]" : e.getConditionsJson(),
                    Boolean.TRUE.equals(e.getIsDefault()), e.getSortNo() == null ? 0 : e.getSortNo(),
                    Boolean.TRUE.equals(e.getDisabled())
            );
        }
    }

    public record LstabActionDto(
            String id,
            String actionCode,
            String actionName,
            String position,
            String btnType,
            String icon,
            String actionType,
            String actionTarget,
            String confirmText,
            String permCode,
            Integer sortNo,
            Boolean disabled
    ) {
        public static LstabActionDto from(CmptLstabActionEntity e) {
            return new LstabActionDto(
                    e.getId(), e.getActionCode(), e.getActionName(),
                    e.getPosition() == null ? "TOOLBAR" : e.getPosition(),
                    e.getBtnType() == null ? "primary" : e.getBtnType(),
                    e.getIcon() == null ? "" : e.getIcon(),
                    e.getActionType() == null ? "EMIT" : e.getActionType(),
                    e.getActionTarget() == null ? "" : e.getActionTarget(),
                    e.getConfirmText() == null ? "" : e.getConfirmText(),
                    e.getPermCode() == null ? "" : e.getPermCode(),
                    e.getSortNo() == null ? 0 : e.getSortNo(),
                    Boolean.TRUE.equals(e.getDisabled())
            );
        }
    }

    public record LstabRuleDto(
            String id,
            String ruleName,
            String roleId,
            Integer priority,
            String ruleMode,
            String dataScope,
            String orgColumn,
            String userColumn,
            String customOrgIds,
            String conditionsJson,
            Boolean disabled
    ) {
        public static LstabRuleDto from(CmptLstabRuleEntity e) {
            return new LstabRuleDto(
                    e.getId(),
                    e.getRuleName(),
                    e.getRoleId() == null ? "" : e.getRoleId(),
                    e.getPriority() == null ? 10 : e.getPriority(),
                    e.getRuleMode() == null || e.getRuleMode().isBlank() ? "ORG_SCOPE" : e.getRuleMode(),
                    e.getDataScope() == null || e.getDataScope().isBlank() ? "3" : e.getDataScope(),
                    e.getOrgColumn() == null || e.getOrgColumn().isBlank() ? "org_id" : e.getOrgColumn(),
                    e.getUserColumn() == null || e.getUserColumn().isBlank() ? "id" : e.getUserColumn(),
                    e.getCustomOrgIds() == null || e.getCustomOrgIds().isBlank() ? "[]" : e.getCustomOrgIds(),
                    e.getConditionsJson() == null || e.getConditionsJson().isBlank() ? "[]" : e.getConditionsJson(),
                    Boolean.TRUE.equals(e.getDisabled())
            );
        }
    }

    public record SimulateRuleRequest(@NotBlank(message = "请选择模拟用户") String userId) {}

    public record LstabFullConfig(
            String id,
            @NotBlank(message = "列表标识不能为空") String listCode,
            @NotBlank(message = "列表名称不能为空") String listName,
            @NotBlank(message = "绑定数据资源不能为空") String resId,
            String rowKey,
            Boolean showSearch,
            Integer queryCols,
            Boolean showIndex,
            Boolean showSelection,
            Boolean showPager,
            Integer pageSize,
            String pageSizes,
            String defaultSortField,
            String defaultSortOrder,
            Boolean enableExport,
            Boolean allowWrite,
            Boolean showSummary,
            Integer operColWidth,
            Boolean fixedOper,
            Boolean builtin,
            Boolean disabled,
            String remark,
            List<LstabFieldDto> columns,
            List<LstabFieldDto> queryFields,
            List<LstabFilterDto> filters,
            List<LstabActionDto> actions,
            List<LstabRuleDto> rules
    ) {}

    public List<LstabOption> listOptions() {
        List<CmptLstabEntity> list = lstabMapper.selectList(
                new LambdaQueryWrapper<CmptLstabEntity>()
                        .eq(CmptLstabEntity::getDisabled, false)
                        .orderByAsc(CmptLstabEntity::getListCode)
        );
        Map<String, CmptResourceEntity> resMap = resourceMapper.selectList(null).stream()
                .collect(Collectors.toMap(CmptResourceEntity::getId, r -> r, (a, b) -> a));
        return list.stream().map(e -> {
            CmptResourceEntity r = resMap.get(e.getResId());
            return new LstabOption(e.getId(), e.getListCode(), e.getListName(), r == null ? "" : r.getResType());
        }).toList();
    }

    public PageResult<LstabSummary> page(String listName, String listCode, String resId, long pageNum, long pageSize) {
        LambdaQueryWrapper<CmptLstabEntity> qw = new LambdaQueryWrapper<CmptLstabEntity>()
                .like(listName != null && !listName.isBlank(), CmptLstabEntity::getListName, listName == null ? null : listName.trim())
                .like(listCode != null && !listCode.isBlank(), CmptLstabEntity::getListCode, listCode == null ? null : listCode.trim())
                .eq(resId != null && !resId.isBlank(), CmptLstabEntity::getResId, resId == null ? null : resId.trim())
                .orderByDesc(CmptLstabEntity::getCreateTime);
        Page<CmptLstabEntity> res = lstabMapper.selectPage(new Page<>(pageNum, pageSize), qw);

        Map<String, CmptResourceEntity> resMap = resourceMapper.selectList(null).stream()
                .collect(Collectors.toMap(CmptResourceEntity::getId, r -> r, (a, b) -> a));

        List<LstabSummary> list = res.getRecords().stream().map(e -> {
            CmptResourceEntity r = resMap.get(e.getResId());
            return new LstabSummary(
                    e.getId(),
                    e.getListCode(),
                    e.getListName(),
                    e.getResId(),
                    r == null ? "-" : r.getResName(),
                    r == null ? "" : r.getResType(),
                    !Boolean.FALSE.equals(e.getShowSearch()),
                    !Boolean.FALSE.equals(e.getShowPager()),
                    !Boolean.FALSE.equals(e.getEnableExport()),
                    Boolean.TRUE.equals(e.getAllowWrite()),
                    Boolean.TRUE.equals(e.getShowSummary()),
                    Boolean.TRUE.equals(e.getBuiltin()),
                    Boolean.TRUE.equals(e.getDisabled()),
                    e.getRemark() == null ? "" : e.getRemark(),
                    e.getCreateTime() == null ? "" : e.getCreateTime().format(DT_FMT)
            );
        }).toList();
        return PageResult.of(res.getTotal(), res.getCurrent(), res.getSize(), list);
    }

    public LstabFullConfig loadFullConfig(String id) {
        CmptLstabEntity e = lstabMapper.selectById(id);
        if (e == null) {
            throw new BusinessException("列表模型不存在");
        }
        List<CmptLstabFieldEntity> fields = fieldMapper.selectList(
                new LambdaQueryWrapper<CmptLstabFieldEntity>()
                        .eq(CmptLstabFieldEntity::getLstabId, id)
                        .orderByAsc(CmptLstabFieldEntity::getSortNo)
                        .orderByAsc(CmptLstabFieldEntity::getId)
        );
        List<LstabFieldDto> cols = fields.stream().filter(f -> "COLUMN".equalsIgnoreCase(f.getFieldUsage())).map(LstabFieldDto::from).toList();
        List<LstabFieldDto> queries = fields.stream().filter(f -> "QUERY".equalsIgnoreCase(f.getFieldUsage())).map(LstabFieldDto::from).toList();
        List<LstabFilterDto> filters = filterMapper.selectList(
                new LambdaQueryWrapper<CmptLstabFilterEntity>()
                        .eq(CmptLstabFilterEntity::getLstabId, id)
                        .orderByAsc(CmptLstabFilterEntity::getSortNo)
        ).stream().map(LstabFilterDto::from).toList();
        List<LstabActionDto> actions = actionMapper.selectList(
                new LambdaQueryWrapper<CmptLstabActionEntity>()
                        .eq(CmptLstabActionEntity::getLstabId, id)
                        .orderByAsc(CmptLstabActionEntity::getSortNo)
        ).stream().map(LstabActionDto::from).toList();
        List<LstabRuleDto> rules = ruleMapper.selectList(
                new LambdaQueryWrapper<CmptLstabRuleEntity>()
                        .eq(CmptLstabRuleEntity::getLstabId, id)
                        .orderByDesc(CmptLstabRuleEntity::getPriority)
                        .orderByAsc(CmptLstabRuleEntity::getId)
        ).stream().map(LstabRuleDto::from).toList();

        return new LstabFullConfig(
                e.getId(), e.getListCode(), e.getListName(), e.getResId(),
                e.getRowKey(), !Boolean.FALSE.equals(e.getShowSearch()), e.getQueryCols(),
                !Boolean.FALSE.equals(e.getShowIndex()), Boolean.TRUE.equals(e.getShowSelection()),
                !Boolean.FALSE.equals(e.getShowPager()), e.getPageSize(), e.getPageSizes(),
                e.getDefaultSortField() == null ? "" : e.getDefaultSortField(),
                e.getDefaultSortOrder() == null ? "DESC" : e.getDefaultSortOrder(),
                !Boolean.FALSE.equals(e.getEnableExport()),
                Boolean.TRUE.equals(e.getAllowWrite()),
                Boolean.TRUE.equals(e.getShowSummary()),
                e.getOperColWidth(),
                !Boolean.FALSE.equals(e.getFixedOper()), Boolean.TRUE.equals(e.getBuiltin()),
                Boolean.TRUE.equals(e.getDisabled()),
                e.getRemark() == null ? "" : e.getRemark(),
                cols, queries, filters, actions, rules
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public LstabFullConfig save(LstabFullConfig req) {
        String code = req.listCode().trim();
        boolean isUpdate = req.id() != null && !req.id().isBlank();
        CmptLstabEntity entity;
        if (isUpdate) {
            entity = lstabMapper.selectById(req.id().trim());
            if (entity == null) {
                throw new BusinessException("列表模型不存在");
            }
            if (Boolean.TRUE.equals(entity.getBuiltin())) {
                if (!Objects.equals(entity.getListCode(), code)) {
                    throw new BusinessException(400, "系统内置列表模型不允许修改列表标识");
                }
                if (Boolean.TRUE.equals(req.disabled())) {
                    throw new BusinessException(400, "系统内置列表模型不允许停用");
                }
            }
            checkCodeUnique(code, entity.getId());
        } else {
            checkCodeUnique(code, null);
            entity = new CmptLstabEntity();
            entity.setBuiltin(false);
        }
        if (resourceMapper.selectById(req.resId().trim()) == null) {
            throw new BusinessException("绑定的数据资源不存在");
        }

        entity.setListCode(code);
        entity.setListName(req.listName().trim());
        entity.setResId(req.resId().trim());
        entity.setRowKey((req.rowKey() == null || req.rowKey().isBlank()) ? "id" : req.rowKey().trim());
        entity.setShowSearch(!Boolean.FALSE.equals(req.showSearch()));
        entity.setQueryCols(req.queryCols() == null || req.queryCols() <= 0 ? 4 : req.queryCols());
        entity.setShowIndex(!Boolean.FALSE.equals(req.showIndex()));
        entity.setShowSelection(Boolean.TRUE.equals(req.showSelection()));
        entity.setShowPager(!Boolean.FALSE.equals(req.showPager()));
        entity.setPageSize(req.pageSize() == null || req.pageSize() <= 0 ? 20 : req.pageSize());
        entity.setPageSizes((req.pageSizes() == null || req.pageSizes().isBlank()) ? "10,20,50,100" : req.pageSizes().trim());
        entity.setDefaultSortField(req.defaultSortField() == null ? "" : req.defaultSortField().trim());
        entity.setDefaultSortOrder((req.defaultSortOrder() == null || req.defaultSortOrder().isBlank()) ? "DESC" : req.defaultSortOrder().trim().toUpperCase(Locale.ROOT));
        entity.setEnableExport(!Boolean.FALSE.equals(req.enableExport()));
        entity.setAllowWrite(Boolean.TRUE.equals(req.allowWrite()));
        entity.setShowSummary(Boolean.TRUE.equals(req.showSummary()));
        entity.setOperColWidth(req.operColWidth() == null ? 160 : req.operColWidth());
        entity.setFixedOper(!Boolean.FALSE.equals(req.fixedOper()));
        entity.setDisabled(Boolean.TRUE.equals(req.disabled()));
        entity.setRemark(req.remark() == null ? "" : req.remark().trim());

        if (isUpdate) {
            lstabMapper.updateById(entity);
        } else {
            lstabMapper.insert(entity);
        }

        String tabId = entity.getId();
        fieldMapper.delete(new LambdaQueryWrapper<CmptLstabFieldEntity>().eq(CmptLstabFieldEntity::getLstabId, tabId));
        saveFields(tabId, "COLUMN", req.columns());
        saveFields(tabId, "QUERY", req.queryFields());

        filterMapper.delete(new LambdaQueryWrapper<CmptLstabFilterEntity>().eq(CmptLstabFilterEntity::getLstabId, tabId));
        if (req.filters() != null) {
            int idx = 1;
            for (LstabFilterDto f : req.filters()) {
                if (f.label() == null || f.label().isBlank()) continue;
                CmptLstabFilterEntity fe = new CmptLstabFilterEntity();
                fe.setLstabId(tabId);
                fe.setGroupName((f.groupName() == null || f.groupName().isBlank()) ? "快捷筛选" : f.groupName().trim());
                fe.setLabel(f.label().trim());
                fe.setConditionsJson((f.conditionsJson() == null || f.conditionsJson().isBlank()) ? "[]" : f.conditionsJson().trim());
                fe.setIsDefault(Boolean.TRUE.equals(f.isDefault()));
                fe.setSortNo(f.sortNo() == null ? idx : f.sortNo());
                fe.setDisabled(Boolean.TRUE.equals(f.disabled()));
                filterMapper.insert(fe);
                idx++;
            }
        }

        actionMapper.delete(new LambdaQueryWrapper<CmptLstabActionEntity>().eq(CmptLstabActionEntity::getLstabId, tabId));
        if (req.actions() != null) {
            int idx = 1;
            for (LstabActionDto a : req.actions()) {
                if (a.actionCode() == null || a.actionCode().isBlank() || a.actionName() == null || a.actionName().isBlank()) continue;
                CmptLstabActionEntity ae = new CmptLstabActionEntity();
                ae.setLstabId(tabId);
                ae.setActionCode(a.actionCode().trim());
                ae.setActionName(a.actionName().trim());
                ae.setPosition((a.position() == null || a.position().isBlank()) ? "TOOLBAR" : a.position().trim().toUpperCase(Locale.ROOT));
                ae.setBtnType((a.btnType() == null || a.btnType().isBlank()) ? "primary" : a.btnType().trim());
                ae.setIcon(a.icon() == null ? "" : a.icon().trim());
                ae.setActionType((a.actionType() == null || a.actionType().isBlank()) ? "EMIT" : a.actionType().trim().toUpperCase(Locale.ROOT));
                ae.setActionTarget(a.actionTarget() == null ? "" : a.actionTarget().trim());
                ae.setConfirmText(a.confirmText() == null ? "" : a.confirmText().trim());
                ae.setPermCode(a.permCode() == null ? "" : a.permCode().trim());
                ae.setSortNo(a.sortNo() == null ? idx : a.sortNo());
                ae.setDisabled(Boolean.TRUE.equals(a.disabled()));
                actionMapper.insert(ae);
                idx++;
            }
        }

        if (req.rules() != null) {
            ruleMapper.delete(new LambdaQueryWrapper<CmptLstabRuleEntity>().eq(CmptLstabRuleEntity::getLstabId, tabId));
            for (LstabRuleDto r : req.rules()) {
                if (r.ruleName() == null || r.ruleName().isBlank()) continue;
                CmptLstabRuleEntity re = new CmptLstabRuleEntity();
                re.setLstabId(tabId);
                re.setRuleName(r.ruleName().trim());
                re.setRoleId(r.roleId() == null ? "" : r.roleId().trim());
                re.setPriority(r.priority() == null ? 10 : r.priority());
                re.setRuleMode((r.ruleMode() == null || r.ruleMode().isBlank()) ? "ORG_SCOPE" : r.ruleMode().trim().toUpperCase(Locale.ROOT));
                re.setDataScope((r.dataScope() == null || r.dataScope().isBlank()) ? "3" : r.dataScope().trim());
                re.setOrgColumn((r.orgColumn() == null || r.orgColumn().isBlank()) ? "org_id" : r.orgColumn().trim());
                re.setUserColumn((r.userColumn() == null || r.userColumn().isBlank()) ? "id" : r.userColumn().trim());
                re.setCustomOrgIds((r.customOrgIds() == null || r.customOrgIds().isBlank()) ? "[]" : r.customOrgIds().trim());
                re.setConditionsJson((r.conditionsJson() == null || r.conditionsJson().isBlank()) ? "[]" : r.conditionsJson().trim());
                re.setDisabled(Boolean.TRUE.equals(r.disabled()));
                ruleMapper.insert(re);
            }
        }
        return loadFullConfig(tabId);
    }

    @Transactional(rollbackFor = Exception.class)
    public LstabFullConfig copy(String id) {
        LstabFullConfig src = loadFullConfig(id);
        String suffix = String.valueOf(System.currentTimeMillis() % 10000);
        LstabFullConfig cloned = new LstabFullConfig(
                null,
                src.listCode() + "_copy_" + suffix,
                src.listName() + "（副本）",
                src.resId(),
                src.rowKey(), src.showSearch(), src.queryCols(), src.showIndex(),
                src.showSelection(), src.showPager(), src.pageSize(), src.pageSizes(),
                src.defaultSortField(), src.defaultSortOrder(), src.enableExport(),
                src.allowWrite(), src.showSummary(),
                src.operColWidth(), src.fixedOper(), false, false, src.remark(),
                src.columns(), src.queryFields(), src.filters(), src.actions(), src.rules()
        );
        return save(cloned);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        CmptLstabEntity entity = lstabMapper.selectById(id);
        if (entity == null) {
            return;
        }
        if (Boolean.TRUE.equals(entity.getBuiltin())) {
            throw new BusinessException(400, "系统内置列表模型不允许删除");
        }
        lstabMapper.deleteById(id);
        fieldMapper.delete(new LambdaQueryWrapper<CmptLstabFieldEntity>().eq(CmptLstabFieldEntity::getLstabId, id));
        filterMapper.delete(new LambdaQueryWrapper<CmptLstabFilterEntity>().eq(CmptLstabFilterEntity::getLstabId, id));
        actionMapper.delete(new LambdaQueryWrapper<CmptLstabActionEntity>().eq(CmptLstabActionEntity::getLstabId, id));
        ruleMapper.delete(new LambdaQueryWrapper<CmptLstabRuleEntity>().eq(CmptLstabRuleEntity::getLstabId, id));
    }

    @EventListener
    public void onRoleDeleted(RoleDeletedEvent event) {
        if (event == null || event.roleId() == null || event.roleId().isBlank()) {
            return;
        }
        ruleMapper.delete(new LambdaQueryWrapper<CmptLstabRuleEntity>().eq(CmptLstabRuleEntity::getRoleId, event.roleId()));
    }

    private void saveFields(String lstabId, String usage, List<LstabFieldDto> list) {
        if (list == null) return;
        int idx = 1;
        for (LstabFieldDto f : list) {
            if (f.fieldName() == null || f.fieldName().isBlank()) continue;
            CmptLstabFieldEntity fe = new CmptLstabFieldEntity();
            fe.setLstabId(lstabId);
            fe.setFieldUsage(usage);
            fe.setFieldName(f.fieldName().trim());
            fe.setLabel((f.label() == null || f.label().isBlank()) ? f.fieldName().trim() : f.label().trim());
            fe.setVisible(!Boolean.FALSE.equals(f.visible()));
            fe.setSortNo(f.sortNo() == null ? idx : f.sortNo());
            fe.setWidth(f.width() == null ? "" : f.width().trim());
            fe.setMinWidth(f.minWidth() == null ? "" : f.minWidth().trim());
            fe.setAlign((f.align() == null || f.align().isBlank()) ? "left" : f.align().trim());
            fe.setFixed(f.fixed() == null ? "" : f.fixed().trim());
            fe.setSortable(Boolean.TRUE.equals(f.sortable()));
            fe.setExportable(!Boolean.FALSE.equals(f.exportable()));
            fe.setRenderType((f.renderType() == null || f.renderType().isBlank()) ? "TEXT" : f.renderType().trim().toUpperCase(Locale.ROOT));
            fe.setDictType(f.dictType() == null ? "" : f.dictType().trim());
            fe.setStaticOptions(f.staticOptions() == null ? "" : f.staticOptions().trim());
            fe.setFormatExpr(f.formatExpr() == null ? "" : f.formatExpr().trim());
            fe.setQueryOp((f.queryOp() == null || f.queryOp().isBlank()) ? "LIKE" : f.queryOp().trim().toUpperCase(Locale.ROOT));
            fe.setControlType((f.controlType() == null || f.controlType().isBlank()) ? "INPUT" : f.controlType().trim().toUpperCase(Locale.ROOT));
            fe.setDefaultValue(f.defaultValue() == null ? "" : f.defaultValue().trim());
            fe.setPlaceholder(f.placeholder() == null ? "" : f.placeholder().trim());
            fe.setExtraProps(f.extraProps() == null ? "" : f.extraProps().trim());
            fe.setSummaryType(f.summaryType() == null ? "" : f.summaryType().trim().toUpperCase(Locale.ROOT));
            fe.setDetailVisible(!Boolean.FALSE.equals(f.detailVisible()));
            fe.setFormVisible(Boolean.TRUE.equals(f.formVisible()));
            fe.setFormRequired(Boolean.TRUE.equals(f.formRequired()));
            fe.setFormReadonly(Boolean.TRUE.equals(f.formReadonly()));
            fe.setFormControlType((f.formControlType() == null || f.formControlType().isBlank())
                    ? "INPUT" : f.formControlType().trim().toUpperCase(Locale.ROOT));
            fieldMapper.insert(fe);
            idx++;
        }
    }

    private void checkCodeUnique(String code, String excludeId) {
        LambdaQueryWrapper<CmptLstabEntity> qw = new LambdaQueryWrapper<CmptLstabEntity>()
                .eq(CmptLstabEntity::getListCode, code);
        if (excludeId != null) {
            qw.ne(CmptLstabEntity::getId, excludeId);
        }
        Long dup = lstabMapper.selectCount(qw);
        if (dup != null && dup > 0) {
            throw new BusinessException("列表标识已存在：" + code);
        }
    }
}
