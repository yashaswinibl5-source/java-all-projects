package com.splitwise.expensetracker.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record SettlementResponse(
        Long id,
        Long groupId,
        Long payerUserId,
        String payerName,
        Long payeeUserId,
        String payeeName,
        BigDecimal amount,
        Instant settledAt
) {}
