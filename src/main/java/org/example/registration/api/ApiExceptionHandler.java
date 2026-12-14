package org.example.registration.api;

import java.util.ArrayList;
import java.util.List;
import org.example.registration.api.dto.ApiError;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.lang.Nullable;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Centralised HTTP error handling. Every error, business or technical, is an RFC 9457 Problem
 * Details body with two extra members: {@code code} (stable, machine-readable) and {@code errors}
 * (field problems, empty unless validation failed).
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(RegistrationRejectedException.class)
    ResponseEntity<Object> handleRejected(RegistrationRejectedException ex, WebRequest request) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(ex.status(), ex.getMessage());
        return withCode(body, ex.code(), List.of(), ex.status());
    }

    /** Anything unexpected, such as a failed invariant check. The store published nothing. */
    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> handleUnexpected(Exception ex, WebRequest request) {
        log.error("Unexpected failure handling {}", request.getDescription(false), ex);
        ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "Unexpected error; no change was made");
        return withCode(body, "INTERNAL_ERROR", List.of(), HttpStatus.INTERNAL_SERVER_ERROR);
    }

    /** Framework-detected errors (validation, malformed JSON, media type, method, unknown path). */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, @Nullable Object body, HttpHeaders headers,
                                                             HttpStatusCode statusCode, WebRequest request) {
        ProblemDetail problem = body instanceof ProblemDetail pd ? pd : ProblemDetail.forStatus(statusCode);
        List<ApiError> errors = new ArrayList<>();
        String code;
        if (ex instanceof MethodArgumentNotValidException invalid) {
            code = "VALIDATION_FAILED";
            for (FieldError error : invalid.getBindingResult().getFieldErrors()) {
                errors.add(new ApiError(error.getField(), error.getDefaultMessage()));
            }
            problem.setDetail("Request failed validation");
        } else if (ex instanceof HandlerMethodValidationException invalid) {
            code = "VALIDATION_FAILED";
            invalid.getParameterValidationResults().forEach(result -> result.getResolvableErrors().forEach(error ->
                    errors.add(new ApiError(error instanceof FieldError field ? field.getField()
                            : result.getMethodParameter().getParameterName(), error.getDefaultMessage()))));
            problem.setDetail("Request failed validation");
        } else if (ex instanceof HttpMessageNotReadableException) {
            code = "MALFORMED_REQUEST";
            problem.setDetail("Request body is missing, not valid JSON, or has unknown or wrongly typed fields");
        } else if (ex instanceof HttpMediaTypeNotSupportedException) {
            code = "UNSUPPORTED_MEDIA_TYPE";
        } else if (ex instanceof HttpRequestMethodNotSupportedException) {
            code = "METHOD_NOT_ALLOWED";
        } else if (ex instanceof NoResourceFoundException) {
            code = "NOT_FOUND";
        } else {
            code = HttpStatus.valueOf(statusCode.value()).name();
        }
        if (problem.getDetail() == null) {
            problem.setDetail(problem.getTitle());
        }
        return withCode(problem, code, errors, statusCode, headers);
    }

    private static ResponseEntity<Object> withCode(ProblemDetail problem, String code, List<ApiError> errors,
                                                   HttpStatusCode status) {
        return withCode(problem, code, errors, status, new HttpHeaders());
    }

    private static ResponseEntity<Object> withCode(ProblemDetail problem, String code, List<ApiError> errors,
                                                   HttpStatusCode status, HttpHeaders headers) {
        problem.setProperty("code", code);
        problem.setProperty("errors", errors);
        return ResponseEntity.status(status).headers(headers).body(problem);
    }
}
