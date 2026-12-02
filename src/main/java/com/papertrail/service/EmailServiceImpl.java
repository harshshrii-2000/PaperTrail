package com.papertrail.service;

import com.papertrail.exception.EmailNotConfiguredException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Strategy <em>context</em> for outbound email.
 *
 * <p>Spring injects every {@link EmailProvider} bean as a list (ordered by
 * {@code @Order}: {@link ResendEmailProvider} first,
 * {@link ConsoleEmailProvider} as fallback). {@link #send} delegates to the
 * first available strategy — polymorphic dispatch, so {@link OtpService}
 * depends only on this abstraction (dependency inversion) and never on a
 * concrete sender.
 */
@Service
public class EmailServiceImpl implements EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailServiceImpl.class);

    private final List<EmailProvider> providers;

    public EmailServiceImpl(List<EmailProvider> providers) {
        this.providers = List.copyOf(providers);
    }

    @Override
    public boolean isConfigured() {
        return select().deliversRemotely();
    }

    @Override
    public void send(String to, String subject, String html, String text) {
        EmailProvider chosen = select();
        log.debug("[email] using '{}' provider for {}", chosen.name(), to);
        chosen.send(to, subject, html, text);
    }

    /** First available strategy wins; Resend is ordered ahead of console. */
    private EmailProvider select() {
        return providers.stream()
                .filter(EmailProvider::isAvailable)
                .findFirst()
                .orElseThrow(() -> new EmailNotConfiguredException(
                        "Email service is not configured on this server yet. " +
                        "Ask the administrator to set RESEND_API_KEY."));
    }
}
