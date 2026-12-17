package com.slimadmin.framework.crypto;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 敏感配置字段 AES-256-GCM 对称加解密工具
 */
public final class SecretCryptoUtil {

    public static final String DEFAULT_DEV_SECRET = "slim-admin-default-aes-gcm-secret-2026";
    private static final String PREFIX = "ENC:";
    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;
    private static final int MIN_STRONG_SECRET_LENGTH = 16;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final SecretKeySpec KEY_SPEC = buildKeySpec();

    private SecretCryptoUtil() {
    }

    public static String resolveRawSecret() {
        String raw = System.getenv("SLIMADMIN_SECRET_KEY");
        if (raw == null || raw.isBlank()) {
            raw = System.getProperty("slimadmin.secret.key", DEFAULT_DEV_SECRET);
        }
        return raw;
    }

    public static boolean isWeakOrDefaultSecret(String raw) {
        if (raw == null || raw.isBlank()) {
            return true;
        }
        String trimmed = raw.trim();
        return DEFAULT_DEV_SECRET.equals(trimmed) || trimmed.length() < MIN_STRONG_SECRET_LENGTH;
    }

    public static boolean isUsingDefaultSecret() {
        return isWeakOrDefaultSecret(resolveRawSecret());
    }

    private static SecretKeySpec buildKeySpec() {
        String raw = resolveRawSecret();
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            return new SecretKeySpec(hash, "AES");
        } catch (Exception e) {
            throw new IllegalStateException("初始化对称加密密钥失败", e);
        }
    }

    public static String encrypt(String plainText) {
        if (plainText == null || plainText.isEmpty()) {
            return "";
        }
        if (plainText.startsWith(PREFIX)) {
            return plainText;
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, KEY_SPEC, new GCMParameterSpec(TAG_BITS, iv));
            byte[] cipherBytes = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[iv.length + cipherBytes.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(cipherBytes, 0, combined, iv.length, cipherBytes.length);
            return PREFIX + Base64.getEncoder().encodeToString(combined);
        } catch (Exception e) {
            throw new IllegalStateException("敏感字段加密失败", e);
        }
    }

    public static String decrypt(String stored) {
        if (stored == null || stored.isEmpty()) {
            return "";
        }
        if (!stored.startsWith(PREFIX)) {
            throw new IllegalStateException("敏感字段密文格式非法，缺少加密前缀");
        }
        try {
            byte[] combined = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
            if (combined.length <= IV_LENGTH) {
                throw new IllegalArgumentException("密文格式错误");
            }
            byte[] iv = new byte[IV_LENGTH];
            byte[] cipherBytes = new byte[combined.length - IV_LENGTH];
            System.arraycopy(combined, 0, iv, 0, IV_LENGTH);
            System.arraycopy(combined, IV_LENGTH, cipherBytes, 0, cipherBytes.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, KEY_SPEC, new GCMParameterSpec(TAG_BITS, iv));
            return new String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("敏感字段解密失败", e);
        }
    }
}
