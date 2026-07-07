package com.slimadmin.framework.storage;

import com.slimadmin.framework.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;

/**
 * S3 协议通用对象存储实现（基于 Java 17 HttpClient + AWS SigV4，兼容 MinIO / 阿里云 OSS / 腾讯云 COS / AWS S3）
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "slimadmin.storage", name = "type", havingValue = "s3")
public class S3FileStorageService implements FileStorageService {

    private static final DateTimeFormatter AMZ_DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");
    private static final DateTimeFormatter DATE_STAMP_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final StorageProperties props;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    @Override
    public String getStorageType() {
        return "S3";
    }

    @Override
    public String store(String objectKey, InputStream inputStream, long size, String contentType) throws IOException {
        byte[] bytes = inputStream.readAllBytes();
        String ct = (contentType == null || contentType.isBlank()) ? "application/octet-stream" : contentType;
        HttpRequest req = signedRequest("PUT", objectKey, bytes, ct);
        try {
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new BusinessException(500, "对象存储上传失败，状态码：" + resp.statusCode());
            }
            return buildAccessUrl(objectKey);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("对象存储上传中断", e);
        }
    }

    @Override
    public byte[] load(String objectKey) throws IOException {
        HttpRequest req = signedRequest("GET", objectKey, new byte[0], null);
        try {
            HttpResponse<byte[]> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofByteArray());
            if (resp.statusCode() == 404) {
                throw new BusinessException(404, "文件不存在");
            }
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                throw new BusinessException(500, "对象存储读取失败，状态码：" + resp.statusCode());
            }
            return resp.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("对象存储读取中断", e);
        }
    }

    @Override
    public void delete(String objectKey) throws IOException {
        HttpRequest req = signedRequest("DELETE", objectKey, new byte[0], null);
        try {
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 400 && resp.statusCode() != 404) {
                throw new BusinessException(500, "对象存储删除失败，状态码：" + resp.statusCode());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("对象存储删除中断", e);
        }
    }

    @Override
    public String buildAccessUrl(String objectKey) {
        String cleanKey = objectKey.startsWith("/") ? objectKey.substring(1) : objectKey;
        if (props.getS3PublicUrl() != null && !props.getS3PublicUrl().isBlank()) {
            String base = props.getS3PublicUrl().endsWith("/")
                    ? props.getS3PublicUrl().substring(0, props.getS3PublicUrl().length() - 1)
                    : props.getS3PublicUrl();
            return base + "/" + cleanKey;
        }
        return "/api/sys/file/raw/" + cleanKey;
    }

    private HttpRequest signedRequest(String method, String objectKey, byte[] payload, String contentType) {
        String endpoint = props.getS3Endpoint();
        if (endpoint == null || endpoint.isBlank()) {
            throw new BusinessException(500, "未配置 S3 存储端点（slimadmin.storage.s3-endpoint）");
        }
        String base = endpoint.endsWith("/") ? endpoint.substring(0, endpoint.length() - 1) : endpoint;
        String cleanKey = objectKey == null ? "" : (objectKey.startsWith("/") ? objectKey.substring(1) : objectKey);
        if (cleanKey.isBlank() || cleanKey.contains("..") || cleanKey.contains("?") || cleanKey.contains("#")
                || cleanKey.chars().anyMatch(Character::isWhitespace)) {
            throw new BusinessException(400, "非法对象存储路径");
        }
        String canonicalUri = "/" + props.getS3Bucket() + "/" + cleanKey;
        URI uri = URI.create(base + canonicalUri);
        String host = uri.getPort() > 0 ? uri.getHost() + ":" + uri.getPort() : uri.getHost();

        ZonedDateTime now = ZonedDateTime.now(ZoneOffset.UTC);
        String amzDate = AMZ_DATE_FMT.format(now);
        String dateStamp = DATE_STAMP_FMT.format(now);
        String payloadHash = sha256Hex(payload);

        String canonicalHeaders = "host:" + host + "\nx-amz-content-sha256:" + payloadHash + "\nx-amz-date:" + amzDate + "\n";
        String signedHeaders = "host;x-amz-content-sha256;x-amz-date";
        String canonicalRequest = method + "\n" + canonicalUri + "\n\n" + canonicalHeaders + "\n" + signedHeaders + "\n" + payloadHash;

        String scope = dateStamp + "/" + props.getS3Region() + "/s3/aws4_request";
        String stringToSign = "AWS4-HMAC-SHA256\n" + amzDate + "\n" + scope + "\n" + sha256Hex(canonicalRequest.getBytes(StandardCharsets.UTF_8));

        byte[] kDate = hmacSha256(("AWS4" + props.getS3SecretKey()).getBytes(StandardCharsets.UTF_8), dateStamp);
        byte[] kRegion = hmacSha256(kDate, props.getS3Region());
        byte[] kService = hmacSha256(kRegion, "s3");
        byte[] kSigning = hmacSha256(kService, "aws4_request");
        String signature = HexFormat.of().formatHex(hmacSha256(kSigning, stringToSign));

        String authorization = "AWS4-HMAC-SHA256 Credential=" + props.getS3AccessKey() + "/" + scope
                + ", SignedHeaders=" + signedHeaders + ", Signature=" + signature;

        HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(30))
                .header("x-amz-date", amzDate)
                .header("x-amz-content-sha256", payloadHash)
                .header("Authorization", authorization);
        if (contentType != null) {
            builder.header("Content-Type", contentType);
        }
        return switch (method) {
            case "PUT" -> builder.PUT(HttpRequest.BodyPublishers.ofByteArray(payload)).build();
            case "DELETE" -> builder.DELETE().build();
            default -> builder.GET().build();
        };
    }

    private static String sha256Hex(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(data));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] hmacSha256(byte[] key, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
