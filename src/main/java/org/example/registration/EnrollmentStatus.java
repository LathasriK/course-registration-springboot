package org.example.registration;

/** Outcome of {@link RegistrationService#enroll(String, String)}. Only ENROLLED and WAITLISTED change state. */
public enum EnrollmentStatus {
    /** A seat was free and the eligible learner now holds it. */
    ENROLLED,
    /** The offering was full; the eligible learner was appended to the back of the waitlist. */
    WAITLISTED,
    /** The learner already holds a seat. No change. */
    ALREADY_ENROLLED,
    /** The learner is already waiting. No change; queue position is kept. */
    ALREADY_WAITLISTED,
    /** The learner does not currently meet the prerequisite. Not enrolled and not waitlisted. */
    PREREQUISITE_NOT_MET,
    /** Learner id or offering id is null or blank. No change. */
    INVALID_REQUEST,
    /** No learner with this id is known. No change. */
    LEARNER_NOT_FOUND,
    /** The offering id does not match the offering managed by this service. No change. */
    OFFERING_NOT_FOUND
}
