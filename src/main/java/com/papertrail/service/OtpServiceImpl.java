package com.papertrail.service;

import com.papertrail.dao.OtpChallengeDao;
import com.papertrail.dto.ApiResponse;
import com.papertrail.entity.OtpChallenge;
import com.papertrail.exception.EmailNotConfiguredException;
import com.papertrail.exception.ValidationException;
import com.papertrail.util.EntityUtils;
import com.papertrail.util.HashUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * OTP challenge logic with in-memory per-IP rate limiting
 * (multithreading done correctly).
 *
 * <p>Rate limiting: max 5 code requests per 10 minutes per IP. The bucket map
 * is a {@link ConcurrentHashMap} (thread-safe for concurrent readers), and
 * each bucket's mutation happens inside a {@code synchronized} block on the
 * per-IP deque — so two simultaneous requests from the same IP cannot both
 * slip under the limit (no race), while different IPs never block each other.
 */
@Service
public class OtpServiceImpl implements OtpService {

    private static final Logger log = LoggerFactory.getLogger(OtpServiceImpl.class);
    private static final Pattern EMAIL_RE = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$");
    private static final long WINDOW_MS = 10 * 60 * 1000L;
    private static final int MAX_PER_WINDOW = 5;
    private static final int CODE_TTL_MINUTES = 10;
    private static final int MAX_ATTEMPTS = 5;

    private final OtpChallengeDao otpDao;
    private final EmailService emailService;

    /** Per-IP request timestamps. ConcurrentHashMap for thread-safe access. */
    private final Map<String, Deque<Long>> buckets = new ConcurrentHashMap<>();

    public OtpServiceImpl(OtpChallengeDao otpDao, EmailService emailService) {
        this.otpDao = otpDao;
        this.emailService = emailService;
    }

    /**
     * Check-and-record one request for an IP. The whole check+update is
     * synchronized on the caller's own deque, so concurrent requests from the
     * same IP are serialized — the 6th simultaneous request is correctly
     * rejected instead of racing through.
     *
     * @param ip client IP
     * @return true when the caller is over the limit
     */
    @Override
    public boolean isRateLimited(String ip) {
        return rateLimited(ip);
    }

    private boolean rateLimited(String ip) {
        Deque<Long> bucket = buckets.computeIfAbsent(ip, k -> new ArrayDeque<>());
        synchronized (bucket) {
            long now = System.currentTimeMillis();
            while (!bucket.isEmpty() && now - bucket.peekFirst() >= WINDOW_MS) {
                bucket.pollFirst();
            }
            bucket.addLast(now);
            return bucket.size() > MAX_PER_WINDOW;
        }
    }

    /**
     * Issue a fresh 6-digit code for an email address.
     *
     * <p>Rate-limited (5 requests / 10 minutes / IP — see {@link #isRateLimited});
     * any still-open challenge for the email is consumed first, then the new
     * challenge is stored PBKDF2-hashed (the plain code is never stored).
     * Transactional, but the dev fallback ({@code EmailNotConfiguredException}
     * → 503 with the code on the console) must NOT roll the challenge back —
     * the user still needs to verify it — hence {@code noRollbackFor}.
     *
     * @param email the sign-in address (validated)
     * @return success envelope — 200 only after the provider accepts the send
     */
    @Override
    @Transactional(noRollbackFor = EmailNotConfiguredException.class)
    public ApiResponse<?> requestCode(String email) {
        if (email == null || !EMAIL_RE.matcher(email).matches()) {
            throw new ValidationException("Please enter a valid email address.");
        }
        String code = HashUtil.newOtpCode();
        String expires = Instant.now().plus(CODE_TTL_MINUTES, java.time.temporal.ChronoUnit.MINUTES)
                .truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString();
        // A new code replaces any still-open challenges for this email.
        otpDao.consumeAllOpen(email);
        otpDao.insert(email, HashUtil.hashOtp(code, email), expires, EntityUtils.nowIso());

        // Strategy dispatch (EmailServiceImpl): Resend when a key is set,
        // console fallback otherwise — the fallback prints the dev code and
        // throws EmailNotConfiguredException (→ 503), so the code never
        // reaches the browser.
        try {
            emailService.send(email,
                    "Your PaperTrail sign-in code is " + code,
                    ResendEmailProvider.otpEmailHtml(code, email),
                    "Your PaperTrail sign-in code is " + code + ". It expires in 10 minutes.");
        } catch (EmailService.EmailRejectedException e) {
            log.error("[otp] Resend send failed: {}", e.getMessage());
            String hint = " The email provider rejected the send — this usually means the account " +
                    "is in test mode (codes only reach the Resend account's own email) or the " +
                    "sender domain is not verified.";
            throw new com.papertrail.exception.PaperTrailException(
                    "We couldn't send the email just now." + hint + " Please try again in a minute.",
                    HttpStatus.BAD_GATEWAY);
        }
        // Only after provider acceptance:
        return ApiResponse.success(Map.of("message", "Code sent — check your inbox."));
    }

    @Override
    public String verifyCode(String email, String code) {
        // Deliberately NOT @Transactional: each attempt-counting write must
        // commit immediately (auto-commit), even when verification itself
        // fails — otherwise the 5-attempt lockout would roll back and an
        // attacker could retry forever.
        if (email == null || !EMAIL_RE.matcher(email).matches()
                || code == null || !code.matches("\\d{6}")) {
            throw new ValidationException("Enter the 6-digit code we emailed you.");
        }
        OtpChallenge ch = otpDao.findLatestOpen(email)
                .orElseThrow(() -> new ValidationException(
                        "No active code for this email — request a new one."));
        if (Instant.parse(ch.getExpiresAt()).isBefore(Instant.now())) {
            otpDao.consume(ch.getId());
            throw new ValidationException("Code expired — request a new one.");
        }
        if (ch.getAttempts() >= MAX_ATTEMPTS) {
            otpDao.consume(ch.getId());
            throw new ValidationException("Too many wrong attempts — request a new code.");
        }
        // Timing-safe comparison against the stored hash.
        if (!HashUtil.safeEqualsHex(HashUtil.hashOtp(code, email), ch.getCodeHash())) {
            otpDao.incrementAttempts(ch.getId());
            int left = MAX_ATTEMPTS - (ch.getAttempts() + 1);
            throw new ValidationException(left > 0
                    ? "That code doesn't match — " + left + " attempt" + (left == 1 ? "" : "s") + " left."
                    : "Too many wrong attempts — request a new code.");
        }
        otpDao.consume(ch.getId());
        return email;
    }
}
