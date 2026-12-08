package com.pm.urlshortner.dto;

import com.pm.urlshortner.dto.AnalyticsResponse;
import com.pm.urlshortner.model.ClickEvent;
import com.pm.urlshortner.repository.ClickEventRepository;
import com.pm.urlshortner.repository.ShortUrlRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

@Service
public class AnalyticsService {

    private static final Logger log = LoggerFactory.getLogger(AnalyticsService.class);

    private final ClickEventRepository clickEventRepository;
    private final ShortUrlRepository shortUrlRepository;

    public AnalyticsService(ClickEventRepository clickEventRepository,
                            ShortUrlRepository shortUrlRepository) {
        this.clickEventRepository = clickEventRepository;
        this.shortUrlRepository = shortUrlRepository;
    }

    @Async
    public void recordClick(String shortCode, String clientIp, String userAgent, String referer) {
        try {
            String ipHash = hashIp(clientIp);
            clickEventRepository.save(new ClickEvent(shortCode, ipHash, userAgent, referer));
            log.info("Recorded async click for {} on thread {}", shortCode, Thread.currentThread().getName());
        } catch (Exception ex) {
            // Never fail a user's redirect just because analytics logging failed
            log.warn("Failed to record click for {}: {}", shortCode, ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public AnalyticsResponse getAnalytics(String shortCode) {
        if (shortUrlRepository.findByShortCode(shortCode).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Short URL not found");
        }

        long totalClicks = clickEventRepository.countByShortCode(shortCode);
        long uniqueVisitors = clickEventRepository.countUniqueVisitors(shortCode);
        List<AnalyticsResponse.DailyClick> daily = clickEventRepository.findDailyClicks(shortCode)
                .stream()
                .map(row -> new AnalyticsResponse.DailyClick(row.getDay(), row.getClicks()))
                .toList();

        return new AnalyticsResponse(shortCode, totalClicks, uniqueVisitors, daily);
    }

    private String hashIp(String ip) {
        if (ip == null || ip.isBlank()) {
            return null;
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(ip.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}