package com.slimadmin.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 通知通道配置实体
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_notify_channel")
public class SysNotifyChannelEntity extends BaseEntity {

    private String channelCode;
    private String channelName;
    private String channelType;
    private String configJson;
    private Boolean enabled;
    private Boolean isDefault;
    private Boolean builtin;
    private String remark;
}
