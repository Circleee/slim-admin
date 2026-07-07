package com.slimadmin.framework.storage;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 通用文件存储配置（支持 local 本地磁盘与 s3 兼容协议：MinIO / 阿里云 OSS / 腾讯云 COS / AWS S3）
 */
@Data
@Component
@ConfigurationProperties(prefix = "slimadmin.storage")
public class StorageProperties {

    /** 存储类型：local | s3 */
    private String type = "local";

    /** 本地存储根目录 */
    private String localPath = "./uploads";

    /** S3 兼容服务端点（如 http://127.0.0.1:9000） */
    private String s3Endpoint = "";

    /** S3 桶名 */
    private String s3Bucket = "slim-admin";

    /** S3 区域 */
    private String s3Region = "us-east-1";

    /** Access Key */
    private String s3AccessKey = "";

    /** Secret Key */
    private String s3SecretKey = "";

    /** 公开访问前缀（可选，未配置时使用 s3Endpoint/s3Bucket） */
    private String s3PublicUrl = "";
}
