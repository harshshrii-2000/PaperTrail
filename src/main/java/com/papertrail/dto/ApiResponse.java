package com.papertrail.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Generic API envelope (generics).
 *
 * <p>Used for simple success/error payloads where the JSON contract is just
 * {@code {"ok": true}} or {@code {"error": "..."}}. Null fields are omitted
 * from the serialized JSON so the wire format stays identical to the
 * reference implementation.
 *
 * @param <T> the payload type
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse<T>(Boolean ok, T data, String error) {

    /** Success envelope with no payload: {@code {"ok": true}}. */
    public static <T> ApiResponse<T> success() {
        return new ApiResponse<>(true, null, null);
    }

    /** Success envelope with a payload. */
    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(true, data, null);
    }

    /** Error envelope: {@code {"error": "..."}}. */
    public static <T> ApiResponse<T> error(String message) {
        return new ApiResponse<>(null, null, message);
    }
}
