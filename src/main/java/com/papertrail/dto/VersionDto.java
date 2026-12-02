package com.papertrail.dto;

/** Version JSON shape (uploader name resolved, like the reference). */
public record VersionDto(
        int version_no,
        String file_name,
        long file_size,
        String checksum,
        String uploaded_by,
        String uploaded_at) {
}
