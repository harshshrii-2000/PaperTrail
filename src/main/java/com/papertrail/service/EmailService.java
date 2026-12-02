package com.papertrail.service;

/**
 * Outbound email (interface — injected by interface, polymorphism).
 */
public interface EmailService {

    /** Whether outbound mail is available (RESEND_API_KEY is set). */
    boolean isConfigured();

    /**
     * Send one email.
     *
     * @param to      recipient address
     * @param subject subject line
     * @param html    HTML body
     * @param text    plain-text body
     * @throws com.papertrail.exception.EmailNotConfiguredException when no key is set
     * @throws EmailRejectedException                               when the provider refuses
     */
    void send(String to, String subject, String html, String text);

    /** The provider rejected the send (carries HTTP status + message). */
    class EmailRejectedException extends RuntimeException {
        private final int status;

        public EmailRejectedException(int status, String message) {
            super(message);
            this.status = status;
        }

        /** The HTTP status the provider answered with (e.g. 403, 422). */
        public int getStatus() {
            return status;
        }
    }
}
