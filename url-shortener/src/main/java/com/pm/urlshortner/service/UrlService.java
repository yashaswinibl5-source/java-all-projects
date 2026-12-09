package com.pm.urlshortner.service;

import com.pm.urlshortner.dto.CreateUrlRequest;
import com.pm.urlshortner.dto.UrlResponse;
import com.pm.urlshortner.model.ShortUrl;
import com.pm.urlshortner.repository.ShortUrlRepository;
import com.pm.urlshortner.util.Base62Encoder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class UrlService {

    private final ShortUrlRepository shortUrlRepository;
    private final String baseUrl;
    private final StringRedisTemplate redisTemplate;

    private static final Logger LOG = LoggerFactory.getLogger(UrlService.class);
    private static final String CACHE_KEY_PREFIX = "url:";
    private static final Pattern ALIAS_PATTERN = Pattern.compile("^[a-zA-Z0-9_-]{3,16}$");
    private static final Duration DEFAULT_CACHE_TTL = Duration.ofHours(24);
    private static final Set<String> RESERVED_ALIASES = Set.of(
            "api", "actuator", "swagger-ui", "v3", "error", "health"
    );

    public UrlService(ShortUrlRepository shortUrlRepository, @Value("${url.base-url}") String baseUrl, StringRedisTemplate redisTemplate) {
        this.shortUrlRepository = shortUrlRepository;
        this.redisTemplate = redisTemplate;
        this.baseUrl = baseUrl;
    }

    @Transactional
    public UrlResponse createShortUrl(CreateUrlRequest request) {
        validateHttpUrl(request.originalUrl());

        String shortCode = determineShortCode(request.customAlias());
        ShortUrl saved = shortUrlRepository.save(
                new ShortUrl(shortCode, request.originalUrl(), request.expiresAt())
        );

        return toResponse(saved);
    }

    private void validateHttpUrl(String rawUrl) {
        try {
            URI uri = URI.create(rawUrl);
            String scheme = uri.getScheme();
            if (scheme == null
                    || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))
                    || uri.getHost() == null) {
                throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid http/https URL");
        }
    }

    @Transactional(readOnly = true)
    public String resolveShortUrl(String shortCode) {
        String cacheKey = CACHE_KEY_PREFIX + shortCode;

        //check redis first
        String cachedUrl = redisTemplate.opsForValue().get(cacheKey);
        if (cachedUrl != null) {
            LOG.info("Cache hit for shortCode: {}", shortCode);
            return cachedUrl;
        }
       //cache miss fetch from db
        LOG.info("Cache miss for shortCode: {}. Fetching from database.", shortCode);

        ShortUrl shortUrl = shortUrlRepository.findByShortCode(shortCode)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Short URL not found"));

        if (shortUrl.isExpired()) {
            throw new ResponseStatusException(HttpStatus.GONE, "Short URL has expired");
        }
        // 3. Save in Redis with TTL
        Duration ttl = computeCacheTtl(shortUrl.getExpiresAt());
        if (!ttl.isZero() && !ttl.isNegative()) {
            redisTemplate.opsForValue().set(cacheKey, shortUrl.getOriginalUrl(), ttl);
        }

        return shortUrl.getOriginalUrl();
    }

    @Transactional(readOnly = true)
    public UrlResponse getUrlDetails(String shortCode) {
        return toResponse(findActiveUrl(shortCode));
    }

    @Transactional
    public void deleteShortUrl(String shortCode) {
        ShortUrl shortUrl = shortUrlRepository.findByShortCode(shortCode)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Short URL not found"));

        shortUrlRepository.delete(shortUrl);
        redisTemplate.delete(CACHE_KEY_PREFIX + shortCode); // Evict stale cache!
        LOG.info("Deleted {} and evicted Redis cache", shortCode);
    }

    private ShortUrl findActiveUrl(String shortCode) {
        ShortUrl shortUrl = shortUrlRepository.findByShortCode(shortCode)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Short URL not found"));

        if (shortUrl.isExpired()) {
            throw new ResponseStatusException(HttpStatus.GONE, "Short URL has expired");
        }
        return shortUrl;
    }

    private String determineShortCode(String customAlias) {
        if (customAlias == null || customAlias.isBlank()) {
            return Base62Encoder.encode(shortUrlRepository.getNextCodeSequence());
        }

        String alias = customAlias.trim();
        if (!ALIAS_PATTERN.matcher(alias).matches()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Custom alias must be 3-16 characters (letters, numbers, '-' or '_')"
            );
        }
        if (RESERVED_ALIASES.contains(alias.toLowerCase())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This alias is reserved");
        }
        if (shortUrlRepository.findByShortCode(alias).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Custom alias is already in use");
        }
        return alias;
    }

    private UrlResponse toResponse(ShortUrl shortUrl) {
        return new UrlResponse(
                shortUrl.getShortCode(),
                baseUrl + "/" + shortUrl.getShortCode(),
                shortUrl.getOriginalUrl(),
                shortUrl.getCreatedAt(),
                shortUrl.getExpiresAt()
        );
    }

    private Duration computeCacheTtl(Instant expiresAt) {
        if (expiresAt == null) {
            return DEFAULT_CACHE_TTL;
        }
        Duration remaining = Duration.between(Instant.now(), expiresAt);
        return remaining.compareTo(DEFAULT_CACHE_TTL) > 0 ? DEFAULT_CACHE_TTL : remaining;
    }

}
