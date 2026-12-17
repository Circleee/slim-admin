package com.slimadmin.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.slimadmin.system.domain.SysOrgEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface SysOrgMapper extends BaseMapper<SysOrgEntity> {

    record OrgUserStatRow(String orgId, String orgName, long userCount, long activeCount) {}

    @Select("""
            SELECT
                COALESCE(NULLIF(TRIM(u.org_id), ''), 'unassigned') AS orgId,
                COALESCE(
                    MAX(o.org_name),
                    MAX(NULLIF(TRIM(u.org_name), '')),
                    '未分配机构'
                ) AS orgName,
                COUNT(1) AS userCount,
                SUM(CASE WHEN COALESCE(u.disabled, FALSE) = FALSE THEN 1 ELSE 0 END) AS activeCount
            FROM sys_user u
            LEFT JOIN sys_org o ON o.id = u.org_id AND o.deleted = 0
            WHERE u.deleted = 0
            GROUP BY COALESCE(NULLIF(TRIM(u.org_id), ''), 'unassigned')
            ORDER BY userCount DESC, orgName ASC
            LIMIT #{limit}
            """)
    List<OrgUserStatRow> selectOrgUserStats(@Param("limit") int limit);
}
