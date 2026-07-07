package com.slimadmin.framework.storage;

import com.slimadmin.framework.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;

/**
 * 本地磁盘文件存储实现（默认启用，零外部依赖）
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "slimadmin.storage", name = "type", havingValue = "local", matchIfMissing = true)
public class LocalFileStorageService implements FileStorageService {

    private final StorageProperties props;

    @Override
    public String getStorageType() {
        return "LOCAL";
    }

    @Override
    public String store(String objectKey, InputStream inputStream, long size, String contentType) throws IOException {
        Path target = resolveSafePath(objectKey);
        Files.createDirectories(target.getParent());
        Files.copy(inputStream, target, StandardCopyOption.REPLACE_EXISTING);
        return buildAccessUrl(objectKey);
    }

    @Override
    public byte[] load(String objectKey) throws IOException {
        Path target = resolveSafePath(objectKey);
        if (!Files.exists(target) || Files.isDirectory(target)) {
            throw new BusinessException(404, "文件不存在");
        }
        return Files.readAllBytes(target);
    }

    @Override
    public void delete(String objectKey) throws IOException {
        Path target = resolveSafePath(objectKey);
        Files.deleteIfExists(target);
    }

    @Override
    public String buildAccessUrl(String objectKey) {
        String clean = objectKey.startsWith("/") ? objectKey.substring(1) : objectKey;
        return "/api/sys/file/raw/" + clean;
    }

    private Path resolveSafePath(String objectKey) {
        if (objectKey == null || objectKey.isBlank() || objectKey.contains("..")) {
            throw new BusinessException(400, "非法文件路径");
        }
        Path root = Paths.get(props.getLocalPath()).toAbsolutePath().normalize();
        Path resolved = root.resolve(objectKey).normalize();
        if (!resolved.startsWith(root)) {
            throw new BusinessException(400, "非法文件路径");
        }
        return resolved;
    }
}
