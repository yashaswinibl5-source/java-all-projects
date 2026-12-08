package com.pm.urlshortner.dto;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;

public record CreateUrlRequest (
    @NotBlank(message = "Original URL is required")
    String originalUrl,
    Instant expiresAt
) {
}
