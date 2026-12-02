package com.papertrail.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * SPA entry point.
 *
 * <p>The workspace app uses hash routing, so the browser only ever requests
 * {@code /app/} (fragments are never sent). Spring's
 * {@code ResourceHttpRequestHandler} short-circuits <em>empty</em> lookup
 * paths and never consults resource resolvers, so the {@code /app/**}
 * resource handler in {@link com.papertrail.config.WebConfig} cannot serve
 * the directory itself — this controller forwards the exact SPA root to the
 * real {@code /app/index.html} file instead. Deeper unknown paths under
 * {@code /app/**} are still handled by the resource chain's index.html
 * fallback in {@code WebConfig}.
 */
@Controller
public class SpaController {

    /**
     * Serve the workspace SPA root — forwards {@code /app} and {@code /app/}
     * to the real {@code /app/index.html} file (see class Javadoc for why).
     *
     * @return forward to the SPA entry page
     */
    @GetMapping({"/app", "/app/"})
    public String appIndex() {
        return "forward:/app/index.html";
    }
}
