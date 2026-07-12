package com.slimadmin.auth.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.slimadmin.auth.domain.SysUserEntity;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface SysUserMapper extends BaseMapper<SysUserEntity> {
}
