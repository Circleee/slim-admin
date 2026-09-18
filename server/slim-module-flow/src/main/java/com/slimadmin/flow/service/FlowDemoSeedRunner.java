package com.slimadmin.flow.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.slimadmin.flow.domain.FaFlowDefExtEntity;
import com.slimadmin.flow.mapper.FaFlowDefExtMapper;
import com.slimadmin.flow.model.FlowTreeModels;
import com.slimadmin.flow.model.FlowTreeModels.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 首次启动自动初始化审批菜单归属与内置通用演示审批流（demo_leave_apply：员工请假审批）
 * 展示：多级审批 + 条件分支（days > 3 走复审，否则直接抄送） + 自动抄送节点
 */
@Slf4j
@ConditionalOnProperty(prefix = "warm-flow", name = "enabled", havingValue = "true")
@Component
@Order(20)
@RequiredArgsConstructor
public class FlowDemoSeedRunner implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;
    private final FaFlowDefExtMapper defExtMapper;
    private final FaFlowDefinitionService definitionService;

    @Override
    public void run(ApplicationArguments args) {
        try {
            ensureFlowMenusInAdmin();
        } catch (Exception e) {
            log.warn("恢复审批菜单归属跳过：{}", e.getMessage());
        }
        try {
            Long exists = defExtMapper.selectCount(new LambdaQueryWrapper<FaFlowDefExtEntity>()
                    .eq(FaFlowDefExtEntity::getFlowCode, "demo_leave_apply"));
            if (exists != null && exists > 0) {
                return;
            }
            seedDemoLeaveFlow();
            log.info("已自动初始化内置演示审批流：demo_leave_apply（员工请假审批）");
        } catch (Exception e) {
            log.warn("初始化内置演示审批流跳过：{}", e.getMessage());
        }
    }

    /** 审批模块启用时，确保审批中心（900~907）与审批组件帮助（808）挂载在主后台 admin 模块并启用 */
    private void ensureFlowMenusInAdmin() {
        jdbcTemplate.execute("""
                INSERT INTO sys_menu
                    (id, module_code, parent_id, menu_type, menu_name, path, icon, perm_code, sort_no, visible, disabled, deleted)
                VALUES
                    ('900',  'admin', '0',   'M', '审批中心', '/flow',                 'Stamp',       '',                   35, TRUE, FALSE, 0),
                    ('901',  'admin', '900', 'C', '发起申请', '/flow/start',           'Promotion',   'flow:center:start',   1, TRUE, FALSE, 0),
                    ('902',  'admin', '900', 'C', '我的待办', '/flow/todo',            'Bell',        'flow:center:todo',    2, TRUE, FALSE, 0),
                    ('903',  'admin', '900', 'C', '我的已办', '/flow/done',            'CircleCheck', 'flow:center:done',    3, TRUE, FALSE, 0),
                    ('904',  'admin', '900', 'C', '我发起的', '/flow/started',         'Tickets',     'flow:center:started', 4, TRUE, FALSE, 0),
                    ('905',  'admin', '900', 'C', '抄送我的', '/flow/cc',              'Message',     'flow:center:cc',      5, TRUE, FALSE, 0),
                    ('906',  'admin', '900', 'C', '流程模型', '/flow/manage/def',      'Share',       'flow:def:list',       6, TRUE, FALSE, 0),
                    ('9061', 'admin', '906', 'F', '新增流程', '',                      '',            'flow:def:add',        1, TRUE, FALSE, 0),
                    ('9062', 'admin', '906', 'F', '编辑设计', '',                      '',            'flow:def:edit',       2, TRUE, FALSE, 0),
                    ('9063', 'admin', '906', 'F', '发布版本', '',                      '',            'flow:def:publish',    3, TRUE, FALSE, 0),
                    ('9064', 'admin', '906', 'F', '删除流程', '',                      '',            'flow:def:delete',     4, TRUE, FALSE, 0),
                    ('907',  'admin', '900', 'C', '流程监控', '/flow/manage/instance', 'Odometer',    'flow:admin:list',     7, TRUE, FALSE, 0),
                    ('9071', 'admin', '907', 'F', '运维干预', '',                      '',            'flow:admin:operate',  1, TRUE, FALSE, 0),
                    ('808',  'admin', '800', 'C', '审批组件', '/help/flow',            'Stamp',       'cmpt:help:view',      7, TRUE, FALSE, 0)
                ON CONFLICT (id) DO NOTHING
                """);
        jdbcTemplate.execute("""
                UPDATE sys_menu
                SET module_code = 'admin', visible = TRUE, disabled = FALSE
                WHERE id IN ('900', '901', '902', '903', '904', '905', '906', '9061', '9062', '9063', '9064', '907', '9071')
                   OR path LIKE '/flow/%'
                """);
        jdbcTemplate.execute("""
                UPDATE sys_menu
                SET module_code = 'admin', parent_id = '800', visible = TRUE, disabled = FALSE
                WHERE id = '808' OR path = '/help/flow'
                """);
        jdbcTemplate.execute("""
                INSERT INTO sys_role_menu (role_id, menu_id)
                SELECT '1', id FROM sys_menu
                WHERE id IN ('900', '901', '902', '903', '904', '905', '906', '9061', '9062', '9063', '9064', '907', '9071', '808')
                ON CONFLICT (role_id, menu_id) DO NOTHING
                """);
        jdbcTemplate.execute("""
                INSERT INTO sys_role_menu (role_id, menu_id)
                SELECT '2', id FROM sys_menu
                WHERE id IN ('900', '901', '902', '903', '904', '905')
                ON CONFLICT (role_id, menu_id) DO NOTHING
                """);
    }

    private void seedDemoLeaveFlow() {
        FlowTreeNode end = new FlowTreeNode();
        end.setNodeCode("end");
        end.setNodeName("流程结束");
        end.setType("END");

        // 抄送节点 -> 抄送管理员（10001）
        FlowTreeNode cc = new FlowTreeNode();
        cc.setNodeCode("n_cc_hr");
        cc.setNodeName("抄送行政人事");
        cc.setType("CC");
        ApproverRuleItem ccRule = new ApproverRuleItem();
        ccRule.setOp("OR");
        ccRule.setType("USER");
        ccRule.setUserIds(new ArrayList<>(List.of("10001")));
        cc.setCcRules(new ArrayList<>(List.of(ccRule)));
        cc.setSendNotice(true);
        cc.setChildNode(end);

        // 条件分支 1：days > 3 -> 总部负责人复审（角色 1）
        FlowTreeNode directorApprove = new FlowTreeNode();
        directorApprove.setNodeCode("n_director");
        directorApprove.setNodeName("分管负责人复审");
        directorApprove.setType("APPROVE");
        directorApprove.setApproveMode("OR");
        directorApprove.setEmptyStrategy("ADMIN_FALLBACK");
        ApproverRuleItem dirRule = new ApproverRuleItem();
        dirRule.setOp("OR");
        dirRule.setType("ROLE");
        dirRule.setRoleIds(new ArrayList<>(List.of("1")));
        directorApprove.setApproverRules(new ArrayList<>(List.of(dirRule)));
        directorApprove.setButtons(FlowTreeModels.defaultButtons());

        FlowTreeNode brLong = new FlowTreeNode();
        brLong.setNodeCode("br_days_gt_3");
        brLong.setNodeName("请假超过 3 天");
        brLong.setType("CONDITION_BRANCH");
        brLong.setPriority(1);
        brLong.setIsDefault(false);
        ConditionGroup cg = new ConditionGroup();
        cg.setLogic("AND");
        ConditionRule cr = new ConditionRule();
        cr.setField("days");
        cr.setOp("GT");
        cr.setValue(3);
        cg.setRules(new ArrayList<>(List.of(cr)));
        brLong.setCondition(cg);
        brLong.setChildNode(directorApprove);

        // 条件分支 2：默认分支（<= 3 天直达抄送）
        FlowTreeNode brShort = new FlowTreeNode();
        brShort.setNodeCode("br_days_default");
        brShort.setNodeName("其他情况（3 天及以内）");
        brShort.setType("CONDITION_BRANCH");
        brShort.setPriority(2);
        brShort.setIsDefault(true);

        FlowTreeNode condGroup = new FlowTreeNode();
        condGroup.setNodeCode("gw_leave_days");
        condGroup.setNodeName("请假天数路由");
        condGroup.setType("CONDITION_GROUP");
        condGroup.setBranches(new ArrayList<>(List.of(brLong, brShort)));
        condGroup.setChildNode(cc);

        // 首节点：部门主管审批（角色 1，实际场景可配 STARTER_ORG + 经理角色）
        FlowTreeNode deptApprove = new FlowTreeNode();
        deptApprove.setNodeCode("n_dept_mgr");
        deptApprove.setNodeName("部门主管审批");
        deptApprove.setType("APPROVE");
        deptApprove.setApproveMode("OR");
        deptApprove.setEmptyStrategy("ADMIN_FALLBACK");
        ApproverRuleItem mgrRule = new ApproverRuleItem();
        mgrRule.setOp("OR");
        mgrRule.setType("ROLE");
        mgrRule.setRoleIds(new ArrayList<>(List.of("1")));
        deptApprove.setApproverRules(new ArrayList<>(List.of(mgrRule)));
        deptApprove.setButtons(FlowTreeModels.defaultButtons());
        deptApprove.setChildNode(condGroup);

        FlowTreeNode start = new FlowTreeNode();
        start.setNodeCode("start");
        start.setNodeName("发起请假申请");
        start.setType("START");
        start.setChildNode(deptApprove);

        FlowVarSchema v1 = new FlowVarSchema();
        v1.setKey("days");
        v1.setLabel("请假天数");
        v1.setType("number");

        FlowVarSchema v2 = new FlowVarSchema();
        v2.setKey("leaveType");
        v2.setLabel("请假类型");
        v2.setType("text");

        FaFlowDefinitionService.FlowDefDetail saved = definitionService.saveOrUpdate(
                new FaFlowDefinitionService.FlowDefSaveCmd(
                        null,
                        "demo_leave_apply",
                        "员工请假审批",
                        "fc_hr",
                        "",
                        "Calendar",
                        "#165DFF",
                        "{starterName}的请假申请",
                        "SUMMARY",
                        "",
                        List.of(v1, v2),
                        start,
                        Map.of("type", "ALL"),
                        "内置通用示例流程：3 天及以内主管审批后自动抄送行政；超过 3 天自动流转分管负责人复审"
                )
        );
        definitionService.publish(saved.defId());
    }
}
