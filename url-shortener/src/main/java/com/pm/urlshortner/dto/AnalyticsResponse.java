package com.pm.urlshortner.dto;

import java.util.List;

public record AnalyticsResponse(
        String shortCode,
        long totalClicks,
        long uniqueVisitors,
        List<DailyClick> dailyClicks
) {
    public record DailyClick(String day, long clicks) {}
}