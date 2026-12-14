package org.example.registration.api.dto;

import jakarta.validation.constraints.NotNull;

/** Body of {@code PUT /api/offerings/{offeringId}/learners/{learnerId}/eligibility}. */
public record EligibilityRequest(@NotNull Boolean eligible) {
}
