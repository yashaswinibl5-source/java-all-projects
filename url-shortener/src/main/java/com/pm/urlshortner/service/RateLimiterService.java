package com.pm.urlshortner.service;


import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class RateLimiterService {
  //provide atomic operation like ttl+expire+inc all in one lua script to avoid race condition
    private static final String LUA_SCRIPT = """
            local current = redis.call('INCR', KEYS[1])
            local window = tonumber(ARGV[1])
            if current == 1 then
                redis.call('EXPIRE', KEYS[1], window)
            end
            local ttl = redis.call('TTL', KEYS[1])
            if ttl == -1 then
                redis.call('EXPIRE', KEYS[1], window)
                ttl = window
            end
            return {current, ttl}
            """;

    private final StringRedisTemplate redisTemplate;
    private final DefaultRedisScript<List> rateLimitScript;

    public RateLimiterService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
        this.rateLimitScript = new DefaultRedisScript<>();
        this.rateLimitScript.setScriptText(LUA_SCRIPT);
        this.rateLimitScript.setResultType(List.class);
    }

    public RateLimitResult isAllowed(String key, int maxRequests, int windowSeconds) {
        List<?> result = redisTemplate.execute(
                rateLimitScript,
                List.of(key),
                String.valueOf(windowSeconds)
        );

        long currentCount = ((Number) result.get(0)).longValue();
        long retryAfter = ((Number) result.get(1)).longValue();

        boolean allowed = currentCount <= maxRequests;
        long remaining = Math.max(0, maxRequests - currentCount);

        return new RateLimitResult(allowed, maxRequests, remaining, retryAfter);
    }

    public record RateLimitResult(
            boolean allowed,
            int limit,
            long remaining,
            long retryAfterSeconds
    ) {}
}