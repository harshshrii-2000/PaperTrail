package com.papertrail.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Generic paginated result (generics).
 *
 * <p>Field names match the reference implementation's JSON contract exactly:
 * {@code content}, {@code page}, {@code size}, {@code totalElements},
 * {@code totalPages}.
 *
 * @param <T> the element type
 */
public record PageResult<T>(
        List<T> content,
        int page,
        int size,
        @JsonProperty("totalElements") long totalElements,
        @JsonProperty("totalPages") int totalPages) {

    /**
     * Build a page from a fetched slice and a total count.
     *
     * @param content      the items on this page
     * @param page         zero-based page index
     * @param size         page size
     * @param totalElements total matching rows
     * @param <T>          element type
     * @return the page
     */
    public static <T> PageResult<T> of(List<T> content, int page, int size, long totalElements) {
        int totalPages = size == 0 ? 0 : (int) Math.ceil((double) totalElements / size);
        return new PageResult<>(List.copyOf(content), page, size, totalElements, totalPages);
    }
}
