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

@Service
public class UrlService {

    private final ShortUrlRepository shortUrlRepository;
    private final String baseUrl;
    private final StringRedisTemplate redisTemplate;

    private static final Logger LOG = LoggerFactory.getLogger(UrlService.class);
    private static final String CACHE_KEY_PREFIX = "url:";
    private static final Duration DEFAULT_CACHE_TTL = Duration.ofHours(24);

    public UrlService(ShortUrlRepository shortUrlRepository, @Value("${url.base-url}") String baseUrl, StringRedisTemplate redisTemplate) {
        this.shortUrlRepository = shortUrlRepository;
        this.redisTemplate = redisTemplate;
        this.baseUrl = baseUrl;
    }

    @Transactional
    public UrlResponse createShortUrl(CreateUrlRequest request) {
      validateHttpUrl(request.originalUrl());

      long nextCode = shortUrlRepository.getNextCodeSequence();
      String shortcode = Base62Encoder.encode(nextCode);

      ShortUrl saved = shortUrlRepository.save(new ShortUrl(shortcode, request.originalUrl(), request.expiresAt()));

      return new UrlResponse(
              saved.getShortCode(),
              baseUrl + "/" + saved.getShortCode(),
              saved.getOriginalUrl(),
              saved.getCreatedAt(),
              saved.getExpiresAt()
      );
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

    private Duration computeCacheTtl(Instant expiresAt) {
        if (expiresAt == null) {
            return DEFAULT_CACHE_TTL;
        }
        Duration remaining = Duration.between(Instant.now(), expiresAt);
        return remaining.compareTo(DEFAULT_CACHE_TTL) > 0 ? DEFAULT_CACHE_TTL : remaining;
    }

}
