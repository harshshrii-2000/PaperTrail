package com.papertrail.dto;

import java.util.List;

/** Document JSON shape (matches the reference implementation exactly). */
public record DocumentDto(
        Long id,
        String title,
        String description,
        String category,
        Long category_id,
        List<String> tags,
        String owner,
        Long owner_id,
        int current_version,
        boolean deleted,
        String created_at,
        String updated_at,
        List<VersionDto> versions) { // present on detail only; null otherwise
}
