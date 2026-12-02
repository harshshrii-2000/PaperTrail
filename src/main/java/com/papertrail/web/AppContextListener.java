package com.papertrail.web;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;

/**
 * Servlet container lifecycle listener.
 *
 * <p>Registered with {@code @WebListener} (picked up by
 * {@code @ServletComponentScan}): logs the embedded Tomcat container's
 * startup and shutdown with timestamps, so the audit story starts before the
 * first HTTP request and ends after the last.
 */
@WebListener
public class AppContextListener implements ServletContextListener {

    private static final Logger log = LoggerFactory.getLogger(AppContextListener.class);

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        log.info("[lifecycle] PaperTrail container started at {} (context path: '{}')",
                Instant.now(), sce.getServletContext().getContextPath());
    }

    @Override
    public void contextDestroyed(ServletContextEvent sce) {
        log.info("[lifecycle] PaperTrail container stopped at {}", Instant.now());
    }
}
