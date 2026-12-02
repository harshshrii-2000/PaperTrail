package com.papertrail.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link HashUtil} — the crypto helpers behind OTP sign-in
 * and session tokens. Pure unit tests: no Spring context, no database.
 */
class HashUtilTest {

    @Test
    void hashOtpIsDeterministicForSameInputs() {
        String a = HashUtil.hashOtp("123456", "ada@example.com");
        String b = HashUtil.hashOtp("123456", "ada@example.com");
        assertEquals(a, b, "same code + email must hash identically");
        assertEquals(64, a.length(), "32-byte output is 64 hex chars");
        assertTrue(a.matches("[0-9a-f]{64}"), "digest must be lowercase hex");
    }

    @Test
    void hashOtpDiffersAcrossCodesAndEmails() {
        String base = HashUtil.hashOtp("123456", "ada@example.com");
        assertNotEquals(base, HashUtil.hashOtp("654321", "ada@example.com"),
                "different code must hash differently");
        assertNotEquals(base, HashUtil.hashOtp("123456", "bob@example.com"),
                "different email (salt) must hash differently");
    }

    @Test
    void hashOtpSaltIsCaseInsensitiveForEmail() {
        assertEquals(HashUtil.hashOtp("123456", "Ada@Example.com"),
                HashUtil.hashOtp("123456", "ada@example.com"),
                "email is lowercased into the salt");
    }

    @Test
    void safeEqualsHexAcceptsEqualDigestsOnly() {
        String digest = HashUtil.hashOtp("123456", "ada@example.com");
        assertTrue(HashUtil.safeEqualsHex(digest, digest));
        assertFalse(HashUtil.safeEqualsHex(digest, HashUtil.hashOtp("123457", "ada@example.com")));
        // Malformed input must answer false, never throw (login path safety).
        assertFalse(HashUtil.safeEqualsHex(digest, "not-hex"));
        assertFalse(HashUtil.safeEqualsHex(digest, null));
    }

    @Test
    void newOtpCodeIsAlwaysSixDigits() {
        for (int i = 0; i < 200; i++) {
            String code = HashUtil.newOtpCode();
            assertEquals(6, code.length(), "OTP must be exactly 6 digits");
            assertTrue(code.matches("\\d{6}"), "OTP must be numeric: " + code);
        }
    }

    @Test
    void newTokenIs64HexCharsAndUnique() {
        String a = HashUtil.newToken();
        String b = HashUtil.newToken();
        assertEquals(64, a.length());
        assertTrue(a.matches("[0-9a-f]{64}"));
        assertNotEquals(a, b, "two tokens must never collide");
    }

    @Test
    void newUuidIsAValidUuid() {
        assertDoesNotThrow(() -> java.util.UUID.fromString(HashUtil.newUuid()));
    }
}
