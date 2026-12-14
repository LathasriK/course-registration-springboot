package org.example.registration;

import java.util.List;

/**
 * Outcome of {@link RegistrationService#updateEligibility(String, boolean)}. {@code promoted} lists
 * learners moved into a vacant seat because of this update (D11); empty unless UPDATED.
 */
public record EligibilityUpdateResult(Status status, List<String> promoted) {

    public enum Status {
        /** The learner's prerequisite flag now has the requested value. */
        UPDATED,
        /** Learner id is null or blank. No change. */
        INVALID_REQUEST,
        /** No learner with this id is known. No change. */
        LEARNER_NOT_FOUND,
        /** The offering id does not match the offering managed by this service. No change. */
        OFFERING_NOT_FOUND
    }

    public EligibilityUpdateResult {
        promoted = List.copyOf(promoted);
    }

    static EligibilityUpdateResult rejected(Status status) {
        return new EligibilityUpdateResult(status, List.of());
    }
}
