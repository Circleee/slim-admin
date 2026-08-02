package com.slimadmin.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.system.domain.SysPostEntity;
import com.slimadmin.system.domain.SysUserPostEntity;
import com.slimadmin.system.mapper.SysPostMapper;
import com.slimadmin.system.mapper.SysUserPostMapper;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 岗位管理服务（CRUD、选项查询、关联用户保护）
 */
@Service
@RequiredArgsConstructor
public class SysPostService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final SysPostMapper postMapper;
    private final SysUserPostMapper userPostMapper;

    public record PostRecord(
            String id,
            String postCode,
            String postName,
            int sortNo,
            boolean disabled,
            String remark,
            long userCount,
            String createTime
    ) {}

    public record PostOption(String id, String postCode, String postName, boolean disabled) {}

    public record PostSaveRequest(
            String id,
            @NotBlank(message = "岗位编码不能为空") String postCode,
            @NotBlank(message = "岗位名称不能为空") String postName,
            Integer sortNo,
            Boolean disabled,
            String remark
    ) {}

    public PageResult<PostRecord> pagePosts(
            String postCode,
            String postName,
            Boolean disabled,
            long pageNum,
            long pageSize
    ) {
        LambdaQueryWrapper<SysPostEntity> qw = new LambdaQueryWrapper<>();
        if (postCode != null && !postCode.isBlank()) {
            qw.like(SysPostEntity::getPostCode, postCode.trim());
        }
        if (postName != null && !postName.isBlank()) {
            qw.like(SysPostEntity::getPostName, postName.trim());
        }
        if (disabled != null) {
            qw.eq(SysPostEntity::getDisabled, disabled);
        }
        qw.orderByAsc(SysPostEntity::getSortNo).orderByAsc(SysPostEntity::getId);

        Page<SysPostEntity> page = postMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        List<SysPostEntity> entities = page.getRecords();
        if (entities.isEmpty()) {
            return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), List.of());
        }

        List<String> postIds = entities.stream().map(SysPostEntity::getId).toList();
        Map<String, Long> userCountMap = new HashMap<>();
        userPostMapper.selectList(
                new LambdaQueryWrapper<SysUserPostEntity>().in(SysUserPostEntity::getPostId, postIds)
        ).forEach(link -> userCountMap.merge(link.getPostId(), 1L, Long::sum));

        List<PostRecord> records = entities.stream().map(e -> new PostRecord(
                e.getId(),
                e.getPostCode(),
                e.getPostName(),
                e.getSortNo() == null ? 0 : e.getSortNo(),
                Boolean.TRUE.equals(e.getDisabled()),
                e.getRemark() == null ? "" : e.getRemark(),
                userCountMap.getOrDefault(e.getId(), 0L),
                e.getCreateTime() == null ? "" : e.getCreateTime().format(DT_FMT)
        )).toList();

        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(), records);
    }

    public List<PostOption> listOptions() {
        return postMapper.selectList(
                new LambdaQueryWrapper<SysPostEntity>()
                        .orderByAsc(SysPostEntity::getSortNo)
                        .orderByAsc(SysPostEntity::getId)
        ).stream().map(e -> new PostOption(
                e.getId(),
                e.getPostCode(),
                e.getPostName(),
                Boolean.TRUE.equals(e.getDisabled())
        )).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public PostRecord savePost(PostSaveRequest req) {
        String code = req.postCode().trim();
        Long dup = postMapper.selectCount(
                new LambdaQueryWrapper<SysPostEntity>().eq(SysPostEntity::getPostCode, code)
        );
        if (dup != null && dup > 0) {
            throw new BusinessException(400, "岗位编码已存在：" + code);
        }
        SysPostEntity entity = new SysPostEntity();
        entity.setPostCode(code);
        entity.setPostName(req.postName().trim());
        entity.setSortNo(req.sortNo() == null ? 10 : req.sortNo());
        entity.setDisabled(Boolean.TRUE.equals(req.disabled()));
        entity.setRemark(req.remark() == null ? "" : req.remark().trim());
        postMapper.insert(entity);
        return toRecord(entity, 0L);
    }

    @Transactional(rollbackFor = Exception.class)
    public PostRecord updatePost(PostSaveRequest req) {
        if (req.id() == null || req.id().isBlank()) {
            throw new BusinessException(400, "岗位 ID 不能为空");
        }
        SysPostEntity existing = postMapper.selectById(req.id());
        if (existing == null) {
            throw new BusinessException(404, "岗位不存在");
        }
        String code = req.postCode().trim();
        Long dup = postMapper.selectCount(
                new LambdaQueryWrapper<SysPostEntity>()
                        .eq(SysPostEntity::getPostCode, code)
                        .ne(SysPostEntity::getId, existing.getId())
        );
        if (dup != null && dup > 0) {
            throw new BusinessException(400, "岗位编码已被占用：" + code);
        }
        existing.setPostCode(code);
        existing.setPostName(req.postName().trim());
        if (req.sortNo() != null) existing.setSortNo(req.sortNo());
        if (req.disabled() != null) existing.setDisabled(req.disabled());
        if (req.remark() != null) existing.setRemark(req.remark().trim());
        postMapper.updateById(existing);

        Long userCount = userPostMapper.selectCount(
                new LambdaQueryWrapper<SysUserPostEntity>().eq(SysUserPostEntity::getPostId, existing.getId())
        );
        return toRecord(existing, userCount == null ? 0L : userCount);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deletePost(String id) {
        SysPostEntity existing = postMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "岗位不存在");
        }
        Long bound = userPostMapper.selectCount(
                new LambdaQueryWrapper<SysUserPostEntity>().eq(SysUserPostEntity::getPostId, id)
        );
        if (bound != null && bound > 0) {
            throw new BusinessException(400, "该岗位已分配给 " + bound + " 名用户，请先解除关联后再删除");
        }
        postMapper.deleteById(id);
    }

    private PostRecord toRecord(SysPostEntity e, long userCount) {
        return new PostRecord(
                e.getId(),
                e.getPostCode(),
                e.getPostName(),
                e.getSortNo() == null ? 0 : e.getSortNo(),
                Boolean.TRUE.equals(e.getDisabled()),
                e.getRemark() == null ? "" : e.getRemark(),
                userCount,
                e.getCreateTime() == null ? "" : e.getCreateTime().format(DT_FMT)
        );
    }
}
