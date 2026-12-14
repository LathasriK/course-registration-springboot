package org.example.registration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Service construction and snapshot safety (T19, T21). */
class RegistrationServiceSetupTest {

    @Test
    void newServiceStartsEmpty() {
        RegistrationService service = new RegistrationService(
                new CourseOffering("CS101", 2), List.of(new Learner("A", true)));

        RegistrationSnapshot snapshot = service.snapshot();
        assertEquals("CS101", snapshot.offeringId());
        assertEquals(2, snapshot.capacity());
        assertEquals(List.of(), snapshot.enrolled());
        assertEquals(List.of(), snapshot.waitlist());
        assertEquals(2, snapshot.availableSeats());
    }

    @Test
    void rejectsDuplicateLearnerIdsAtSetup() {
        List<Learner> learners = List.of(new Learner("A", true), new Learner("A", false));
        assertThrows(IllegalArgumentException.class,
                () -> new RegistrationService(new CourseOffering("CS101", 1), learners));
    }

    @Test
    void rejectsMissingSetupArguments() {
        assertThrows(NullPointerException.class, () -> new RegistrationService(null, List.of()));
        assertThrows(NullPointerException.class,
                () -> new RegistrationService(new CourseOffering("CS101", 1), null));
    }

    @Test
    void snapshotListsAreUnmodifiable() {
        RegistrationSnapshot snapshot = new RegistrationService(
                new CourseOffering("CS101", 1), List.of()).snapshot();
        assertThrows(UnsupportedOperationException.class, () -> snapshot.enrolled().add("X"));
        assertThrows(UnsupportedOperationException.class, () -> snapshot.waitlist().add("X"));
    }
}
