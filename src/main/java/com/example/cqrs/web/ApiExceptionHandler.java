package com.example.cqrs.web;

import com.example.cqrs.core.DomainException;
import com.example.cqrs.query.ReadModelMissException;
import com.example.cqrs.write.OrderNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(OrderNotFoundException.class)
    public ResponseEntity<ApiError> orderNotFound(OrderNotFoundException failure) {
        return error(HttpStatus.NOT_FOUND, failure.getMessage());
    }

    @ExceptionHandler(ReadModelMissException.class)
    public ResponseEntity<ApiError> readModelMiss(ReadModelMissException failure) {
        return error(HttpStatus.NOT_FOUND, failure.getMessage());
    }

    @ExceptionHandler(DomainException.class)
    public ResponseEntity<ApiError> domain(DomainException failure) {
        return error(HttpStatus.CONFLICT, failure.getMessage());
    }

    @ExceptionHandler({
            IllegalArgumentException.class,
            MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class,
            MethodArgumentNotValidException.class
    })
    public ResponseEntity<ApiError> badRequest(Exception failure) {
        String message = failure.getMessage() == null ? "Invalid request" : failure.getMessage();
        return error(HttpStatus.BAD_REQUEST, message);
    }

    private ResponseEntity<ApiError> error(HttpStatus status, String message) {
        return ResponseEntity.status(status)
                .body(new ApiError(Instant.now(), status.value(), status.getReasonPhrase(), message));
    }
}
