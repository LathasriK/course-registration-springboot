package org.example.registration.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of {@code POST /api/offerings/{offeringId}/enrollments}. */
public record EnrollmentRequest(@NotBlank @Size(max = 64) String learnerId) {
}
