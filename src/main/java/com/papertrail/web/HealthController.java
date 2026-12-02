package com.papertrail.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

/** GET /api/health — liveness for load balancers and the SPA's status pill. */
@RestController
@RequestMapping("/api")
public class HealthController {

    /**
     * GET /api/health — liveness probe (status, version, current time).
     *
     * @return {@code {"status":"ok","version":"1.0.0","time":"..."}}
     */
    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok", "version", "1.0.0", "time", Instant.now().toString());
    }
}
