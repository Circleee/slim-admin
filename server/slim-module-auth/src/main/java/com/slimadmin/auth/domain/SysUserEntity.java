package com.slimadmin.auth.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_user")
public class SysUserEntity extends BaseEntity {

    private String username;
    private String realName;
    private String employeeNo;
    private String idCard;
    private String phone;
    private String email;
    private String passwordHash;
    private String orgId;
    private String orgCode;
    private String orgName;
    private String gender;
    private String avatar;
    private Boolean external;
    private Boolean disabled;
    private String remark;
    private LocalDateTime expireTime;
}
