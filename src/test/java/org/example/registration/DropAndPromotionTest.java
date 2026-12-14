package org.example.registration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Drop, FIFO promotion and the eligibility policy: T05, T06, T08–T10, T12–T15, T24, T25.
 * Policy under test: an ineligible waiting learner is skipped and keeps their position (D02);
 * promotion happens on a successful drop and when a waiting learner regains eligibility while a
 * seat is vacant (D06, D11).
 */
class DropAndPromotionTest {

    private static final String OFFERING = "CS101";

    private static RegistrationService serviceWith(int capacity, String... learnerIds) {
        return new RegistrationService(new CourseOffering(OFFERING, capacity),
                java.util.Arrays.stream(learnerIds).map(id -> new Learner(id, true)).toList());
    }

    private static void enrollAll(RegistrationService service, String... learnerIds) {
        for (String id : learnerIds) {
            service.enroll(id, OFFERING);
        }
    }

    private static void assertState(RegistrationService service, List<String> enrolled, List<String> waitlist) {
        RegistrationSnapshot snapshot = service.snapshot();
        assertEquals(enrolled, snapshot.enrolled(), "enrolled");
        assertEquals(waitlist, snapshot.waitlist(), "waitlist");
    }

    private static DropResult dropped(String... promoted) {
        return new DropResult(DropResult.Status.DROPPED, List.of(promoted));
    }

    @Test
    void t05_dropWithEmptyWaitlistOpensSeat() {
        RegistrationService service = serviceWith(2, "E1", "E2");
        enrollAll(service, "E1", "E2");

        assertEquals(dropped(), service.drop("E1", OFFERING));
        assertState(service, List.of("E2"), List.of());
        assertEquals(1, service.snapshot().availableSeats());
    }

    @Test
    void t06_dropPromotesEarliestWaitingLearnerAndKeepsRestInOrder() {
        RegistrationService service = serviceWith(1, "E1", "A", "B", "C");
        enrollAll(service, "E1", "A", "B", "C");
        assertState(service, List.of("E1"), List.of("A", "B", "C"));

        assertEquals(dropped("A"), service.drop("E1", OFFERING));
        assertState(service, List.of("A"), List.of("B", "C"));
    }

    @Test
    void t08_ineligibleFrontLearnerIsSkippedButKeepsPosition() {
        RegistrationService service = serviceWith(1, "E1", "A", "B", "C");
        enrollAll(service, "E1", "A", "B", "C");
        service.updateEligibility("A", false);

        assertEquals(dropped("B"), service.drop("E1", OFFERING));
        assertState(service, List.of("B"), List.of("A", "C"));
    }

    @Test
    void t09_allWaitingIneligibleLeavesSeatVacantAndQueueUnchanged() {
        RegistrationService service = serviceWith(1, "E1", "A", "B");
        enrollAll(service, "E1", "A", "B");
        service.updateEligibility("A", false);
        service.updateEligibility("B", false);

        assertEquals(dropped(), service.drop("E1", OFFERING));
        assertState(service, List.of(), List.of("A", "B"));
        assertEquals(1, service.snapshot().availableSeats());
    }

    @Test
    void t10_skippedLearnerRegainsOriginalPriorityAtNextDrop() {
        RegistrationService service = serviceWith(2, "E1", "E2", "A", "B", "C");
        enrollAll(service, "E1", "E2", "A", "B", "C");
        service.updateEligibility("A", false);
        assertEquals(dropped("B"), service.drop("E1", OFFERING));

        // Seats are full, so regaining eligibility does not promote; A stays ahead of C.
        assertEquals(new EligibilityUpdateResult(EligibilityUpdateResult.Status.UPDATED, List.of()),
                service.updateEligibility("A", true));
        assertState(service, List.of("E2", "B"), List.of("A", "C"));

        assertEquals(dropped("A"), service.drop("E2", OFFERING));
        assertState(service, List.of("B", "A"), List.of("C"));
    }

    @Test
    void t12_dropByWaitlistedOrNeverEnrolledLearnerIsRejectedWithoutPromotion() {
        RegistrationService service = serviceWith(1, "E1", "A", "N");
        enrollAll(service, "E1", "A");

        assertEquals(DropResult.rejected(DropResult.Status.NOT_ENROLLED), service.drop("A", OFFERING));
        assertEquals(DropResult.rejected(DropResult.Status.NOT_ENROLLED), service.drop("N", OFFERING));
        assertState(service, List.of("E1"), List.of("A"));
    }

    @Test
    void t12_repeatedDropIsRejectedAndDoesNotPromoteTwice() {
        RegistrationService service = serviceWith(1, "E1", "A", "B");
        enrollAll(service, "E1", "A", "B");

        assertEquals(dropped("A"), service.drop("E1", OFFERING));
        assertEquals(DropResult.rejected(DropResult.Status.NOT_ENROLLED), service.drop("E1", OFFERING));
        assertState(service, List.of("A"), List.of("B"));
    }

    @ParameterizedTest(name = "[{index}] learner={0}, offering={1} -> {2}")
    @CsvSource(nullValues = "NULL", value = {
            "NULL, CS101, INVALID_REQUEST",
            "'  ', CS101, INVALID_REQUEST",
            "E1,   NULL,  INVALID_REQUEST",
            "ZZ,   CS101, LEARNER_NOT_FOUND",
            "E1,   MA201, OFFERING_NOT_FOUND"
    })
    void t11_invalidDropRequestsChangeNothing(String learnerId, String offeringId, DropResult.Status expected) {
        RegistrationService service = serviceWith(1, "E1", "A");
        enrollAll(service, "E1", "A");

        assertEquals(DropResult.rejected(expected), service.drop(learnerId, offeringId));
        assertState(service, List.of("E1"), List.of("A"));
    }

