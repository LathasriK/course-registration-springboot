package org.example.registration;

/**
 * A known learner. {@code eligible} stands in for "has completed the prerequisite"; it is read
 * at the moment of enrollment or promotion (D05), never cached elsewhere.
 */
public record Learner(String id, boolean eligible) {

    public Learner {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Learner id must not be blank");
        }
    }

    Learner withEligibility(boolean newEligibility) {
        return new Learner(id, newEligibility);
    }
}
