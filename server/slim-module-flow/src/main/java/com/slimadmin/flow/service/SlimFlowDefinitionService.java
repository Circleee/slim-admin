package com.slimadmin.flow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.slimadmin.flow.domain.SlimFlowCategoryEntity;
import com.slimadmin.flow.domain.SlimFlowDefExtEntity;
import com.slimadmin.flow.domain.SlimFlowInstanceExtEntity;
import com.slimadmin.flow.engine.FlowTreeCompiler;
import com.slimadmin.flow.engine.SlimFlowExtHelper;
import com.slimadmin.flow.mapper.SlimFlowCategoryMapper;
import com.slimadmin.flow.mapper.SlimFlowDefExtMapper;
import com.slimadmin.flow.mapper.SlimFlowInstanceExtMapper;
import com.slimadmin.flow.model.FlowTreeModels;
import com.slimadmin.flow.model.FlowTreeModels.*;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.framework.web.PageResult;
import lombok.RequiredArgsConstructor;
import org.dromara.warm.flow.core.dto.DefJson;
import org.dromara.warm.flow.core.entity.Definition;
import org.dromara.warm.flow.core.enums.ActivityStatus;
import org.dromara.warm.flow.core.enums.PublishStatus;
import org.dromara.warm.flow.core.service.DefService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 流程分类、流程模型定义、设计与版本发版服务
 */