    @Test
    void t13_droppedLearnerMayEnrollAgainWithoutOldPriority() {
        RegistrationService service = serviceWith(1, "E1", "A");
        enrollAll(service, "E1", "A");
        service.drop("E1", OFFERING); // A promoted

        assertEquals(EnrollmentStatus.WAITLISTED, service.enroll("E1", OFFERING));
        assertState(service, List.of("A"), List.of("E1"));
        assertEquals(EnrollmentStatus.ALREADY_WAITLISTED, service.enroll("E1", OFFERING));
    }

    @Test
    void t14_vacanciesLeftByIneligibleQueueAreFilledAsEligibilityReturns() {
        RegistrationService service = serviceWith(3, "E1", "E2", "E3", "A", "B", "C");
        enrollAll(service, "E1", "E2", "E3", "A", "B", "C");
        service.updateEligibility("A", false);
        service.updateEligibility("B", false);
        service.updateEligibility("C", false);
        service.drop("E1", OFFERING);
        service.drop("E2", OFFERING);
        assertState(service, List.of("E3"), List.of("A", "B", "C"));

        assertEquals(new EligibilityUpdateResult(EligibilityUpdateResult.Status.UPDATED, List.of("C")),
                service.updateEligibility("C", true));
        assertEquals(new EligibilityUpdateResult(EligibilityUpdateResult.Status.UPDATED, List.of("A")),
                service.updateEligibility("A", true));
        assertState(service, List.of("E3", "C", "A"), List.of("B"));

        // No seat left: B regains eligibility but keeps waiting at the front.
        assertEquals(new EligibilityUpdateResult(EligibilityUpdateResult.Status.UPDATED, List.of()),
                service.updateEligibility("B", true));
        assertState(service, List.of("E3", "C", "A"), List.of("B"));
    }

    @Test
    void t15_waitingLearnerWhoRegainsEligibilityGetsVacantSeatBeforeNewcomer() {
        RegistrationService service = serviceWith(1, "E1", "A", "N");
        enrollAll(service, "E1", "A");
        service.updateEligibility("A", false);
        service.drop("E1", OFFERING);
        assertState(service, List.of(), List.of("A"));

        service.updateEligibility("A", true);
        assertEquals(EnrollmentStatus.WAITLISTED, service.enroll("N", OFFERING));
        assertState(service, List.of("A"), List.of("N"));
    }

    @Test
    void enrolledLearnerWhoLosesEligibilityKeepsSeat() {
        RegistrationService service = serviceWith(1, "E1", "A");
        enrollAll(service, "E1", "A");

        assertEquals(new EligibilityUpdateResult(EligibilityUpdateResult.Status.UPDATED, List.of()),
                service.updateEligibility("E1", false));
        assertState(service, List.of("E1"), List.of("A"));
    }

    @Test
    void eligibilityUpdateRejectsInvalidOrUnknownLearner() {
        RegistrationService service = serviceWith(1, "E1");
        assertEquals(EligibilityUpdateResult.rejected(EligibilityUpdateResult.Status.INVALID_REQUEST),
                service.updateEligibility(" ", true));
        assertEquals(EligibilityUpdateResult.rejected(EligibilityUpdateResult.Status.INVALID_REQUEST),
                service.updateEligibility(null, true));
        assertEquals(EligibilityUpdateResult.rejected(EligibilityUpdateResult.Status.LEARNER_NOT_FOUND),
                service.updateEligibility("ZZ", true));
    }

    @Test
    void ineligibleLearnerIsNeverPromotedEvenWhenAlone() {
        RegistrationService service = serviceWith(1, "E1", "A");
        enrollAll(service, "E1", "A");
        service.updateEligibility("A", false);

        service.drop("E1", OFFERING);
        assertEquals(DropResult.rejected(DropResult.Status.NOT_ENROLLED), service.drop("A", OFFERING));
        assertState(service, List.of(), List.of("A"));
    }

    @Test
    void t24_droppedLearnerMayEnrollAgainWhileSeatIsFree() {
        RegistrationService service = serviceWith(2, "E1", "E2");
        enrollAll(service, "E1", "E2");
        service.drop("E1", OFFERING);

        assertEquals(EnrollmentStatus.ENROLLED, service.enroll("E1", OFFERING));
        assertState(service, List.of("E2", "E1"), List.of());
    }

    @Test
    void t25_eligibilityUpdateToSameValueChangesNothing() {
        RegistrationService service = serviceWith(1, "E1", "A", "B");
        enrollAll(service, "E1", "A", "B");
        service.updateEligibility("A", false);

        EligibilityUpdateResult noPromotion =
                new EligibilityUpdateResult(EligibilityUpdateResult.Status.UPDATED, List.of());
        assertEquals(noPromotion, service.updateEligibility("B", true));  // already eligible
        assertEquals(noPromotion, service.updateEligibility("A", false)); // already ineligible
        assertEquals(noPromotion, service.updateEligibility("E1", true)); // enrolled, already eligible
        assertState(service, List.of("E1"), List.of("A", "B"));
    }
}
