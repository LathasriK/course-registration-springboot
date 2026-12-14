package org.example.registration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Construction rules for the immutable domain values (T19 and setup validation). */
class DomainTest {

    @Test
    void offeringKeepsIdAndPositiveCapacity() {
        CourseOffering offering = new CourseOffering("CS101-F26", 2);
        assertEquals("CS101-F26", offering.id());
        assertEquals(2, offering.capacity());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void offeringRejectsNonPositiveCapacity(int capacity) {
        assertThrows(IllegalArgumentException.class, () -> new CourseOffering("CS101-F26", capacity));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void offeringRejectsMissingId(String id) {
        assertThrows(IllegalArgumentException.class, () -> new CourseOffering(id, 1));
    }

    @Test
    void learnerKeepsIdAndEligibility() {
        Learner learner = new Learner("L1", true);
        assertEquals("L1", learner.id());
        assertTrue(learner.eligible());
        assertFalse(learner.withEligibility(false).eligible());
        assertTrue(learner.eligible(), "withEligibility must return a copy, not mutate");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void learnerRejectsMissingId(String id) {
        assertThrows(IllegalArgumentException.class, () -> new Learner(id, true));
    }
}
