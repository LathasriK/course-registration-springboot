package org.example.registration.api.dto;

/** One field-level validation problem inside an error response's {@code errors} list. */
public record ApiError(String field, String message) {
}
