package com.splitwise.expensetracker.security;

import com.splitwise.expensetracker.model.User;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {

    private final JwtService jwtService = new JwtService(
            "test-secret-key-at-least-32-characters-long-1234",
            900_000L
    );

    @Test
    void generateAndExtractPrincipal_succeedsForValidToken() {
        User user = new User("Sandeep", "sandeep@example.com", "hashed");
        ReflectionTestUtils.setField(user, "id", 42L);

        String token = jwtService.generateAccessToken(user);

        assertTrue(jwtService.isTokenValid(token));
        JwtService.UserPrincipal principal = jwtService.extractPrincipal(token);
        assertEquals(42L, principal.id());
        assertEquals("sandeep@example.com", principal.email());
    }

    @Test
    void isTokenValid_returnsFalseForTamperedOrExpiredToken() {
        User user = new User("Sandeep", "sandeep@example.com", "hashed");
        ReflectionTestUtils.setField(user, "id", 42L);
        String token = jwtService.generateAccessToken(user);

        String tampered = token.substring(0, token.length() - 4) + "XXXX";
        assertFalse(jwtService.isTokenValid(tampered));

        JwtService expiredJwtService = new JwtService(
                "test-secret-key-at-least-32-characters-long-1234",
                -1_000L
        );
        String expiredToken = expiredJwtService.generateAccessToken(user);
        assertFalse(jwtService.isTokenValid(expiredToken));
    }
}
