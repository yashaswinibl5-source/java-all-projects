package com.pm.urlshortner.dto;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;

public record CreateUrlRequest(
        @NotBlank(message = "originalUrl is required")
        String originalUrl,
        String customAlias,
        Instant expiresAt
) {}
