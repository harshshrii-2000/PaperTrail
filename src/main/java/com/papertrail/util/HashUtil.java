package com.papertrail.util;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * Cryptographic helpers. The OTP hash scheme matches the reference Node
 * implementation exactly: PBKDF2-HMAC-SHA256, 100&nbsp;000 iterations,
 * 32-byte output, salt {@code "papertrail-otp:<lowercased email>"}.
 */
public final class HashUtil {

    private static final int ITERATIONS = 100_000;
    private static final int KEY_BYTES = 32;
    /** OTP codes range 000000–999999 (six digits, zero-padded). */
    private static final int OTP_BOUND = 1_000_000;
    private static final SecureRandom RANDOM = new SecureRandom();

    private HashUtil() {
    }

    /**
     * Hash a 6-digit OTP code with PBKDF2. Only the hash is ever stored.
     *
     * @param code  the 6-digit code
     * @param email the challenge owner (lowercased into the salt)
     * @return lowercase hex digest
     */
    public static String hashOtp(String code, String email) {
        try {
            byte[] salt = ("papertrail-otp:" + email.toLowerCase()).getBytes(StandardCharsets.UTF_8);
            PBEKeySpec spec = new PBEKeySpec(code.toCharArray(), salt, ITERATIONS, KEY_BYTES * 8);
            SecretKeyFactory skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            byte[] hash = skf.generateSecret(spec).getEncoded();
            spec.clearPassword();
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new IllegalStateException("OTP hashing failed", e);
        }
    }

    /**
     * Timing-safe comparison of two hex digests (prevents timing attacks).
     *
     * @param a first hex digest
     * @param b second hex digest
     * @return true when equal
     */
    public static boolean safeEqualsHex(String a, String b) {
        try {
            return MessageDigest.isEqual(
                    HexFormat.of().parseHex(a), HexFormat.of().parseHex(b));
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Mint an opaque session token: 256 bits of randomness, hex-encoded.
     *
     * @return 64-character hex token
     */
    public static String newToken() {
        byte[] bytes = new byte[KEY_BYTES];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    /**
     * Generate a 6-digit one-time code.
     *
     * @return zero-padded 6-digit string
     */
    public static String newOtpCode() {
        return String.format("%06d", RANDOM.nextInt(OTP_BOUND));
    }

    /**
     * Generate a random UUID string (for stored file names).
     *
     * @return UUID string
     */
    public static String newUuid() {
        return java.util.UUID.randomUUID().toString();
    }
}
