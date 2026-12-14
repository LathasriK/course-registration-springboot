package org.example.registration;

import java.util.List;

/**
 * Outcome of {@link RegistrationService#drop(String, String)}. {@code promoted} lists the learners
 * moved from the waitlist into seats by this drop, in promotion order; empty unless DROPPED.
 */
public record DropResult(Status status, List<String> promoted) {

    public enum Status {
        /** The learner's seat was released and the freed seat offered to the waitlist. */
        DROPPED,
        /** The learner holds no seat (never enrolled, only waitlisted, or already dropped). No change. */
        NOT_ENROLLED,
        /** Learner id or offering id is null or blank. No change. */
        INVALID_REQUEST,
        /** No learner with this id is known. No change. */
        LEARNER_NOT_FOUND,
        /** The offering id does not match the offering managed by this service. No change. */
        OFFERING_NOT_FOUND
    }

    public DropResult {
        promoted = List.copyOf(promoted);
    }

    static DropResult rejected(Status status) {
        return new DropResult(status, List.of());
    }
}
