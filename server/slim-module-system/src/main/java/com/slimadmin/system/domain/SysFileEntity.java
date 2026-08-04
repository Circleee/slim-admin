package com.slimadmin.system.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.slimadmin.framework.domain.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_file")
public class SysFileEntity extends BaseEntity {
    private String originalName;
    private String objectKey;
    private String storageType;
    private String contentType;
    private Long fileSize;
    private String fileUrl;
    private String category;
}