@ConditionalOnProperty(prefix = "warm-flow", name = "enabled", havingValue = "true")
@Service
@RequiredArgsConstructor
public class SlimFlowDefinitionService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final SlimFlowCategoryMapper categoryMapper;
    private final SlimFlowDefExtMapper defExtMapper;
    private final SlimFlowInstanceExtMapper instanceExtMapper;
    private final DefService defService;
    private final FlowTreeCompiler compiler;
    private final SlimFlowExtHelper extHelper;

    // ===== Records =====

    public record CategoryRecord(String id, String catCode, String catName, String icon, int sortNo, boolean disabled) {
        static CategoryRecord from(SlimFlowCategoryEntity e) {
            return new CategoryRecord(e.getId(), e.getCatCode(), e.getCatName(),
                    e.getIcon() == null ? "Folder" : e.getIcon(),
                    e.getSortNo() == null ? 10 : e.getSortNo(),
                    Boolean.TRUE.equals(e.getDisabled()));
        }
    }

    public record FlowDefSummary(
            String extId,
            @JsonSerialize(using = ToStringSerializer.class) Long defId,
            String flowCode,
            String flowName,
            String catId,
            String catName,
            String icon,
            String themeColor,
            String bizType,
            String bizRef,
            String version,
            int isPublish,
            int activityStatus,
            String remark,
            String updateTime
    ) {}

    public record FlowDefDetail(
            String extId,
            @JsonSerialize(using = ToStringSerializer.class) Long defId,
            String flowCode,
            String flowName,
            String catId,
            String appId,
            String icon,
            String themeColor,
            String titleTmpl,
            String bizType,
            String bizRef,
            String version,
            int isPublish,
            int activityStatus,
            List<FlowVarSchema> varSchema,
            FlowTreeNode uiTree,
            Map<String, Object> starterScope,
            String remark
    ) {}

    public record FlowDefSaveCmd(
            Long defId,
            String flowCode,
            String flowName,
            String catId,
            String appId,
            String icon,
            String themeColor,
            String titleTmpl,
            String bizType,
            String bizRef,
            List<FlowVarSchema> varSchema,
            FlowTreeNode uiTree,
            Map<String, Object> starterScope,
            String remark
    ) {}

    // ===== 流程分类 =====

    public List<CategoryRecord> listCategories(boolean includeDisabled) {
        LambdaQueryWrapper<SlimFlowCategoryEntity> qw = new LambdaQueryWrapper<SlimFlowCategoryEntity>()
                .eq(!includeDisabled, SlimFlowCategoryEntity::getDisabled, false)
                .orderByAsc(SlimFlowCategoryEntity::getSortNo, SlimFlowCategoryEntity::getId);
        return categoryMapper.selectList(qw).stream().map(CategoryRecord::from).toList();
    }

    public CategoryRecord saveCategory(String catCode, String catName, String icon, Integer sortNo, Boolean disabled) {
        if (catCode == null || catCode.isBlank() || catName == null || catName.isBlank()) {
            throw new BusinessException(400, "分类编码和分类名称不能为空");
        }
        Long dup = categoryMapper.selectCount(new LambdaQueryWrapper<SlimFlowCategoryEntity>()
                .eq(SlimFlowCategoryEntity::getCatCode, catCode.trim()));
        if (dup > 0) {
            throw new BusinessException(400, "分类编码已存在：" + catCode.trim());
        }
        SlimFlowCategoryEntity e = new SlimFlowCategoryEntity();
        e.setCatCode(catCode.trim());
        e.setCatName(catName.trim());
        e.setIcon(icon == null || icon.isBlank() ? "Folder" : icon.trim());
        e.setSortNo(sortNo == null ? 10 : sortNo);
        e.setDisabled(Boolean.TRUE.equals(disabled));
        categoryMapper.insert(e);
        return CategoryRecord.from(categoryMapper.selectById(e.getId()));
    }

    public CategoryRecord updateCategory(String id, String catName, String icon, Integer sortNo, Boolean disabled) {
        SlimFlowCategoryEntity existing = categoryMapper.selectById(id);
        if (existing == null) throw new BusinessException(404, "流程分类不存在");
        if (catName != null && !catName.isBlank()) existing.setCatName(catName.trim());
        if (icon != null && !icon.isBlank()) existing.setIcon(icon.trim());
        if (sortNo != null) existing.setSortNo(sortNo);
        if (disabled != null) existing.setDisabled(disabled);
        categoryMapper.updateById(existing);
        return CategoryRecord.from(categoryMapper.selectById(id));
    }

    public void deleteCategory(String id) {
        Long used = defExtMapper.selectCount(new LambdaQueryWrapper<SlimFlowDefExtEntity>()
                .eq(SlimFlowDefExtEntity::getCatId, id));
        if (used > 0) {
            throw new BusinessException(400, "该分类下仍有关联流程模型，请先移除关联后再删除");
        }
        categoryMapper.deleteById(id);
    }

    // ===== 流程定义与设计 =====

    public PageResult<FlowDefSummary> pageDefinitions(String flowName, String flowCode, String catId,
                                                      Integer isPublish, long pageNum, long pageSize) {
        // 每个 flowCode 默认展示最新版本（按 defId 倒序去重）
        LambdaQueryWrapper<SlimFlowDefExtEntity> qw = new LambdaQueryWrapper<SlimFlowDefExtEntity>()
                .like(flowName != null && !flowName.isBlank(), SlimFlowDefExtEntity::getFlowName, flowName == null ? null : flowName.trim())
                .like(flowCode != null && !flowCode.isBlank(), SlimFlowDefExtEntity::getFlowCode, flowCode == null ? null : flowCode.trim())
                .eq(catId != null && !catId.isBlank(), SlimFlowDefExtEntity::getCatId, catId)
                .orderByDesc(SlimFlowDefExtEntity::getDefId);
        List<SlimFlowDefExtEntity> allExts = defExtMapper.selectList(qw);
        Map<String, String> catNames = categoryMapper.selectList(null).stream()
                .collect(Collectors.toMap(SlimFlowCategoryEntity::getId, SlimFlowCategoryEntity::getCatName, (a, b) -> a));

        // 先按 isPublish 过滤，再对同一 flowCode 保留最新版本，避免最新草稿遮蔽同编码已发布版本
        Map<String, FlowDefSummary> latestByCode = new LinkedHashMap<>();
        for (SlimFlowDefExtEntity ext : allExts) {
            if (latestByCode.containsKey(ext.getFlowCode())) {
                continue;
            }
            Definition wfDef = defService.getById(ext.getDefId());
            if (wfDef == null) continue;
            int pub = wfDef.getIsPublish() == null ? 0 : wfDef.getIsPublish();
            if (isPublish != null && pub != isPublish) continue;
            latestByCode.put(ext.getFlowCode(), toSummary(ext, wfDef, catNames));
        }

        List<FlowDefSummary> merged = new ArrayList<>(latestByCode.values());

        long total = merged.size();
        int from = (int) Math.min((pageNum - 1) * pageSize, total);
        int to = (int) Math.min(from + pageSize, total);
        return PageResult.of(total, pageNum, pageSize, merged.subList(from, to));
    }

    public FlowDefDetail getDetail(Long defId) {
        Definition wfDef = defService.getById(defId);
        SlimFlowDefExtEntity ext = extHelper.getByDefId(defId);
        if (wfDef == null || ext == null) {
            throw new BusinessException(404, "流程定义不存在");
        }
        return new FlowDefDetail(
                ext.getId(),
                ext.getDefId(),
                ext.getFlowCode(),
                ext.getFlowName(),
                ext.getCatId(),
                ext.getAppId(),
                ext.getIcon(),
                ext.getThemeColor(),
                ext.getTitleTmpl(),
                ext.getBizType(),
                ext.getBizRef(),
                wfDef.getVersion(),
                wfDef.getIsPublish() == null ? 0 : wfDef.getIsPublish(),
                wfDef.getActivityStatus() == null ? 1 : wfDef.getActivityStatus(),
                extHelper.parseVarSchema(ext),
                extHelper.parseUiTree(ext),
                extHelper.parseJsonMap(ext.getStarterScopeJson()),
                ext.getRemark()
        );
    }

    public List<ValidationError> validateTree(FlowTreeNode uiTree) {
        return compiler.validate(uiTree);
    }

    @Transactional(rollbackFor = Exception.class)
    public FlowDefDetail saveOrUpdate(FlowDefSaveCmd cmd) {
        if (cmd.flowCode() == null || cmd.flowCode().isBlank() || cmd.flowName() == null || cmd.flowName().isBlank()) {
            throw new BusinessException(400, "流程编码和流程名称不能为空");
        }
        String code = cmd.flowCode().trim();
        String name = cmd.flowName().trim();
        FlowTreeNode uiTree = cmd.uiTree() != null ? cmd.uiTree() : buildDefaultUiTree();

        FlowTreeCompiler.CompiledFlow compiled = compiler.compile(code, name, cmd.catId(), uiTree);
        DefJson defJson = compiled.defJson();

        Definition targetDef;
        if (cmd.defId() == null) {
            // 新建流程编码校验唯一性
            List<Definition> existingList = defService.getByFlowCode(code);
            if (existingList != null && !existingList.isEmpty()) {
                throw new BusinessException(400, "流程编码已存在：" + code);
            }
            targetDef = defService.importDef(defJson);
        } else {
            Definition oldDef = defService.getById(cmd.defId());
            if (oldDef == null) {
                throw new BusinessException(404, "流程定义不存在");
            }
            boolean isPublished = Objects.equals(oldDef.getIsPublish(), PublishStatus.PUBLISHED.getKey());
            if (isPublished) {
                // 已发布版本不可原地破坏：生成全新草稿版本，保护历史在途实例
                targetDef = defService.importDef(defJson);
            } else {
                defJson.setId(oldDef.getId());
                defJson.setVersion(oldDef.getVersion());
                try {
                    defService.saveDef(defJson, false);
                } catch (Exception e) {
                    throw new BusinessException(400, "保存流程设计失败：" + e.getMessage());
                }
                targetDef = defService.getById(oldDef.getId());
            }
        }

        upsertExt(targetDef, cmd, uiTree, compiled);
        return getDetail(targetDef.getId());
    }

    @Transactional(rollbackFor = Exception.class)
    public FlowDefDetail publish(Long defId) {
        Definition wfDef = defService.getById(defId);
        SlimFlowDefExtEntity ext = extHelper.getByDefId(defId);
        if (wfDef == null || ext == null) {
            throw new BusinessException(404, "流程定义不存在");
        }
        FlowTreeNode tree = extHelper.parseUiTree(ext);
        List<ValidationError> errors = compiler.validate(tree);
        if (!errors.isEmpty()) {
            throw new BusinessException(400, "流程校验未通过：" + errors.get(0).nodeName() + " - " + errors.get(0).message());
        }
        // 重新编译确保最新节点与条件完整同步
        FlowTreeCompiler.CompiledFlow compiled = compiler.compile(ext.getFlowCode(), ext.getFlowName(), ext.getCatId(), tree);
        DefJson defJson = compiled.defJson();
        defJson.setId(wfDef.getId());
        defJson.setVersion(wfDef.getVersion());
        if (!Objects.equals(wfDef.getIsPublish(), PublishStatus.PUBLISHED.getKey())) {
            try {
                defService.saveDef(defJson, false);
            } catch (Exception e) {
                throw new BusinessException(400, "编译流程失败：" + e.getMessage());
            }
            ext.setNodeExtJson(extHelper.toJson(compiled.nodeExtMap()));
            ext.setEdgeCondJson(extHelper.toJson(compiled.edgeCondMap()));
            defExtMapper.updateById(ext);
        }

        // 先将同 flowCode 旧已发布版本下线，再发布当前版本
        try {
            Definition oldPub = defService.getPublishByFlowCode(ext.getFlowCode());
            if (oldPub != null && !Objects.equals(oldPub.getId(), defId)) {
                defService.unPublish(oldPub.getId());
            }
            defService.publish(defId);
        } catch (Exception e) {
            throw new BusinessException(400, "发布流程失败：" + e.getMessage());
        }
        return getDetail(defId);
    }

    @Transactional(rollbackFor = Exception.class)
    public FlowDefDetail copyDefinition(Long defId) {
        FlowDefDetail src = getDetail(defId);
        String newCode = src.flowCode() + "_copy_" + (System.currentTimeMillis() % 10000);
        return saveOrUpdate(new FlowDefSaveCmd(
                null, newCode, src.flowName() + "（副本）", src.catId(), src.appId(),
                src.icon(), src.themeColor(), src.titleTmpl(), src.bizType(), src.bizRef(),
                src.varSchema(), src.uiTree(), src.starterScope(), src.remark()
        ));
    }

    @Transactional(rollbackFor = Exception.class)
    public void toggleActivity(Long defId, boolean active) {
        if (active) {
            defService.active(defId);
        } else {
            defService.unActive(defId);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteDefinition(Long defId) {
        SlimFlowDefExtEntity ext = extHelper.getByDefId(defId);
        if (ext == null) throw new BusinessException(404, "流程定义不存在");
        Long runningCount = instanceExtMapper.selectCount(new LambdaQueryWrapper<SlimFlowInstanceExtEntity>()
                .eq(SlimFlowInstanceExtEntity::getFlowCode, ext.getFlowCode())
                .eq(SlimFlowInstanceExtEntity::getBizStatus, "RUNNING"));
        if (runningCount > 0) {
            throw new BusinessException(400, "该流程仍有 " + runningCount + " 条在途审批实例，无法删除");
        }
        List<SlimFlowDefExtEntity> allVersions = defExtMapper.selectList(
                new LambdaQueryWrapper<SlimFlowDefExtEntity>().eq(SlimFlowDefExtEntity::getFlowCode, ext.getFlowCode()));
        List<Long> defIds = allVersions.stream().map(SlimFlowDefExtEntity::getDefId).toList();
        if (!defIds.isEmpty()) {
            for (Long id : defIds) {
                Definition d = defService.getById(id);
                if (d != null && Objects.equals(d.getIsPublish(), PublishStatus.PUBLISHED.getKey())) {
                    defService.unPublish(id);
                }
            }
            defService.removeDef(defIds);
        }
        defExtMapper.delete(new LambdaQueryWrapper<SlimFlowDefExtEntity>()
                .eq(SlimFlowDefExtEntity::getFlowCode, ext.getFlowCode()));
    }

    public List<FlowDefSummary> listVersions(String flowCode) {
        List<SlimFlowDefExtEntity> exts = defExtMapper.selectList(new LambdaQueryWrapper<SlimFlowDefExtEntity>()
                .eq(SlimFlowDefExtEntity::getFlowCode, flowCode)
                .orderByDesc(SlimFlowDefExtEntity::getDefId));
        Map<String, String> catNames = categoryMapper.selectList(null).stream()
                .collect(Collectors.toMap(SlimFlowCategoryEntity::getId, SlimFlowCategoryEntity::getCatName, (a, b) -> a));
        List<FlowDefSummary> res = new ArrayList<>();
        for (SlimFlowDefExtEntity ext : exts) {
            Definition d = defService.getById(ext.getDefId());
            if (d != null) {
                res.add(toSummary(ext, d, catNames));
            }
        }
        return res;
    }

    private void upsertExt(Definition wfDef, FlowDefSaveCmd cmd, FlowTreeNode uiTree, FlowTreeCompiler.CompiledFlow compiled) {
        SlimFlowDefExtEntity ext = extHelper.getByDefId(wfDef.getId());
        boolean isNew = (ext == null);
        if (isNew) {
            ext = new SlimFlowDefExtEntity();
            ext.setDefId(wfDef.getId());
        }
        ext.setFlowCode(cmd.flowCode().trim());
        ext.setFlowName(cmd.flowName().trim());
        ext.setCatId(cmd.catId() == null ? "" : cmd.catId().trim());
        ext.setAppId(cmd.appId() == null ? "" : cmd.appId().trim());
        ext.setIcon(cmd.icon() == null || cmd.icon().isBlank() ? "Stamp" : cmd.icon().trim());
        ext.setThemeColor(cmd.themeColor() == null || cmd.themeColor().isBlank() ? "#165DFF" : cmd.themeColor().trim());
        ext.setTitleTmpl(cmd.titleTmpl() == null || cmd.titleTmpl().isBlank()
                ? "{starterName}发起的{flowName}" : cmd.titleTmpl().trim());
        ext.setBizType(cmd.bizType() == null || cmd.bizType().isBlank() ? "SUMMARY" : cmd.bizType().trim());
        ext.setBizRef(cmd.bizRef() == null ? "" : cmd.bizRef().trim());
        ext.setVarSchemaJson(extHelper.toJson(cmd.varSchema() == null ? List.of() : cmd.varSchema()));
        ext.setUiJson(extHelper.toJson(uiTree));
        ext.setNodeExtJson(extHelper.toJson(compiled.nodeExtMap()));
        ext.setEdgeCondJson(extHelper.toJson(compiled.edgeCondMap()));
        ext.setStarterScopeJson(extHelper.toJson(cmd.starterScope() == null ? Map.of("type", "ALL") : cmd.starterScope()));
        ext.setRemark(cmd.remark() == null ? "" : cmd.remark().trim());
        if (isNew) {
            defExtMapper.insert(ext);
        } else {
            defExtMapper.updateById(ext);
        }
    }

    private FlowDefSummary toSummary(SlimFlowDefExtEntity ext, Definition wfDef, Map<String, String> catNames) {
        return new FlowDefSummary(
                ext.getId(),
                ext.getDefId(),
                ext.getFlowCode(),
                ext.getFlowName(),
                ext.getCatId(),
                catNames.getOrDefault(ext.getCatId(), "未分类"),
                ext.getIcon() == null ? "Stamp" : ext.getIcon(),
                ext.getThemeColor() == null ? "#165DFF" : ext.getThemeColor(),
                ext.getBizType() == null ? "SUMMARY" : ext.getBizType(),
                ext.getBizRef() == null ? "" : ext.getBizRef(),
                wfDef.getVersion() == null ? "1" : wfDef.getVersion(),
                wfDef.getIsPublish() == null ? 0 : wfDef.getIsPublish(),
                wfDef.getActivityStatus() == null ? ActivityStatus.ACTIVITY.getKey() : wfDef.getActivityStatus(),
                ext.getRemark() == null ? "" : ext.getRemark(),
                ext.getUpdateTime() == null ? "" : ext.getUpdateTime().format(DT_FMT)
        );
    }

    public static FlowTreeNode buildDefaultUiTree() {
        FlowTreeNode end = new FlowTreeNode();
        end.setNodeCode("end");
        end.setNodeName("流程结束");
        end.setType("END");

        FlowTreeNode approve = new FlowTreeNode();
        approve.setNodeCode("n_approve_1");
        approve.setNodeName("负责人审批");
        approve.setType("APPROVE");
        approve.setApproveMode("OR");
        approve.setEmptyStrategy("ADMIN_FALLBACK");
        ApproverRuleItem r = new ApproverRuleItem();
        r.setOp("OR");
        r.setType("ROLE");
        r.setRoleIds(new ArrayList<>(List.of("1")));
        approve.setApproverRules(new ArrayList<>(List.of(r)));
        approve.setButtons(FlowTreeModels.defaultButtons());
        approve.setChildNode(end);

        FlowTreeNode start = new FlowTreeNode();
        start.setNodeCode("start");
        start.setNodeName("发起申请");
        start.setType("START");
        start.setChildNode(approve);
        return start;
    }
}
