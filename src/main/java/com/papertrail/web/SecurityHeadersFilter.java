package com.papertrail.web;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * Servlet filter adding baseline security headers to every response —
 * REST, raw servlets, and static files alike.
 *
 * <ul>
 *   <li>{@code X-Content-Type-Options: nosniff} — browsers must not MIME-sniff
 *       downloads (defense against content-type confusion on user files).</li>
 *   <li>{@code X-Frame-Options: DENY} — the workspace can never be
 *       click-jacked inside another site's frame.</li>
 *   <li>{@code Referrer-Policy} — session URLs never leak as referrers.</li>
 * </ul>
 */
@WebFilter(urlPatterns = "/*", filterName = "securityHeadersFilter")
public class SecurityHeadersFilter implements Filter {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletResponse resp = (HttpServletResponse) response;
        resp.setHeader("X-Content-Type-Options", "nosniff");
        resp.setHeader("X-Frame-Options", "DENY");
        resp.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
        chain.doFilter(request, response);
    }
}
