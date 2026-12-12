package com.splitwise.expensetracker.dto;

import com.splitwise.expensetracker.model.SplitType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ExpenseResponse(
        Long id,
        Long groupId,
        String description,
        BigDecimal amount,
        SplitType splitType,
        Long paidByUserId,
        String paidByName,
        Instant createdAt,
        List<SplitDetail> splits
) {
    public record SplitDetail(Long userId, String userName, BigDecimal shareAmount) {}
}
