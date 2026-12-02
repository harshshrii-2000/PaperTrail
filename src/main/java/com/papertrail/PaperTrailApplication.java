package com.papertrail;

import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.web.servlet.ServletComponentScan;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/**
 * PaperTrail — document management system.
 *
 * <p>Entry point of the Spring Boot application. The embedded Tomcat container
 * serves the 3D marketing site at {@code /}, the workspace SPA at
 * {@code /app}, and the JSON API under {@code /api/*}. HTTP request handling
 * flows through Spring's {@code DispatcherServlet} — which <em>is</em> a
 * {@code jakarta.servlet.http.HttpServlet} — plus one explicit
 * {@code @WebServlet} (see {@link com.papertrail.web.HealthServlet}).
 *
 * <p>{@code @ServletComponentScan} picks up the {@code @WebServlet}-annotated
 * servlet class below the application package.
 */
@SpringBootApplication
@ServletComponentScan
public class PaperTrailApplication {

    /**
     * Application entry point — boots embedded Tomcat + the Spring context.
     *
     * @param args command-line arguments (e.g. {@code --server.port=8080})
     */
    public static void main(String[] args) {
        SpringApplication.run(PaperTrailApplication.class, args);
    }

    /**
     * Startup banner with the <em>actual</em> configured port (from
     * {@code server.port}, honoring {@code SERVER_PORT} / {@code --server.port}
     * overrides) plus the OTP email status. Runs once the context is ready.
     */
    @Bean
    ApplicationRunner startupBanner(Environment env) {
        return args -> {
            String port = env.getProperty("server.port", "8080");
            System.out.println("[papertrail] listening on http://localhost:" + port);
            if (System.getenv("RESEND_API_KEY") == null || System.getenv("RESEND_API_KEY").isBlank()) {
                System.out.println("[papertrail] RESEND_API_KEY is not set — OTP emails are DISABLED.");
                System.out.println("[papertrail] Set RESEND_API_KEY in your environment (see .env.example).");
                System.out.println("[papertrail] Until then, OTP codes are printed to this console for development.");
            } else {
                System.out.println("[papertrail] Resend email sending is configured.");
            }
        };
    }
}
