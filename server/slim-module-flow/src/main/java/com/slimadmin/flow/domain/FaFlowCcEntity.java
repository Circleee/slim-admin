package com.slimadmin.flow.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("fa_flow_cc")
public class FaFlowCcEntity implements Serializable {

    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    private Long instanceId;
    private String nodeCode;
    private String nodeName;
    private String userId;
    private String userName;
    private Boolean isRead;
    private LocalDateTime readTime;
    private LocalDateTime createTime;

    @TableLogic(value = "0", delval = "1")
    private Integer deleted;
}
