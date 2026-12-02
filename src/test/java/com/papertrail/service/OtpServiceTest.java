package com.papertrail.service;

import com.papertrail.dao.OtpChallengeDao;
import com.papertrail.exception.ValidationException;
import com.papertrail.util.EntityUtils;
import com.papertrail.util.HashUtil;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.TestPropertySource;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration tests for {@link OtpServiceImpl} — code issue, timing-safe
 * verify, expiry, attempt lockout, per-IP rate limiting. The mail provider
 * is mocked (no real email is ever sent); challenges are read/written
 * through the real DAO against a private in-memory H2 database.
 */
@SpringBootTest
@TestPropertySource(properties =
        "spring.datasource.url=jdbc:h2:mem:papertrail-otp;MODE=MySQL;DATABASE_TO_UPPER=false;DB_CLOSE_DELAY=-1")
class OtpServiceTest {

    @MockBean
    private EmailService emailService; // mocked: send() does nothing

    @Autowired
    private OtpService otpService;
    @Autowired
    private OtpChallengeDao otpDao;

    private String future() {
        return Instant.now().plus(10, ChronoUnit.MINUTES).toString();
    }

    private String past() {
        return Instant.now().minus(1, ChronoUnit.MINUTES).toString();
    }

    @Test
    void requestCodeRejectsBadEmail() {
        assertThrows(ValidationException.class, () -> otpService.requestCode("not-an-email"));
        assertThrows(ValidationException.class, () -> otpService.requestCode(null));
    }

    @Test
    void requestCodeStoresHashedChallenge() {
        otpService.requestCode("ada@example.com");
        var challenge = otpDao.findLatestOpen("ada@example.com").orElseThrow();
        assertEquals(64, challenge.getCodeHash().length(), "only the PBKDF2 hash is stored");
        assertFalse(challenge.isConsumed());
        assertEquals(0, challenge.getAttempts());
    }

    @Test
    void verifyCodeAcceptsCorrectCode() {
        otpDao.insert("bob@example.com", HashUtil.hashOtp("123456", "bob@example.com"),
                future(), EntityUtils.nowIso());
        assertEquals("bob@example.com", otpService.verifyCode("bob@example.com", "123456"));
        assertTrue(otpDao.findLatestOpen("bob@example.com").isEmpty(),
                "a verified challenge is consumed");
    }

    @Test
    void verifyCodeRejectsWrongCodeAndCountsAttempts() {
        otpDao.insert("carol@example.com", HashUtil.hashOtp("123456", "carol@example.com"),
                future(), EntityUtils.nowIso());
        ValidationException ex = assertThrows(ValidationException.class,
                () -> otpService.verifyCode("carol@example.com", "000000"));
        assertTrue(ex.getMessage().contains("4 attempt"),
                "first wrong try leaves 4 attempts: " + ex.getMessage());
        assertEquals(1, otpDao.findLatestOpen("carol@example.com").orElseThrow().getAttempts());
    }

    @Test
    void verifyCodeRejectsExpiredCode() {
        otpDao.insert("dave@example.com", HashUtil.hashOtp("123456", "dave@example.com"),
                past(), EntityUtils.nowIso());
        ValidationException ex = assertThrows(ValidationException.class,
                () -> otpService.verifyCode("dave@example.com", "123456"));
        assertTrue(ex.getMessage().toLowerCase().contains("expired"));
        assertTrue(otpDao.findLatestOpen("dave@example.com").isEmpty(),
                "an expired challenge is consumed");
    }

    @Test
    void fiveWrongAttemptsLockOut() {
        otpDao.insert("erin@example.com", HashUtil.hashOtp("123456", "erin@example.com"),
                future(), EntityUtils.nowIso());
        for (int i = 0; i < 5; i++) {
            assertThrows(ValidationException.class,
                    () -> otpService.verifyCode("erin@example.com", "000000"));
        }
        ValidationException locked = assertThrows(ValidationException.class,
                () -> otpService.verifyCode("erin@example.com", "123456"),
                "after 5 wrong tries even the right code must fail");
        assertTrue(locked.getMessage().contains("Too many wrong attempts"));
    }

    @Test
    void rateLimiterAllowsFiveThenBlocks() {
        String ip = "203.0.113.99";
        for (int i = 0; i < 5; i++) {
            assertFalse(otpService.isRateLimited(ip), "request " + (i + 1) + " must pass");
        }
        assertTrue(otpService.isRateLimited(ip), "6th request inside 10 minutes is limited");
        assertFalse(otpService.isRateLimited("203.0.113.100"),
                "a different IP has its own bucket");
    }
}
