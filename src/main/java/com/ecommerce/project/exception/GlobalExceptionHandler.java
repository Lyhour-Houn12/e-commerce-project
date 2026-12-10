package com.ecommerce.project.exception;

import com.ecommerce.project.payload.APIResponse;
import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleMethodArgumentNotValidException(MethodArgumentNotValidException e){
        Map<String, String> response = new HashMap<>();
        e.getBindingResult().getAllErrors().forEach((error) -> {
            String fieldName = ((FieldError) error).getField();
            String errorMessage = error.getDefaultMessage();
            response.put(fieldName, errorMessage);
        });
        return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
    }

    /** Entity-level validation (e.g. @Size on Address) that fails when saving. */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Map<String, String>> handleConstraintViolationException(ConstraintViolationException e){
        Map<String, String> response = new HashMap<>();
        e.getConstraintViolations().forEach(violation ->
                response.put(violation.getPropertyPath().toString(), violation.getMessage()));
        return new ResponseEntity<>(response, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<APIResponse> handleResourceNotFoundException(ResourceNotFoundException e){
        return error(e.getMessage(), HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler(APIException.class)
    public ResponseEntity<APIResponse> handleAPIException(APIException e){
        return error(e.getMessage(), HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(AuthException.class)
    public ResponseEntity<APIResponse> handleAuthException(AuthException e){
        return error(e.getMessage(), HttpStatus.UNAUTHORIZED);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<APIResponse> handleAccessDeniedException(AccessDeniedException e){
        return error(e.getMessage() != null ? e.getMessage() : "Access denied", HttpStatus.FORBIDDEN);
    }

    /** E.g. deleting a product, category or address that an existing order still uses. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<APIResponse> handleDataIntegrityViolationException(DataIntegrityViolationException e){
        return error("This item can't be changed or deleted because other records (such as orders) still use it.", HttpStatus.CONFLICT);
    }

    /** An unknown sortBy field, e.g. ?sortBy=doesNotExist. */
    @ExceptionHandler(PropertyReferenceException.class)
    public ResponseEntity<APIResponse> handlePropertyReferenceException(PropertyReferenceException e){
        return error("Invalid sort field: " + e.getPropertyName(), HttpStatus.BAD_REQUEST);
    }

    private ResponseEntity<APIResponse> error(String message, HttpStatus status) {
        APIResponse body = new APIResponse();
        body.setMessage(message);
        body.setStatus(false);
        return new ResponseEntity<>(body, status);
    }
}
