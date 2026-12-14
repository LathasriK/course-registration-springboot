package org.example.registration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.example.registration.InMemoryRegistrationStore.Change;
import org.junit.jupiter.api.Test;

/**
 * T27–T28: the repository boundary (D14). An operation that throws after editing its draft must
 * leave the published state untouched and the lock usable; "no change" results publish nothing.
 */
class InMemoryRegistrationStoreTest {

    private final InMemoryRegistrationStore store = new InMemoryRegistrationStore(
            new CourseOffering("CS101", 1), List.of(new Learner("A", true), new Learner("B", true)));
    private final RegistrationService service = new RegistrationService(store);

    @Test
    void t27_failureMidOperationLeavesPublishedStateIntactAndLockReleased() {
        service.enroll("A", "CS101");
        service.enroll("B", "CS101");
        RegistrationSnapshot before = service.snapshot();

        assertThrows(IllegalStateException.class, () -> store.update(state -> {
            RegistrationState.Draft draft = state.draft();
            draft.removeEnrollment("A");          // half of a drop-and-promote
            draft.removeFromWaitlist("B");
            draft.addEnrollment("B");
            throw new IllegalStateException("simulated failure before publish");
        }));

        assertEquals(before, service.snapshot(), "no partial update may be visible");
        DropResult afterFailure = service.drop("A", "CS101");   // lock was released; normal work continues
        assertEquals(DropResult.Status.DROPPED, afterFailure.status());
        assertEquals(List.of("B"), afterFailure.promoted());
    }

    @Test
    void t27_invariantViolationDuringPublishLeavesPublishedStateIntact() {
        service.enroll("A", "CS101");
        RegistrationSnapshot before = service.snapshot();

        assertThrows(IllegalStateException.class, () -> store.update(state -> {
            RegistrationState.Draft draft = state.draft();
            draft.addEnrollment("B");                // exceeds capacity 1
            return Change.publish(draft.publish(), "unreachable");
        }));

        assertEquals(before, service.snapshot());
    }

    @Test
    void t28_noChangeResultPublishesNothing() {
        RegistrationState[] seen = new RegistrationState[2];
        store.read(state -> seen[0] = state);
        assertEquals("rejected", store.update(state -> Change.none("rejected")));
        store.read(state -> seen[1] = state);
        assertSame(seen[0], seen[1], "state reference must not change for a rejected request");
    }
}
