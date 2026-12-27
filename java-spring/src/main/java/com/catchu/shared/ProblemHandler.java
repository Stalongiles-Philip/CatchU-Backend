package com.catchu.shared;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Every error leaves the server as an RFC 7807 application/problem+json body, with the
 * contract's machine-readable {@code code}. Clients branch on the code, never on the text.
 *
 * <p>The parent class covers Spring's own errors, such as an unknown path. Spring fills in
 * "instance" with the request path.
 */
@RestControllerAdvice
class ProblemHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ProblemHandler.class);
    private static final String CODE = "code";

    @ExceptionHandler
    ResponseEntity<ProblemDetail> onUnauthorized(UnauthorizedException error) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .body(problem(HttpStatus.UNAUTHORIZED, error.getMessage(), "UNAUTHORIZED"));
    }

    @ExceptionHandler
    ProblemDetail onBadRequest(BadRequestException error) {
        return problem(HttpStatus.BAD_REQUEST, error.getMessage(), "VALIDATION_FAILED");
    }

    @ExceptionHandler
    ProblemDetail onUnavailable(ServiceUnavailableException error) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, error.getMessage(), error.getCode());
    }

    @ExceptionHandler
    ProblemDetail onUnexpected(RuntimeException error) {
        log.error("Unhandled error", error);
        return problem(
                HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong on the server", "INTERNAL_ERROR");
    }

    /** Adds a code to the problems that Spring builds for its own errors. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception error, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ResponseEntity<Object> response = super.handleExceptionInternal(error, body, headers, status, request);
        if (response != null && response.getBody() instanceof ProblemDetail problem
                && (problem.getProperties() == null || !problem.getProperties().containsKey(CODE))) {
            problem.setProperty(CODE, codeFor(status));
        }
        return response;
    }

    private static ProblemDetail problem(HttpStatus status, String detail, String code) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty(CODE, code);
        return problem;
    }

    private static String codeFor(HttpStatusCode status) {
        return switch (status.value()) {
            case 400 -> "VALIDATION_FAILED";
            case 401 -> "UNAUTHORIZED";
            case 403 -> "FORBIDDEN";
            case 404 -> "NOT_FOUND";
            case 405 -> "METHOD_NOT_ALLOWED";
            case 406, 415 -> "UNSUPPORTED_MEDIA_TYPE";
            default -> status.is5xxServerError() ? "INTERNAL_ERROR" : "HTTP_" + status.value();
        };
    }
}
