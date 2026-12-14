package org.example.registration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Enrollment behaviour: T01–T04, T07, T11, T22, T23. Every test checks the result and the full state. */
class EnrollTest {

    private static final String OFFERING = "CS101";

    private RegistrationService service;

    @BeforeEach
    void setUp() {
        service = new RegistrationService(new CourseOffering(OFFERING, 2), List.of(
                new Learner("A", true),
                new Learner("B", true),
                new Learner("C", true),
                new Learner("D", true),
                new Learner("X", false)));
    }

    private void assertState(List<String> enrolled, List<String> waitlist) {
        RegistrationSnapshot snapshot = service.snapshot();
        assertEquals(enrolled, snapshot.enrolled(), "enrolled");
        assertEquals(waitlist, snapshot.waitlist(), "waitlist");
    }

    @Test
    void t01_eligibleLearnerEnrollsWhileSeatsRemain() {
        assertEquals(EnrollmentStatus.ENROLLED, service.enroll("A", OFFERING));
        assertState(List.of("A"), List.of());
        assertEquals(1, service.snapshot().availableSeats());

        assertEquals(EnrollmentStatus.ENROLLED, service.enroll("B", OFFERING));
        assertState(List.of("A", "B"), List.of());
        assertEquals(0, service.snapshot().availableSeats());
    }

    @Test
    void t02_eligibleLearnersJoinWaitlistInRequestOrderWhenFull() {
        service.enroll("A", OFFERING);
        service.enroll("B", OFFERING);

        assertEquals(EnrollmentStatus.WAITLISTED, service.enroll("C", OFFERING));
        assertEquals(EnrollmentStatus.WAITLISTED, service.enroll("D", OFFERING));
        assertState(List.of("A", "B"), List.of("C", "D"));
    }

    @Test
    void t03_repeatRequestFromEnrolledLearnerChangesNothing() {
        service.enroll("A", OFFERING);

        assertEquals(EnrollmentStatus.ALREADY_ENROLLED, service.enroll("A", OFFERING));
        assertState(List.of("A"), List.of());
    }

    @Test
    void t04_repeatRequestFromWaitlistedLearnerKeepsOriginalPosition() {
        service.enroll("A", OFFERING);
        service.enroll("B", OFFERING);
        service.enroll("C", OFFERING);
        service.enroll("D", OFFERING);

        assertEquals(EnrollmentStatus.ALREADY_WAITLISTED, service.enroll("C", OFFERING));
        assertState(List.of("A", "B"), List.of("C", "D"));
    }

    @Test
    void t07_ineligibleLearnerIsRejectedWhenSeatsRemain() {
        assertEquals(EnrollmentStatus.PREREQUISITE_NOT_MET, service.enroll("X", OFFERING));
        assertState(List.of(), List.of());
    }

    @Test
    void t07_ineligibleLearnerIsNotWaitlistedWhenFull() {
        service.enroll("A", OFFERING);
        service.enroll("B", OFFERING);

        assertEquals(EnrollmentStatus.PREREQUISITE_NOT_MET, service.enroll("X", OFFERING));
        assertState(List.of("A", "B"), List.of());
    }

    @ParameterizedTest(name = "[{index}] learner={0}, offering={1} -> {2}")
    @CsvSource(nullValues = "NULL", value = {
            "NULL, CS101, INVALID_REQUEST",
            "'',   CS101, INVALID_REQUEST",
            "'  ', CS101, INVALID_REQUEST",
            "A,    NULL,  INVALID_REQUEST",
            "A,    '',    INVALID_REQUEST",
            "ZZ,   CS101, LEARNER_NOT_FOUND",
            "A,    MA201, OFFERING_NOT_FOUND"
    })
    void t11_invalidRequestsReturnClearResultWithoutChangingState(String learnerId, String offeringId,
                                                                   EnrollmentStatus expected) {
        service.enroll("A", OFFERING);
        service.enroll("B", OFFERING);
        service.enroll("C", OFFERING);

        assertEquals(expected, service.enroll(learnerId, offeringId));
        assertState(List.of("A", "B"), List.of("C"));
    }

    @Test
    void t22_waitlistedLearnerWhoBecameIneligibleAndAsksAgainKeepsPosition() {
        service.enroll("A", OFFERING);
        service.enroll("B", OFFERING);
        service.enroll("C", OFFERING);
        service.enroll("D", OFFERING);
        service.updateEligibility("C", false);

        // Duplicate check runs before the eligibility check: no rejection, no removal from the queue.
        assertEquals(EnrollmentStatus.ALREADY_WAITLISTED, service.enroll("C", OFFERING));
        assertState(List.of("A", "B"), List.of("C", "D"));
    }

    @Test
    void t23_rejectedLearnerWhoLaterMeetsPrerequisiteCanEnroll() {
        assertEquals(EnrollmentStatus.PREREQUISITE_NOT_MET, service.enroll("X", OFFERING));
        service.updateEligibility("X", true);

        // Eligibility is read at the moment of each request (D05); the earlier rejection leaves no trace.
        assertEquals(EnrollmentStatus.ENROLLED, service.enroll("X", OFFERING));
        assertState(List.of("X"), List.of());
    }
}
