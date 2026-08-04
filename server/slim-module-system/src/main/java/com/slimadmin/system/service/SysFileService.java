package com.slimadmin.system.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.framework.storage.FileStorageService;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.system.domain.SysFileEntity;
import com.slimadmin.system.mapper.SysFileMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 通用文件存储与元数据管理服务
 */
@Service
@RequiredArgsConstructor
public class SysFileService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter PATH_FMT = DateTimeFormatter.ofPattern("yyyy/MM");
    private static final Set<String> ALLOWED_EXTS = Set.of(
            "png", "jpg", "jpeg", "gif", "webp",
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
            "txt", "csv", "json", "zip", "md"
    );
    private static final Set<String> IMAGE_EXTS = Set.of("png", "jpg", "jpeg", "gif", "webp");
    private static final Map<String, String> SAFE_EXT_MEDIA_TYPES = Map.ofEntries(
            Map.entry("png", "image/png"),
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"),
            Map.entry("gif", "image/gif"),
            Map.entry("webp", "image/webp"),
            Map.entry("pdf", "application/pdf"),
            Map.entry("doc", "application/msword"),
            Map.entry("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Map.entry("xls", "application/vnd.ms-excel"),
            Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            Map.entry("ppt", "application/vnd.ms-powerpoint"),
            Map.entry("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
            Map.entry("txt", "text/plain; charset=utf-8"),
            Map.entry("csv", "text/csv; charset=utf-8"),
            Map.entry("json", "application/json; charset=utf-8"),
            Map.entry("md", "text/plain; charset=utf-8"),
            Map.entry("zip", "application/zip")
    );

    private final SysFileMapper fileMapper;
    private final SysUserMapper userMapper;
    private final FileStorageService storageService;
    private final SystemCacheService cacheService;

    public record FileRecord(
            String id,
            String originalName,
            String objectKey,
            String storageType,
            String contentType,
            long fileSize,
            String fileUrl,
            String category,
            String createBy,
            String createTime
    ) {
        static FileRecord from(SysFileEntity e) {
            return new FileRecord(
                    e.getId(),
                    e.getOriginalName(),
                    e.getObjectKey(),
                    e.getStorageType(),
                    e.getContentType() == null ? "" : e.getContentType(),
                    e.getFileSize() == null ? 0L : e.getFileSize(),
                    e.getFileUrl(),
                    e.getCategory() == null ? "general" : e.getCategory(),
                    e.getCreateBy() == null ? "" : e.getCreateBy(),
                    e.getCreateTime() == null ? "" : e.getCreateTime().format(DT_FMT)
            );
        }
    }

    public record RawFilePayload(
            byte[] bytes,
            MediaType mediaType,
            boolean safeInline,
            String downloadName
    ) {}

    public PageResult<FileRecord> pageFiles(String originalName, String category, long pageNum, long pageSize) {
        LambdaQueryWrapper<SysFileEntity> qw = new LambdaQueryWrapper<SysFileEntity>()
                .like(originalName != null && !originalName.isBlank(), SysFileEntity::getOriginalName,
                        originalName == null ? null : originalName.trim())
                .eq(category != null && !category.isBlank(), SysFileEntity::getCategory,
                        category == null ? null : category.trim())
                .orderByDesc(SysFileEntity::getCreateTime);
        Page<SysFileEntity> page = fileMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(),
                page.getRecords().stream().map(FileRecord::from).toList());
    }

    @Transactional(rollbackFor = Exception.class)
    public FileRecord upload(MultipartFile file, String category, boolean imagesOnly) throws IOException {
        SysFileEntity saved = doStore(file, category, imagesOnly);
        return FileRecord.from(saved);
    }

    public List<FileRecord> resolveMeta(List<String> urls) {
        if (urls == null || urls.isEmpty()) {
            return List.of();
        }
        List<String> clean = urls.stream().filter(u -> u != null && !u.isBlank()).distinct().toList();
        if (clean.isEmpty()) {
            return List.of();
        }
        List<SysFileEntity> rows = fileMapper.selectList(
                new LambdaQueryWrapper<SysFileEntity>().in(SysFileEntity::getFileUrl, clean)
        );
        return rows.stream().map(FileRecord::from).toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public FileRecord uploadAvatar(MultipartFile file) throws IOException {
        SysFileEntity saved = doStore(file, "avatar", true);
        String userId = StpUtil.getLoginIdAsString();
        SysUserEntity user = userMapper.selectById(userId);
        if (user != null) {
            user.setAvatar(saved.getFileUrl());
            userMapper.updateById(user);
        }
        return FileRecord.from(saved);
    }

    public RawFilePayload loadRawFile(String objectKey) throws IOException {
        byte[] bytes = storageService.load(objectKey);
        SysFileEntity record = fileMapper.selectOne(
                new LambdaQueryWrapper<SysFileEntity>().eq(SysFileEntity::getObjectKey, objectKey).last("LIMIT 1")
        );
        String ext = extractExt(objectKey);
        String safeMime = SAFE_EXT_MEDIA_TYPES.getOrDefault(ext, MediaType.APPLICATION_OCTET_STREAM_VALUE);
        MediaType mediaType = MediaType.parseMediaType(safeMime);
        boolean safeInline = IMAGE_EXTS.contains(ext);
        String downloadName = (record != null && record.getOriginalName() != null && !record.getOriginalName().isBlank())
                ? record.getOriginalName()
                : objectKey.substring(objectKey.lastIndexOf('/') + 1);
        return new RawFilePayload(bytes, mediaType, safeInline, downloadName);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteFile(String id) throws IOException {
        SysFileEntity existing = fileMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "文件不存在");
        }
        fileMapper.deleteById(id);
        storageService.delete(existing.getObjectKey());
    }

    private SysFileEntity doStore(MultipartFile file, String category, boolean imageOnly) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(400, "请选择要上传的文件");
        }
        long maxMb = parseMaxSizeMb();
        if (file.getSize() > maxMb * 1024L * 1024L) {
            throw new BusinessException(400, "单文件大小不能超过 " + maxMb + " MB");
        }
        String originalName = file.getOriginalFilename() == null ? "file" : file.getOriginalFilename().trim();
        String ext = extractExt(originalName);
        if (imageOnly && !IMAGE_EXTS.contains(ext)) {
            throw new BusinessException(400, "仅支持 PNG / JPG / GIF / WEBP 图片格式");
        }
        if (ext.isBlank() || !ALLOWED_EXTS.contains(ext)) {
            throw new BusinessException(400, "不支持的文件类型：" + (ext.isBlank() ? "无扩展名" : ext));
        }

        String safeCat = (category == null || category.isBlank()) ? "general" : category.replaceAll("[^a-zA-Z0-9_-]", "");
        if (safeCat.isBlank()) {
            safeCat = "general";
        }
        String objectKey = safeCat + "/" + LocalDate.now().format(PATH_FMT) + "/"
                + UUID.randomUUID().toString().replace("-", "") + "." + ext;
        String contentType = SAFE_EXT_MEDIA_TYPES.getOrDefault(ext, MediaType.APPLICATION_OCTET_STREAM_VALUE);
        String accessUrl = storageService.store(objectKey, file.getInputStream(), file.getSize(), contentType);

        SysFileEntity entity = new SysFileEntity();
        entity.setOriginalName(originalName);
        entity.setObjectKey(objectKey);
        entity.setStorageType(storageService.getStorageType());
        entity.setContentType(contentType);
        entity.setFileSize(file.getSize());
        entity.setFileUrl(accessUrl);
        entity.setCategory(safeCat);
        fileMapper.insert(entity);
        return fileMapper.selectById(entity.getId());
    }

    private long parseMaxSizeMb() {
        try {
            long val = Long.parseLong(cacheService.getConfigValue("sys.file.maxSizeMb", "10"));
            return val > 0 ? val : 10L;
        } catch (Exception e) {
            return 10L;
        }
    }

    private String extractExt(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) return "";
        return filename.substring(dot + 1).toLowerCase();
    }
}
