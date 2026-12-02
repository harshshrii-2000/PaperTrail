package com.papertrail.util;

import com.papertrail.entity.BaseEntity;
import com.papertrail.exception.ResourceNotFoundException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

/**
 * Small shared helpers.
 */
public final class EntityUtils {

    private EntityUtils() {
    }

    /**
     * Current UTC time as an ISO-8601 string (matches the stored format).
     *
     * @return e.g. "2026-10-07T22:40:00Z"
     */
    public static String nowIso() {
        return Instant.now().truncatedTo(ChronoUnit.SECONDS).toString();
    }

    /**
     * Bounded-generic helper: unwrap an {@link Optional} entity or throw 404.
     * The bound {@code <T extends BaseEntity>} lets one method serve every
     * entity type with full type safety (generics).
     *
     * @param optional  the DAO result
     * @param message   404 message when empty
     * @param <T>       any entity type
     * @return the entity
     * @throws ResourceNotFoundException when empty
     */
    public static <T extends BaseEntity> T requireFound(Optional<T> optional, String message) {
        return optional.orElseThrow(() -> new ResourceNotFoundException(message));
    }

    /**
     * Null-safe trim: {@code null} stays {@code null}, otherwise trimmed.
     *
     * @param s input
     * @return trimmed string or null
     */
    public static String trimToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t;
    }
}
