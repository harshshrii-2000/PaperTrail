package com.papertrail.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/** Public user profile — the safe subset of fields sent to the browser. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PublicUser(
        Long id,
        String name,
        String email,
        String role,
        boolean active,
        List<String> permissions,  // present on /auth/me only
        @JsonProperty("isDemo") Boolean isDemo) {          // present on /auth/me only
}
