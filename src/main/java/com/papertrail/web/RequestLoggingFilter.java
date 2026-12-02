package com.papertrail.web;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;

/**
 * Servlet filter logging every HTTP request: method, path, response status,
 * and duration in milliseconds.
 *
 * <p>Registered with {@code @WebFilter("/*")} (picked up by
 * {@code @ServletComponentScan}), so it wraps REST calls, raw servlets, and
 * static-file serving alike. A tiny {@link HttpServletResponseWrapper}
 * captures the status code, because the plain response object does not always
 * expose what the downstream handler set.
 */
@WebFilter(urlPatterns = "/*", filterName = "requestLoggingFilter")
public class RequestLoggingFilter implements Filter {

    private static final Logger log = LoggerFactory.getLogger(RequestLoggingFilter.class);

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        long start = System.currentTimeMillis();
        StatusCapture capture = new StatusCapture((HttpServletResponse) response);
        try {
            chain.doFilter(request, capture);
        } finally {
            HttpServletRequest req = (HttpServletRequest) request;
            long ms = System.currentTimeMillis() - start;
            log.info("[http] {} {} -> {} ({} ms)",
                    req.getMethod(), req.getRequestURI(), capture.getStatus(), ms);
        }
    }

    /** Response wrapper that remembers the status code set downstream. */
    static class StatusCapture extends HttpServletResponseWrapper {
        private int status = HttpServletResponse.SC_OK;

        StatusCapture(HttpServletResponse response) {
            super(response);
        }

        @Override
        public void setStatus(int sc) {
            status = sc;
            super.setStatus(sc);
        }

        @Override
        public void sendError(int sc) throws IOException {
            status = sc;
            super.sendError(sc);
        }

        @Override
        public void sendError(int sc, String msg) throws IOException {
            status = sc;
            super.sendError(sc, msg);
        }

        @Override
        public void sendRedirect(String location) throws IOException {
            status = HttpServletResponse.SC_FOUND;
            super.sendRedirect(location);
        }

        @Override
        public int getStatus() {
            return status;
        }
    }
}
