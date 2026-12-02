package com.papertrail.service;

import com.papertrail.exception.EmailNotConfiguredException;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Email strategy: development fallback.
 *
 * <p>Always "available" but never real delivery. It prints the sign-in code
 * to the server console (so developers can test the OTP flow with no mail
 * key configured) and then throws {@link EmailNotConfiguredException} — the
 * caller therefore answers 503, exactly as before: the code never reaches
 * the browser, only the console. The strategy context prefers
 * {@link ResendEmailProvider} whenever it is available, so this fallback is
 * invisible in production.
 */
@Component
@Order(2) // fallback: used only when Resend is unavailable
public class ConsoleEmailProvider implements EmailProvider {

    private static final Pattern CODE_IN_SUBJECT = Pattern.compile("(\\d{6})");

    @Override
    public String name() {
        return "console";
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public boolean deliversRemotely() {
        return false;
    }

    @Override
    public void send(String to, String subject, String html, String text) {
        // INTENTIONAL dev aid: without a mail key the code cannot be
        // delivered, so print it to the server console for local testing.
        // It never reaches the browser — we throw 503 below.
        System.out.println("[otp] RESEND_API_KEY not set — email NOT sent. Dev code for "
                + to + ": " + extractCode(subject));
        throw new EmailNotConfiguredException(
                "Email service is not configured on this server yet. " +
                "Ask the administrator to set RESEND_API_KEY. " +
                "(Developers: the code was printed to the server console.)");
    }

    /** Pull the 6-digit code out of the subject line for the console print. */
    private static String extractCode(String subject) {
        if (subject != null) {
            Matcher m = CODE_IN_SUBJECT.matcher(subject);
            if (m.find()) return m.group(1);
        }
        return "?";
    }
}
