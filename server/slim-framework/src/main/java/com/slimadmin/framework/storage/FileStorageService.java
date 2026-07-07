package com.slimadmin.framework.storage;

import java.io.IOException;
import java.io.InputStream;

/**
 * 统一文件存储策略接口
 */
public interface FileStorageService {

    /** 存储驱动标识：LOCAL / S3 */
    String getStorageType();

    /** 写入对象并返回前端可访问 URL */
    String store(String objectKey, InputStream inputStream, long size, String contentType) throws IOException;

    /** 读取对象字节流 */
    byte[] load(String objectKey) throws IOException;

    /** 删除对象 */
    void delete(String objectKey) throws IOException;

    /** 根据对象键构造访问 URL */
    String buildAccessUrl(String objectKey);
}
