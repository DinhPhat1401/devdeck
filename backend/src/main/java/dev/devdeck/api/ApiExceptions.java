package dev.devdeck.api;

import java.util.List;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import lombok.extern.slf4j.Slf4j;

@RestControllerAdvice
@Slf4j
public class ApiExceptions {
    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    ResponseEntity<?> invalidJson() {
        return ResponseEntity.badRequest().body(ApiResponse.failure(400, "Invalid JSON request", List.of()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<?> invalid(MethodArgumentNotValidException ex) {
        var errors = ex.getBindingResult().getFieldErrors().stream()
                .map(field -> field.getField() + ": " + field.getDefaultMessage()).toList();
        return ResponseEntity.badRequest().body(ApiResponse.failure(400, "Invalid request", errors));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<?> invalidParameter(ConstraintViolationException ex) {
        var errors = ex.getConstraintViolations().stream()
                .map(v -> v.getPropertyPath() + ": " + v.getMessage()).toList();
        return ResponseEntity.badRequest().body(ApiResponse.failure(400, "Invalid request", errors));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<?> handle(Exception ex) {
        if (ex instanceof ErrorResponse error) {
            int status = error.getStatusCode().value();
            return ResponseEntity.status(status).headers(error.getHeaders())
                    .body(ApiResponse.failure(status, "Request failed", List.of()));
        }
        log.error("Unhandled request failure", ex);
        return ResponseEntity.internalServerError().body(ApiResponse.failure(500, "Internal server error", List.of()));
    }
}
