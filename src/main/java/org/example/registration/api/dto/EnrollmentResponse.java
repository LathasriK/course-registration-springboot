package org.example.registration.api.dto;

/** {@code outcome} is ENROLLED (201) or WAITLISTED (202). */
public record EnrollmentResponse(String offeringId, String learnerId, String outcome) {
}
