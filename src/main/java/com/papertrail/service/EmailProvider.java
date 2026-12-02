package com.papertrail.service;

/**
 * Strategy interface for outbound email delivery (Strategy pattern).
 *
 * <p>Two interchangeable strategies exist — {@link ResendEmailProvider}
 * (real delivery through the Resend HTTPS API) and
 * {@link ConsoleEmailProvider} (development fallback that prints the code to
 * the server console). {@link EmailServiceImpl} is the strategy <em>context</em>:
 * it holds all registered providers and picks the first available one, so
 * callers ({@link OtpService}) depend only on the abstraction (polymorphism +
 * dependency inversion) and never on a concrete mail sender.
 */
public interface EmailProvider {

    /** Strategy name, e.g. "resend" / "console". */
    String name();

    /** Whether this strategy can be used in the current environment. */
    boolean isAvailable();

    /**
     * Whether this strategy performs real remote delivery. The dev fallback
     * is "available" but not real delivery — used to decide if the code was
     * actually emailed.
     */
    boolean deliversRemotely();

    /**
     * Deliver one email.
     *
     * @param to      recipient address
     * @param subject subject line
     * @param html    HTML body
     * @param text    plain-text body
     * @throws com.papertrail.exception.EmailNotConfiguredException when the
     *         strategy cannot deliver in this environment
     * @throws EmailService.EmailRejectedException                   when the
     *         provider refuses the send
     */
    void send(String to, String subject, String html, String text);
}
