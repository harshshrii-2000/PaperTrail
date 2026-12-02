package com.papertrail.util;

import com.papertrail.entity.User;
import com.papertrail.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for {@link EntityUtils} — the shared helpers (bounded generics,
 * timestamps, null-safe trim). Pure unit tests: no Spring context, no database.
 */
class EntityUtilsTest {

    @Test
    void requireFoundReturnsEntityWhenPresent() {
        User u = new User();
        u.setName("Ada");
        assertSame(u, EntityUtils.requireFound(Optional.of(u), "missing"));
    }

    @Test
    void requireFoundThrows404WhenEmpty() {
        ResourceNotFoundException ex = assertThrows(ResourceNotFoundException.class,
                () -> EntityUtils.requireFound(Optional.empty(), "User not found."));
        assertEquals("User not found.", ex.getMessage());
        assertEquals(org.springframework.http.HttpStatus.NOT_FOUND, ex.getStatus());
    }

    @Test
    void nowIsoIsUtcIso8601() {
        String now = EntityUtils.nowIso();
        assertTrue(now.matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z"),
                "expected ISO-8601 UTC, got: " + now);
        assertDoesNotThrow(() -> java.time.Instant.parse(now));
    }

    @Test
    void trimToNullKeepsNullAndTrims() {
        assertNull(EntityUtils.trimToNull(null));
        assertEquals("abc", EntityUtils.trimToNull("  abc  "));
        assertEquals("", EntityUtils.trimToNull("   "));
    }
}
