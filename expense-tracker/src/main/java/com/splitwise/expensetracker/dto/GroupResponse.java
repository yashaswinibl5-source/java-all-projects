package com.splitwise.expensetracker.dto;

import java.time.Instant;
import java.util.List;

public record GroupResponse(
        Long id,
        String name,
        Instant createdAt,
        List<MemberSummary> members
) {
    public record MemberSummary(Long userId, String name, String email) {}
}
