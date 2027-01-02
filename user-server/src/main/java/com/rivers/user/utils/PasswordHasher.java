package com.rivers.user.utils;

import org.apache.commons.lang3.math.NumberUtils;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * 门户用户密码哈希：PBKDF2WithHmacSHA256（随机盐 + 迭代拉伸）。
 * <p>
 * 历史数据为单轮 SHA-256(salt + password) 十六进制串；verify 兼容两种格式，
 * needsRehash 用于登录成功后把旧哈希透明升级为 PBKDF2。
 *
 * @author xx
 * @since 2026-11-06
 */
public final class PasswordHasher {

    private static final SecureRandom RANDOM = new SecureRandom();

    private static final String PBKDF2_PREFIX = "pbkdf2$";

    private static final Pattern BASE64_PATTERN = Pattern.compile("^[A-Za-z0-9+/]*={0,2}$");

    private static final String PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256";

    private static final int PBKDF2_ITERATIONS = 210_000;

    private static final int PBKDF2_KEY_LENGTH_BITS = 256;

    private static final int SALT_BYTES = 16;

    private static final String DUMMY_SALT = generateSalt();

    private static final String DUMMY_HASH = hash("dummy-credential", DUMMY_SALT);

    private PasswordHasher() {
    }

    public static String hash(String rawPassword, String salt) {
        byte[] derived = pbkdf2(rawPassword, salt, PBKDF2_ITERATIONS);
        return PBKDF2_PREFIX + PBKDF2_ITERATIONS + "$"
                + Base64.getEncoder().encodeToString(derived);
    }

    /**
     * 校验密码：PBKDF2 新格式 / 历史 SHA-256 格式均支持，比较过程恒定时间
     */
    public static boolean verify(String rawPassword, String salt, String expectedHash) {
        if (rawPassword == null || salt == null || expectedHash == null) {
            return false;
        }
        if (expectedHash.startsWith(PBKDF2_PREFIX)) {
            return verifyPbkdf2(rawPassword, salt, expectedHash);
        }
        return MessageDigest.isEqual(
                sha256Hex(salt + rawPassword).getBytes(StandardCharsets.UTF_8),
                expectedHash.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 是否为旧的单轮 SHA-256 哈希（登录成功后应升级）
     */
    public static boolean needsRehash(String expectedHash) {
        return expectedHash == null || !expectedHash.startsWith(PBKDF2_PREFIX);
    }

    /**
     * 自包含哈希（盐编码在哈希串内），用于没有独立 salt 列的历史表（timer_user）
     */
    public static String hashSelfContained(String rawPassword) {
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        byte[] derived = pbkdf2(rawPassword, salt, PBKDF2_ITERATIONS);
        return PBKDF2_PREFIX + PBKDF2_ITERATIONS + "$"
                + Base64.getEncoder().encodeToString(salt) + "$"
                + Base64.getEncoder().encodeToString(derived);
    }

    /**
     * 校验自包含 PBKDF2；非 PBKDF2 存储值一律拒绝。
     * 历史明文由启动迁移（LegacyPasswordMigrator）转换为哈希，不再提供明文兼容。
     */
    public static boolean verifySelfContained(String rawPassword, String stored) {
        if (rawPassword == null || stored == null || !stored.startsWith(PBKDF2_PREFIX)) {
            return false;
        }
        String[] parts = stored.split("\\$", 4);
        if (parts.length != 4) {
            return false;
        }
        int iterations = NumberUtils.toInt(parts[1], -1);
        Optional<byte[]> salt = decodeBase64(parts[2]);
        Optional<byte[]> expected = decodeBase64(parts[3]);
        if (iterations <= 0 || salt.isEmpty() || expected.isEmpty()) {
            return false;
        }
        byte[] actual = pbkdf2(rawPassword, salt.get(), iterations);
        return MessageDigest.isEqual(actual, expected.get());
    }

    /**
     * 账号不存在时执行等代价校验，消除用户名存在性的计时侧信道
     */
    public static void verifyDummy(String rawPassword) {
        verify(rawPassword == null ? "" : rawPassword, DUMMY_SALT, DUMMY_HASH);
    }

    public static String generateSalt() {
        byte[] bytes = new byte[SALT_BYTES];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private static boolean verifyPbkdf2(String rawPassword, String salt, String expectedHash) {
        String[] parts = expectedHash.split("\\$", 3);
        if (parts.length != 3) {
            return false;
        }
        int iterations = NumberUtils.toInt(parts[1], -1);
        Optional<byte[]> expected = decodeBase64(parts[2]);
        if (iterations <= 0 || expected.isEmpty()) {
            return false;
        }
        byte[] actual = pbkdf2(rawPassword, salt, iterations);
        return MessageDigest.isEqual(actual, expected.get());
    }

    private static Optional<byte[]> decodeBase64(String value) {
        if (value == null || value.length() % 4 != 0
                || !BASE64_PATTERN.matcher(value).matches()) {
            return Optional.empty();
        }
        return Optional.of(Base64.getDecoder().decode(value));
    }

    private static byte[] pbkdf2(String rawPassword, String salt, int iterations) {
        return pbkdf2(rawPassword, salt.getBytes(StandardCharsets.UTF_8), iterations);
    }

    private static byte[] pbkdf2(String rawPassword, byte[] salt, int iterations) {
        PBEKeySpec spec = new PBEKeySpec(rawPassword.toCharArray(),
                salt, iterations, PBKDF2_KEY_LENGTH_BITS);
        try {
            return SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
                    .generateSecret(spec)
                    .getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("PBKDF2 不可用", e);
        } finally {
            spec.clearPassword();
        }
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }
}