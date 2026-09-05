package com.slimadmin.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 列表模型行级数据权限规则
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("cmpt_lstab_rule")
public class CmptLstabRuleEntity extends BaseEntity {

    private String lstabId;
    private String ruleName;
    /** 适用角色 ID，空串表示默认兜底规则 */
    private String roleId;
    /** 优先级（数值越大越优先） */
    private Integer priority;
    /** 规则模式：ORG_SCOPE（机构范围） / CONDITIONS（结构化条件） */
    private String ruleMode;
    /** 机构数据范围：1全部 2自定机构 3本机构 4本机构及以下 5仅本人 */
    private String dataScope;
    /** 机构关联列名（如 org_id） */
    private String orgColumn;
    /** 本人关联列名（如 id / create_by） */
    private String userColumn;
    /** 自定机构 ID 列表 JSON */
    private String customOrgIds;
    /** 结构化条件 JSON */
    private String conditionsJson;
    private Boolean disabled;
}
