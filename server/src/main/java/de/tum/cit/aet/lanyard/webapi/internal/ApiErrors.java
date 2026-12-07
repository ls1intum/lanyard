package de.tum.cit.aet.lanyard.webapi.internal;

import java.io.IOException;
import java.net.URI;

import jakarta.servlet.http.HttpServletResponse;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import tools.jackson.databind.json.JsonMapper;

import de.tum.cit.aet.lanyard.platform.DomainProblem;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
class ApiErrors {

    private static final System.Logger LOG = System.getLogger(ApiErrors.class.getName());

    @ExceptionHandler(DomainProblem.class)
    ProblemDetail domain(DomainProblem error) {
        return problem(error.status(), error.code(), error.getMessage());
    }

    @ExceptionHandler({ MethodArgumentNotValidException.class, HandlerMethodValidationException.class,
            HttpMessageNotReadableException.class, MissingServletRequestParameterException.class })
    ProblemDetail invalidRequest() {
        return problem(422, "invalid_input", null);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ProblemDetail typeMismatch(MethodArgumentTypeMismatchException error) {
        // A malformed ID in the path names nothing that can exist; a malformed query value is invalid input.
        return error.getParameter().hasParameterAnnotation(PathVariable.class) ? problem(404, "not_found", null)
                : problem(422, "invalid_input", null);
    }

    /**
     * Spring MVC's own exceptions, such as an unknown path or an unsupported method, keep their status but get a
     * {@code code} like every other problem. Anything else is a bug: log it and answer 500.
     */
    @ExceptionHandler(Exception.class)
    ProblemDetail unexpected(Exception error) {
        if (error instanceof ErrorResponse framework) {
            int status = framework.getStatusCode().value();
            String code = switch (status) {
                case 404 -> "not_found";
                case 405 -> "method_not_allowed";
                case 406 -> "not_acceptable";
                case 415 -> "unsupported_media_type";
                default -> status < 500 ? "invalid_input" : "internal_error";
            };
            return problem(status, code, null);
        }
        LOG.log(System.Logger.Level.ERROR, "Unexpected error while handling a request", error);
        return problem(500, "internal_error", null);
    }

    static ProblemDetail problem(int status, String code, String detail) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.valueOf(status),
                detail == null ? HttpStatus.valueOf(status).getReasonPhrase() : detail);
        problem.setType(URI.create("about:blank"));
        problem.setProperty("code", code);
        return problem;
    }

    static void write(HttpServletResponse response, JsonMapper json, int status, String code) throws IOException {
        response.setStatus(status);
        response.setContentType("application/problem+json");
        json.writeValue(response.getOutputStream(), problem(status, code, null));
    }
}
