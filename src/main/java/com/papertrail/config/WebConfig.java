package com.papertrail.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

import java.io.IOException;

/**
 * Static + SPA resource wiring.
 *
 * <p>The marketing site lives at {@code classpath:/static/} (served at
 * {@code /} via Spring Boot's default welcome-page handling). The workspace
 * SPA lives at {@code classpath:/static/app/}; because it uses hash routing,
 * any {@code /app/**} path that is not a real file falls back to
 * {@code /app/index.html} — the custom {@link PathResourceResolver} below.
 * Real files (JS, CSS, assets) are served normally.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/app/**")
                .addResourceLocations("classpath:/static/app/")
                .resourceChain(true)
                .addResolver(new PathResourceResolver() {
                    @Override
                    protected Resource getResource(String resourcePath, Resource location)
                            throws IOException {
                        // "/app/" itself (or any directory path) is not a servable
                        // file — hash routes all resolve to the SPA entry point.
                        if (resourcePath == null || resourcePath.isEmpty()
                                || resourcePath.endsWith("/")) {
                            return super.getResource("index.html", location);
                        }
                        Resource found = super.getResource(resourcePath, location);
                        if (found != null) {
                            return found;
                        }
                        // SPA fallback: hash routes are not real files.
                        return super.getResource("index.html", location);
                    }
                });
    }
}
