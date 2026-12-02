package com.papertrail.service;

import com.papertrail.exception.EmailNotConfiguredException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Email strategy: real delivery through the Resend HTTPS API, using only the
 * JDK's {@code java.net.http.HttpClient} — no extra mail dependencies.
 *
 * <p>The API key is read from the {@code RESEND_API_KEY} environment variable
 * <em>at call time</em> and never persisted anywhere: not in the repo, not in
 * the database, not in logs. The strategy is available only when a key is set;
 * otherwise the strategy context falls through to
 * {@link ConsoleEmailProvider}.
 */
@Component
@Order(1) // preferred: first available strategy wins
public class ResendEmailProvider implements EmailProvider {

    private static final Logger log = LoggerFactory.getLogger(ResendEmailProvider.class);
    private static final String API_URL = "https://api.resend.com/emails";

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @Override
    public String name() {
        return "resend";
    }

    @Override
    public boolean isAvailable() {
        String key = System.getenv("RESEND_API_KEY");
        return key != null && !key.isBlank();
    }

    @Override
    public boolean deliversRemotely() {
        return true;
    }

    @Override
    public void send(String to, String subject, String html, String text) {
        String key = System.getenv("RESEND_API_KEY");
        if (key == null || key.isBlank()) {
            throw new EmailNotConfiguredException(
                    "Email service is not configured on this server yet. " +
                    "Ask the administrator to set RESEND_API_KEY. " +
                    "(Developers: the code was printed to the server console.)");
        }
        String from = System.getenv("RESEND_FROM");
        if (from == null || from.isBlank()) {
            from = "PaperTrail <onboarding@resend.dev>";
        }
        String body = "{\"from\":" + json(from)
                + ",\"to\":[" + json(to) + "]"
                + ",\"subject\":" + json(subject)
                + ",\"html\":" + json(html)
                + ",\"text\":" + json(text) + "}";
        HttpRequest req = HttpRequest.newBuilder(URI.create(API_URL))
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Bearer " + key)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        try {
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() < 200 || res.statusCode() >= 300) {
                // Never include the key in the error — only status + provider message.
                String msg = extractMessage(res.body(), res.statusCode());
                throw new EmailService.EmailRejectedException(res.statusCode(), msg);
            }
        } catch (EmailService.EmailRejectedException e) {
            throw e;
        } catch (Exception e) {
            log.error("[email] send failed", e);
            throw new EmailService.EmailRejectedException(502,
                    "Email provider unreachable: " + e.getMessage());
        }
    }

    /** Minimal JSON string escaper for the request payload. */
    static String json(String s) {
        if (s == null) return "null";
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r") + "\"";
    }

    /** Best-effort extraction of the provider's error message. */
    private static String extractMessage(String body, int status) {
        if (body != null) {
            int i = body.indexOf("\"message\"");
            if (i >= 0) {
                int q1 = body.indexOf('"', i + 9);
                int q2 = q1 >= 0 ? body.indexOf('"', q1 + 1) : -1;
                if (q2 > q1) return body.substring(q1 + 1, q2);
            }
        }
        return "Resend rejected the email (HTTP " + status + ").";
    }

    /**
     * Render the OTP email body in the PaperTrail paper/ink/brass style.
     * User input is HTML-escaped — never interpolated raw.
     *
     * @param code  the 6-digit code (already generated)
     * @param email recipient address, shown for confirmation
     * @return full HTML document
     */
    public static String otpEmailHtml(String code, String email) {
        String e = escapeHtml(email);
        String c = escapeHtml(code);
        return "<!DOCTYPE html><html><body style=\"margin:0;padding:0;background:#F5F0E6;font-family:Georgia,serif;\">"
                + "<div style=\"max-width:520px;margin:0 auto;padding:40px 24px;\">"
                + "<div style=\"background:#FFFDF8;border:1px solid #E4DCCB;border-radius:6px;padding:36px 32px;\">"
                + "<p style=\"margin:0 0 6px;font-size:13px;letter-spacing:3px;color:#97742A;text-transform:uppercase;\">PaperTrail</p>"
                + "<h1 style=\"margin:0 0 16px;font-size:26px;color:#1D1712;font-weight:600;\">Your sign-in code</h1>"
                + "<p style=\"margin:0 0 20px;font-size:15px;line-height:1.6;color:#1D1712;\">"
                + "Hi there — here's your one-time code to sign in to PaperTrail as <strong>" + e + "</strong>."
                + " It expires in 10 minutes.</p>"
                + "<div style=\"text-align:center;margin:28px 0;\">"
                + "<span style=\"display:inline-block;font-family:'Courier New',monospace;font-size:38px;letter-spacing:12px;"
                + "color:#1D1712;background:#F5F0E6;border:1px dashed #97742A;border-radius:6px;padding:14px 10px 14px 22px;\">" + c + "</span>"
                + "</div>"
                + "<p style=\"margin:0;font-size:13px;line-height:1.6;color:#6B6257;\">"
                + "Didn't ask for this? Just ignore it — nobody can sign in without this code."
                + " Every document leaves a trail.</p>"
                + "</div>"
                + "<p style=\"text-align:center;font-size:12px;color:#6B6257;margin-top:20px;\">PaperTrail · the paperless document trail</p>"
                + "</div></body></html>";
    }

    private static String escapeHtml(String s) {
        return String.valueOf(s).replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }

    /**
     * Render the team-invitation email in the PaperTrail paper/ink/brass style.
     * Tells the new member who invited them, what their role is, and how to
     * sign in (email OTP — no password to remember). User input is
     * HTML-escaped — never interpolated raw.
     *
     * @param name        the invited person's name
     * @param email       the invited person's email (also their sign-in id)
     * @param role        their PaperTrail role (admin / employee / auditor)
     * @param inviterName who invited them
     * @return full HTML document
     */
    public static String inviteEmailHtml(String name, String email, String role, String inviterName) {
        String n = escapeHtml(name);
        String e = escapeHtml(email);
        String r = escapeHtml(role);
        String inv = escapeHtml(inviterName);
        return "<!DOCTYPE html><html><body style=\"margin:0;padding:0;background:#F5F0E6;font-family:Georgia,serif;\">"
                + "<div style=\"max-width:520px;margin:0 auto;padding:40px 24px;\">"
                + "<div style=\"background:#FFFDF8;border:1px solid #E4DCCB;border-radius:6px;padding:36px 32px;\">"
                + "<p style=\"margin:0 0 6px;font-size:13px;letter-spacing:3px;color:#97742A;text-transform:uppercase;\">PaperTrail</p>"
                + "<h1 style=\"margin:0 0 16px;font-size:26px;color:#1D1712;font-weight:600;\">You've been invited</h1>"
                + "<p style=\"margin:0 0 16px;font-size:15px;line-height:1.6;color:#1D1712;\">"
                + "Hi " + n + " — <strong>" + inv + "</strong> has invited you to join PaperTrail "
                + "as <strong>" + r + "</strong>. Your account is ready.</p>"
                + "<p style=\"margin:0 0 16px;font-size:15px;line-height:1.6;color:#1D1712;\">"
                + "<strong>How to sign in:</strong> open the PaperTrail web app and enter your email address "
                + "(<strong>" + e + "</strong>). We'll send you a one-time code each time — no password to remember.</p>"
                + "<p style=\"margin:0;font-size:13px;line-height:1.6;color:#6B6257;\">"
                + "Every document leaves a trail — your uploads, versions and downloads are sealed and logged.</p>"
                + "</div>"
                + "<p style=\"text-align:center;font-size:12px;color:#6B6257;margin-top:20px;\">PaperTrail · the paperless document trail</p>"
                + "</div></body></html>";
    }
}
