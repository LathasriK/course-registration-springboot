package org.example.registration.api;

import org.springframework.http.HttpStatus;

/**
 * A business outcome that the API reports as an error. Thrown only after the service has
 * returned, so it never interrupts a state change; the state is unchanged for every rejection.
 */
class RegistrationRejectedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String code;
    private final HttpStatus status;

    RegistrationRejectedException(String code, HttpStatus status, String detail) {
        super(detail);
        this.code = code;
        this.status = status;
    }

    String code() {
        return code;
    }

    HttpStatus status() {
        return status;
    }
}
