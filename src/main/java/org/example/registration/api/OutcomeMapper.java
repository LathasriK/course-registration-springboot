package org.example.registration.api;

import org.example.registration.DropResult;
import org.example.registration.EligibilityUpdateResult;
import org.example.registration.EnrollmentStatus;
import org.springframework.http.HttpStatus;

/** The only place that maps business outcomes to HTTP status codes. */
final class OutcomeMapper {

    private OutcomeMapper() {
    }

    static HttpStatus status(EnrollmentStatus outcome) {
        return switch (outcome) {
            case ENROLLED -> HttpStatus.CREATED;
            case WAITLISTED -> HttpStatus.ACCEPTED;
            case ALREADY_ENROLLED, ALREADY_WAITLISTED -> HttpStatus.CONFLICT;
            case PREREQUISITE_NOT_MET -> HttpStatus.UNPROCESSABLE_ENTITY;
            case LEARNER_NOT_FOUND, OFFERING_NOT_FOUND -> HttpStatus.NOT_FOUND;
            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
        };
    }

    static HttpStatus status(DropResult.Status outcome) {
        return switch (outcome) {
            case DROPPED -> HttpStatus.OK;
            case NOT_ENROLLED -> HttpStatus.CONFLICT;
            case LEARNER_NOT_FOUND, OFFERING_NOT_FOUND -> HttpStatus.NOT_FOUND;
            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
        };
    }

    static HttpStatus status(EligibilityUpdateResult.Status outcome) {
        return switch (outcome) {
            case UPDATED -> HttpStatus.OK;
            case LEARNER_NOT_FOUND, OFFERING_NOT_FOUND -> HttpStatus.NOT_FOUND;
            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
        };
    }

    static String detail(String outcome, String learnerId, String offeringId) {
        return switch (outcome) {
            case "ALREADY_ENROLLED" -> "Learner " + learnerId + " is already enrolled in " + offeringId;
            case "ALREADY_WAITLISTED" -> "Learner " + learnerId + " is already on the waitlist for " + offeringId;
            case "PREREQUISITE_NOT_MET" -> "Learner " + learnerId + " does not meet the prerequisite for " + offeringId;
            case "LEARNER_NOT_FOUND" -> "Unknown learner " + learnerId;
            case "OFFERING_NOT_FOUND" -> "Unknown offering " + offeringId;
            case "NOT_ENROLLED" -> "Learner " + learnerId + " holds no seat in " + offeringId;
            default -> "Invalid request";
        };
    }
}
