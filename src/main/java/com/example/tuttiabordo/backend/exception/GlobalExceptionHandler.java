package com.example.tuttiabordo.backend.exception;

import com.example.tuttiabordo.backend.dto.ApiErrorResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

/**
 * Gestore centralizzato delle eccezioni REST: intercetta gli errori applicativi e di validazione
 * e li serializza in un formato JSON uniforme ({@link ApiErrorResponse}), evitando di esporre
 * stack trace interni ai client.
 * <p>
 * Mappa gli stati HTTP in modo semantico:
 * <ul>
 *     <li>{@code 401 Unauthorized}: credenziali non valide ({@link InvalidCredentialsException})</li>
 *     <li>{@code 404 Not Found}: corsa o linea inesistente ({@link ResourceNotFoundException})</li>
 *     <li>{@code 409 Conflict}: transizione di stato vietata o corsa già guidata da altro autista
 *         ({@link TripStateConflictException})</li>
 *     <li>{@code 400 Bad Request}: errori di validazione Bean Validation o precondizioni violate</li>
 * </ul>
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidCredentials(InvalidCredentialsException ex) {
        return build(HttpStatus.UNAUTHORIZED, ex.getMessage());
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(ResourceNotFoundException ex) {
        return build(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(TripStateConflictException.class)
    public ResponseEntity<ApiErrorResponse> handleConflict(TripStateConflictException ex) {
        return build(HttpStatus.CONFLICT, ex.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiErrorResponse> handleBadRequest(IllegalArgumentException ex) {
        return build(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    /** Aggrega tutti gli errori dei campi annotati con {@code @Valid} in un unico messaggio leggibile. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        String msg = ex.getBindingResult().getFieldErrors().stream()
                .map(err -> err.getField() + ": " + err.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return build(HttpStatus.BAD_REQUEST, msg);
    }

    private ResponseEntity<ApiErrorResponse> build(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(new ApiErrorResponse(
                status.value(),
                status.getReasonPhrase(),
                message == null ? status.getReasonPhrase() : message,
                System.currentTimeMillis()));
    }
}
