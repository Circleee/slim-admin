package com.slimadmin.supervise.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 监督规则豁免白名单（按规则 + 业务主键免打扰）
 */
@Data
@TableName("sup_whitelist")
public class SupWhitelistEntity {
    @TableId(type = IdType.ASSIGN_ID)
    private String id;
    private String ruleId;
    private String pkValue;
    private String reason;
    private LocalDateTime expireTime;
    private String createBy;
    private LocalDateTime createTime;
}
