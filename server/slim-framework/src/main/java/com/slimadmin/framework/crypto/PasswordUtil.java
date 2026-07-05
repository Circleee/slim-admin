package com.slimadmin.framework.crypto;

import cn.hutool.crypto.digest.BCrypt;

/**
 * 标准 BCrypt 密码加密与校验工具（自动加随机盐存储）
 */
public final class PasswordUtil {

    private PasswordUtil() {
    }

    public static String encode(String plainPassword) {
        return BCrypt.hashpw(plainPassword, BCrypt.gensalt());
    }

    public static boolean matches(String plainPassword, String hashedPassword) {
        if (plainPassword == null || hashedPassword == null || hashedPassword.isBlank()) {
            return false;
        }
        return BCrypt.checkpw(plainPassword, hashedPassword);
    }
}
