package com.example.Instagram.exception;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;

import java.util.Map;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void handleAuthenticationException_returns401() {
        ResponseEntity<Map<String, Object>> response =
                handler.handleAuthenticationException(new BadCredentialsException("Bad credentials"));

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(Boolean.TRUE, response.getBody().get("error"));
        assertEquals("Bad credentials", response.getBody().get("message"));
    }

    @Test
    void handleRuntimeException_whenUnauthorizedMessage_returns401() {
        ResponseEntity<Map<String, Object>> response =
                handler.handleRuntimeException(new RuntimeException("Unauthorized: Please sign in"));

        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(Boolean.TRUE, response.getBody().get("error"));
        assertTrue(response.getBody().get("message").toString().contains("Unauthorized"));
    }

    @Test
    void handleAccessDeniedException_returns403() {
        ResponseEntity<Map<String, Object>> response =
                handler.handleAccessDeniedException(new AccessDeniedException("Access denied"));

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(Boolean.TRUE, response.getBody().get("error"));
        assertEquals("Access denied", response.getBody().get("message"));
    }

    @Test
    void handleRuntimeException_whenForbiddenMessage_returns403() {
        ResponseEntity<Map<String, Object>> response =
                handler.handleRuntimeException(new RuntimeException("Forbidden: You can only delete your own posts"));

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(Boolean.TRUE, response.getBody().get("error"));
    }

    @Test
    void handleNotFoundException_andNotFoundMessage_return404() {
        ResponseEntity<Map<String, Object>> directResponse =
                handler.handleNotFoundException(new NoSuchElementException("Missing"));
        assertEquals(HttpStatus.NOT_FOUND, directResponse.getStatusCode());

        ResponseEntity<Map<String, Object>> messageResponse =
                handler.handleRuntimeException(new RuntimeException("Post not found: 42"));
        assertEquals(HttpStatus.NOT_FOUND, messageResponse.getStatusCode());
        assertNotNull(messageResponse.getBody());
        assertEquals("Post not found: 42", messageResponse.getBody().get("message"));
    }

    @Test
    void handleRuntimeException_whenGenericRuntime_returns400() {
        ResponseEntity<Map<String, Object>> response =
                handler.handleRuntimeException(new RuntimeException("Username already taken"));

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(Boolean.TRUE, response.getBody().get("error"));
        assertEquals("Username already taken", response.getBody().get("message"));
    }

    @Test
    void handleGlobalException_returns500() {
        ResponseEntity<Map<String, Object>> response =
                handler.handleGlobalException(new Exception("Unexpected failure"));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(Boolean.TRUE, response.getBody().get("error"));
        assertEquals("Unexpected failure", response.getBody().get("message"));
    }
}
