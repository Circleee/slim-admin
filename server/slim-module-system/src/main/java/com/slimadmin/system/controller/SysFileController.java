package com.slimadmin.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.slimadmin.framework.log.OperLog;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.framework.web.R;
import com.slimadmin.system.service.SysFileService;
import com.slimadmin.system.service.SysFileService.FileRecord;
import com.slimadmin.system.service.SysFileService.RawFilePayload;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 文件上传与通用存储管理（支持本地磁盘与 S3 兼容对象存储 + 用户头像上传）
 */
@Tag(name = "文件管理")
@RestController
@RequestMapping("/sys/file")
@RequiredArgsConstructor
public class SysFileController {

    private final SysFileService fileService;

    @Operation(summary = "分页查询文件记录")
    @SaCheckPermission("sys:file:list")
    @GetMapping("/page")
    public R<PageResult<FileRecord>> pageFiles(
            @RequestParam(required = false) String originalName,
            @RequestParam(required = false) String category,
            @RequestParam(defaultValue = "1") long pageNum,
            @RequestParam(defaultValue = "20") long pageSize
    ) {
        return R.ok(fileService.pageFiles(originalName, category, pageNum, pageSize));
    }

    @Operation(summary = "通用文件上传")
    @SaCheckPermission("sys:file:upload")
    @OperLog(module = "文件管理", action = "上传文件")
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<FileRecord> upload(
            @RequestPart("file") MultipartFile file,
            @RequestParam(defaultValue = "general") String category
    ) throws IOException {
        return R.ok("上传成功", fileService.upload(file, category, false));
    }

    @Operation(summary = "业务表单通用上传（登录态即可调用，供 SlimUpload 组件使用）")
    @PostMapping(value = "/common-upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<FileRecord> commonUpload(
            @RequestPart("file") MultipartFile file,
            @RequestParam(defaultValue = "general") String category,
            @RequestParam(defaultValue = "false") boolean imagesOnly
    ) throws IOException {
        return R.ok("上传成功", fileService.upload(file, category, imagesOnly));
    }

    @Operation(summary = "按 URL 批量查询文件元数据（供 SlimUpload 回显文件名与大小）")
    @PostMapping("/resolve-meta")
    public R<List<FileRecord>> resolveMeta(@RequestBody List<String> urls) {
        return R.ok(fileService.resolveMeta(urls));
    }

    @Operation(summary = "上传并更新当前用户头像")
    @OperLog(module = "个人中心", action = "上传头像")
    @PostMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public R<FileRecord> uploadAvatar(@RequestPart("file") MultipartFile file) throws IOException {
        return R.ok("头像已更新", fileService.uploadAvatar(file));
    }

    @Operation(summary = "读取/预览存储文件内容")
    @GetMapping("/raw/**")
    public ResponseEntity<byte[]> readRaw(HttpServletRequest request) throws IOException {
        String uri = request.getRequestURI();
        String marker = "/sys/file/raw/";
        int idx = uri.indexOf(marker);
        if (idx < 0) {
            return ResponseEntity.notFound().build();
        }
        String objectKey = uri.substring(idx + marker.length());
        if (objectKey.isBlank() || objectKey.contains("..")) {
            return ResponseEntity.badRequest().build();
        }
        RawFilePayload payload = fileService.loadRawFile(objectKey);
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                .contentType(payload.mediaType())
                .cacheControl(CacheControl.maxAge(7, TimeUnit.DAYS))
                .header("X-Content-Type-Options", "nosniff");
        if (payload.safeInline()) {
            builder.header(HttpHeaders.CONTENT_DISPOSITION, "inline");
        } else {
            builder.header("Content-Security-Policy", "default-src 'none'; sandbox")
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.attachment().filename(payload.downloadName(), StandardCharsets.UTF_8).build().toString());
        }
        return builder.body(payload.bytes());
    }

    @Operation(summary = "删除文件记录及底层对象")
    @SaCheckPermission("sys:file:delete")
    @OperLog(module = "文件管理", action = "删除文件")
    @DeleteMapping("/{id}")
    public R<Void> deleteFile(@PathVariable String id) throws IOException {
        fileService.deleteFile(id);
        return R.ok("删除成功", null);
    }
}
