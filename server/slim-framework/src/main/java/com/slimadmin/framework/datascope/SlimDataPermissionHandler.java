package com.slimadmin.framework.datascope;

import com.baomidou.mybatisplus.extension.plugins.handler.MultiDataPermissionHandler;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.StringValue;
import net.sf.jsqlparser.expression.operators.conditional.OrExpression;
import net.sf.jsqlparser.expression.operators.relational.EqualsTo;
import net.sf.jsqlparser.expression.operators.relational.InExpression;
import net.sf.jsqlparser.expression.operators.relational.ParenthesedExpressionList;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;

import java.util.ArrayList;
import java.util.List;

/**
 * MyBatis-Plus 多表数据权限处理器
 */
public class SlimDataPermissionHandler implements MultiDataPermissionHandler {

    @Override
    public Expression getSqlSegment(Table table, Expression where, String mappedStatementId) {
        DataScopeContext.ActiveScope active = DataScopeContext.get();
        if (active == null || active.policy() == null || active.policy().allAccess()) {
            return null;
        }
        DataScope anno = active.annotation();
        String targetTable = anno.table();
        if (targetTable != null && !targetTable.isBlank()) {
            String actualName = table.getName() == null ? "" : table.getName().replace("\"", "");
            if (!actualName.equalsIgnoreCase(targetTable) && !actualName.toLowerCase().endsWith("." + targetTable.toLowerCase())) {
                return null;
            }
        }

        DataScopePolicy policy = active.policy();
        List<Expression> branches = new ArrayList<>();

        if (policy.allowedOrgIds() != null && !policy.allowedOrgIds().isEmpty() && !anno.orgColumn().isBlank()) {
            Column orgCol = table.getAlias() != null
                    ? new Column(table.getAlias().getName() + "." + anno.orgColumn())
                    : new Column(anno.orgColumn());
            List<Expression> vals = policy.allowedOrgIds().stream()
                    .<Expression>map(StringValue::new)
                    .toList();
            InExpression inExpr = new InExpression();
            inExpr.setLeftExpression(orgCol);
            inExpr.setRightExpression(new ParenthesedExpressionList<>(vals));
            branches.add(inExpr);
        }

        if (policy.selfAllowed() && policy.currentUserId() != null && !policy.currentUserId().isBlank()
                && !anno.userColumn().isBlank()) {
            Column userCol = table.getAlias() != null
                    ? new Column(table.getAlias().getName() + "." + anno.userColumn())
                    : new Column(anno.userColumn());
            if ("create_by".equalsIgnoreCase(anno.userColumn())
                    && policy.currentUsername() != null && !policy.currentUsername().isBlank()
                    && !policy.currentUsername().equals(policy.currentUserId())) {
                InExpression inExpr = new InExpression();
                inExpr.setLeftExpression(userCol);
                inExpr.setRightExpression(new ParenthesedExpressionList<>(List.of(
                        new StringValue(policy.currentUserId()),
                        new StringValue(policy.currentUsername())
                )));
                branches.add(inExpr);
            } else {
                EqualsTo eq = new EqualsTo(userCol, new StringValue(policy.currentUserId()));
                branches.add(eq);
            }
        }

        if (branches.isEmpty()) {
            // 无任何数据范围权限时返回恒假条件 1 = 0
            return new EqualsTo(new LongValue(1), new LongValue(0));
        }
        if (branches.size() == 1) {
            return branches.get(0);
        }
        return new ParenthesedExpressionList<>(new OrExpression(branches.get(0), branches.get(1)));
    }
}
