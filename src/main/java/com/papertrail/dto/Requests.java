package com.papertrail.dto;

/** Request bodies (records). Field names match the JSON the SPA sends. */
public final class Requests {

    private Requests() {
    }

    public record OtpRequest(String email) {
    }

    public record VerifyRequest(String email, String code) {
    }

    public record DemoLoginRequest(String role) {
    }

    public record UserCreateRequest(String name, String email, String role) {
    }

    public record UserPatchRequest(String role, Boolean active) {
    }

    public record RolePermissionsRequest(java.util.List<String> permissions) {
    }

    public record CategoryRequest(String name, String description) {
    }

    public record DocumentPatchRequest(String title, String description,
                                       Long category_id, String tags) {
    }
}
