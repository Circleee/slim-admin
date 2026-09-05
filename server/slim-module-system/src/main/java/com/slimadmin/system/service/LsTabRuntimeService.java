package com.slimadmin.system.service;

import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.system.domain.CmptLstabEntity;
import com.slimadmin.system.domain.SysRoleEntity;
import com.slimadmin.system.service.LsTabSchemaResolver.QuerySchema;
import com.slimadmin.system.service.LsTabSqlBuilder.PreparedQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 低代码列表（ls-tab）运行态门面服务（委托给 LsTabSchemaResolver / LsTabSqlBuilder / LsTabExportService）
 */
@Service
@RequiredArgsConstructor
public class LsTabRuntimeService {

    private final LsTabSchemaResolver schemaResolver;
    private final LsTabSqlBuilder sqlBuilder;
    private final LsTabExportService exportService;
    private final SysUserMapper userMapper;

    public record StaticOption(String label, String value, String tagType) {}

    public record RuntimeColumn(
            String fieldName,
            String label,
            boolean visible,
            String width,
            String minWidth,
            String align,
            String fixed,
            boolean sortable,
            boolean exportable,
            String renderType,
            String dictType,
            List<StaticOption> staticOptions,
            String formatExpr,
            String summaryType,
            boolean detailVisible,
            boolean formVisible,
            boolean formRequired,
            boolean formReadonly,
            String formControlType,
            String defaultValue,
            String placeholder,
            String extraProps
    ) {}

    public record RuntimeQueryField(
            String fieldName,
            String label,
            boolean visible,
            String queryOp,
            String controlType,
            String dictType,
            List<StaticOption> staticOptions,
            String defaultValue,
            String placeholder
    ) {}

    public record RuntimeFilterItem(
            String id,
            String groupName,
            String label,
            boolean isDefault
    ) {}

    public record RuntimeAction(
            String id,
            String actionCode,
            String actionName,
            String position,
            String btnType,
            String icon,
            String actionType,
            String actionTarget,
            String confirmText
    ) {}

    public record RuntimeConfig(
            String id,
            String listCode,
            String listName,
            String resType,
            String rowKey,
            boolean showSearch,
            int queryCols,
            boolean showIndex,
            boolean showSelection,
            boolean showPager,
            int pageSize,
            List<Integer> pageSizes,
            String defaultSortField,
            String defaultSortOrder,
            boolean enableExport,
            boolean allowWrite,
            boolean showSummary,
            int operColWidth,
            boolean fixedOper,
            List<RuntimeColumn> columns,
            List<RuntimeQueryField> queryFields,
            List<RuntimeFilterItem> quickFilters,
            List<RuntimeAction> toolbarActions,
            List<RuntimeAction> rowActions
    ) {}

    public record RuntimeDataResult(
            long total,
            long pageNum,
            long pageSize,
            List<Map<String, Object>> records,
            Map<String, Object> summary
    ) {}

    public record RuntimeQueryRequest(
            String listCode,
            long pageNum,
            long pageSize,
            Map<String, Object> queryParams,
            List<String> filterIds,
            String sortField,
            String sortOrder,
            Map<String, Object> extraParams
    ) {}

    public record FilterCondition(String field, String op, Object value) {}

    public record DataScopeEvalResult(
            boolean bypassed,
            boolean denyAll,
            List<String> matchedRuleNames,
            String summary
    ) {}

    public record RuleSimulateResult(
            String userId,
            String username,
            String realName,
            String orgName,
            List<String> roleNames,
            boolean bypassed,
            boolean denyAll,
            List<String> matchedRuleNames,
            String summary,
            long visibleTotal,
            List<Map<String, Object>> sampleRows
    ) {}

    public record ExcelExportPayload(String sheetName, byte[] bytes) {}

    public RuntimeConfig getRuntimeConfig(String listCode) {
        return schemaResolver.buildRuntimeConfig(listCode);
    }

    public RuntimeDataResult queryData(RuntimeQueryRequest req) {
        CmptLstabEntity tab = schemaResolver.loadActiveLstab(req.listCode());
        schemaResolver.assertCanAccessLstab(tab);
        QuerySchema schema = schemaResolver.loadQuerySchema(tab, false);
        PreparedQuery prepared = sqlBuilder.prepareQuery(
                schema, req.queryParams(), req.filterIds(), req.sortField(), req.sortOrder(), req.extraParams(), null
        );
        long total = sqlBuilder.countTotal(prepared);
        Map<String, Object> summary = Boolean.TRUE.equals(tab.getShowSummary())
                ? sqlBuilder.executeSummary(prepared, schema.colFields(), schema.allowedCols())
                : Map.of();
        long pageNum = Math.max(1L, req.pageNum() <= 0 ? 1L : req.pageNum());
        long pageSize = Boolean.FALSE.equals(tab.getShowPager())
                ? 500L
                : Math.min(500L, Math.max(1L, req.pageSize() <= 0 ? (tab.getPageSize() == null ? 20L : tab.getPageSize()) : req.pageSize()));
        long offset = (pageNum - 1L) * pageSize;
        List<Map<String, Object>> rows = sqlBuilder.executePagedRows(prepared, schema.colFields(), pageSize, offset);
        return new RuntimeDataResult(total, pageNum, pageSize, rows, summary);
    }

    public ExcelExportPayload exportExcel(RuntimeQueryRequest req) {
        return exportService.exportExcel(req);
    }

    public byte[] exportCsv(RuntimeQueryRequest req) {
        return exportService.exportCsv(req);
    }

    /**
     * 设计态模拟验权：以指定用户身份运行列表数据权限规则，返回命中的规则与可见数据样本
     */
    public RuleSimulateResult simulateRules(String lstabId, String targetUserId) {
        if (targetUserId == null || targetUserId.isBlank()) {
            throw new BusinessException("请选择需要模拟验权的用户");
        }
        CmptLstabEntity tab = schemaResolver.loadLstabById(lstabId);
        SysUserEntity targetUser = userMapper.selectById(targetUserId.trim());
        if (targetUser == null) {
            throw new BusinessException("模拟用户不存在");
        }

        List<SysRoleEntity> roles = schemaResolver.loadUserActiveRoles(targetUser.getId());
        List<String> roleNames = roles.stream().map(SysRoleEntity::getRoleName).toList();
        QuerySchema schema = schemaResolver.loadQuerySchema(tab, false);
        PreparedQuery prepared = sqlBuilder.prepareQuery(
                schema, null, null, null, null, null, targetUser
        );

        long total = sqlBuilder.countTotal(prepared);
        List<Map<String, Object>> sampleRows = sqlBuilder.executePagedRows(prepared, schema.colFields(), 5, null);
        DataScopeEvalResult eval = prepared.dataScopeEval();

        return new RuleSimulateResult(
                targetUser.getId(),
                targetUser.getUsername(),
                targetUser.getRealName(),
                targetUser.getOrgName() == null ? "" : targetUser.getOrgName(),
                roleNames,
                eval.bypassed(),
                eval.denyAll(),
                eval.matchedRuleNames(),
                eval.summary(),
                total,
                sampleRows
        );
    }

    public List<StaticOption> parseStaticOptions(String json) {
        return schemaResolver.parseStaticOptions(json);
    }
}
