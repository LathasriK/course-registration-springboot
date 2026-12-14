package org.example.registration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Invariant guard on the immutable state (D12). A state that breaks an invariant can never be
 * constructed, so it can never be published by the service (partial coverage of T20).
 */
class RegistrationStateTest {

    private static final CourseOffering OFFERING = new CourseOffering("CS101", 1);
    private static final Map<String, Learner> LEARNERS = Map.of(
            "A", new Learner("A", true),
            "B", new Learner("B", true),
            "X", new Learner("X", false));

    @Test
    void acceptsConsistentState() {
        RegistrationState state = new RegistrationState(OFFERING, LEARNERS, Set.of("A"), Set.of("B", "X"));
        assertTrue(state.isEnrolled("A"));
        assertTrue(state.isWaitlisted("B"));
    }

    @Test
    void rejectsEnrollmentAboveCapacity() {
        assertThrows(IllegalStateException.class,
                () -> new RegistrationState(OFFERING, LEARNERS, Set.of("A", "B"), Set.of()));
    }

    @Test
    void rejectsLearnerBothEnrolledAndWaitlisted() {
        assertThrows(IllegalStateException.class,
                () -> new RegistrationState(OFFERING, LEARNERS, Set.of("A"), Set.of("A")));
    }

    @Test
    void rejectsUnknownLearnerIds() {
        assertThrows(IllegalStateException.class,
                () -> new RegistrationState(OFFERING, LEARNERS, Set.of("ghost"), Set.of()));
        assertThrows(IllegalStateException.class,
                () -> new RegistrationState(OFFERING, LEARNERS, Set.of(), Set.of("ghost")));
    }

    @Test
    void rejectsVacancyWhileEligibleLearnerWaits() {
        // D11 invariant: no vacant seat while an eligible learner is waiting.
        assertThrows(IllegalStateException.class,
                () -> new RegistrationState(OFFERING, LEARNERS, Set.of(), Set.of("B")));
    }

    @Test
    void allowsVacancyWhenOnlyIneligibleLearnersWait() {
        RegistrationState state = new RegistrationState(OFFERING, LEARNERS, Set.of(), Set.of("X"));
        assertEquals(List.of("X"), state.snapshot().waitlist());
    }

    @Test
    void draftChangesDoNotLeakIntoOriginalUntilPublished() {
        RegistrationState original = new RegistrationState(OFFERING, LEARNERS, Set.of("A"), Set.of("X"));
        RegistrationState.Draft draft = original.draft();
        draft.removeEnrollment("A");
        draft.removeFromWaitlist("X");

        assertTrue(original.isEnrolled("A"), "original must be untouched by draft edits");
        assertTrue(original.isWaitlisted("X"));

        RegistrationState published = draft.publish();
        assertEquals(List.of(), published.snapshot().enrolled());
        assertEquals(List.of(), published.snapshot().waitlist());
    }

    @Test
    void failedPublishLeavesOriginalIntact() {
        RegistrationState original = new RegistrationState(OFFERING, LEARNERS, Set.of("A"), Set.of());
        RegistrationState.Draft draft = original.draft();
        draft.addEnrollment("B"); // would exceed capacity 1

        assertThrows(IllegalStateException.class, draft::publish);
        assertEquals(List.of("A"), original.snapshot().enrolled());
    }
}
