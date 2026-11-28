package de.tum.cit.aet.lanyard.webapi.internal;

import de.tum.cit.aet.lanyard.platform.DomainProblem;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import tools.jackson.databind.json.JsonMapper;

@RestControllerAdvice
@org.springframework.core.annotation.Order(org.springframework.core.Ordered.HIGHEST_PRECEDENCE)
class ApiErrors {
    @ExceptionHandler(DomainProblem.class)
    ProblemDetail domain(DomainProblem error) {
        return problem(error.status(), error.code(), error.getMessage());
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    ProblemDetail invalidRequest() {
        return problem(422, "invalid_input", null);
    }

    static ProblemDetail problem(int status, String code, String detail) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.valueOf(status),
                detail == null ? HttpStatus.valueOf(status).getReasonPhrase() : detail);
        problem.setType(java.net.URI.create("about:blank"));
        problem.setProperty("code", code);
        return problem;
    }

    static void write(HttpServletResponse response, JsonMapper json, int status, String code) throws IOException {
        response.setStatus(status);
        response.setContentType("application/problem+json");
        json.writeValue(response.getOutputStream(), problem(status, code, null));
    }
}
