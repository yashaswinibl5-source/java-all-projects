package com.pm.urlshortner.service;

import com.pm.urlshortner.dto.CreateUrlRequest;
import com.pm.urlshortner.dto.UrlResponse;
import com.pm.urlshortner.model.ShortUrl;
import com.pm.urlshortner.repository.ShortUrlRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UrlServiceTest {

    @Mock
    private ShortUrlRepository repository;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOps;

    private UrlService urlService;

    @BeforeEach
    void setUp() {
        urlService = new UrlService(repository, "http://localhost:8080", redisTemplate);
    }

    @Test
    void createShortUrl_generatesBase62Code() {
        when(repository.getNextCodeSequence()).thenReturn(100_000L);
        when(repository.save(any(ShortUrl.class))).thenAnswer(inv -> inv.getArgument(0));

        UrlResponse response = urlService.createShortUrl(
                new CreateUrlRequest("https://spring.io", null, null)
        );

        assertEquals("q0U", response.shortCode());
        assertEquals("http://localhost:8080/q0U", response.shortUrl());
    }

    @Test
    void createShortUrl_rejectsReservedAlias() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                urlService.createShortUrl(new CreateUrlRequest("https://spring.io", "api", null))
        );
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }

    @Test
    void createShortUrl_rejectsDuplicateCustomAlias() {
        when(repository.findByShortCode("my-gh"))
                .thenReturn(Optional.of(new ShortUrl("my-gh", "https://github.com", null)));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                urlService.createShortUrl(new CreateUrlRequest("https://github.com", "my-gh", null))
        );
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void resolveOriginalUrl_returnsFromCacheWithoutHittingDb() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("url:q0U")).thenReturn("https://spring.io");

        String result = urlService.resolveShortUrl("q0U");

        assertEquals("https://spring.io", result);
        verifyNoInteractions(repository);
    }

    @Test
    void resolveOriginalUrl_queriesDbOnMissAndCachesResult() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get("url:q0U")).thenReturn(null);
        when(repository.findByShortCode("q0U"))
                .thenReturn(Optional.of(new ShortUrl("q0U", "https://spring.io", null)));

        String result = urlService.resolveShortUrl("q0U");

        assertEquals("https://spring.io", result);
        verify(valueOps).set(eq("url:q0U"), eq("https://spring.io"), any(Duration.class));
    }

    @Test
    void deleteShortUrl_deletesFromDbAndEvictsRedis() {
        ShortUrl entity = new ShortUrl("q0U", "https://spring.io", null);
        when(repository.findByShortCode("q0U")).thenReturn(Optional.of(entity));

        urlService.deleteShortUrl("q0U");

        verify(repository).delete(entity);
        verify(redisTemplate).delete("url:q0U");
    }
}