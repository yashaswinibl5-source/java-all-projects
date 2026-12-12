package com.splitwise.expensetracker.dto;

import java.math.BigDecimal;
import java.util.List;

public record BalanceResponse(
        Long groupId,
        List<UserBalance> memberBalances,
        List<SimplifiedDebt> simplifiedDebts
) {
    public record UserBalance(Long userId, String name, BigDecimal netBalance) {}
    public record SimplifiedDebt(Long fromUserId, String fromName, Long toUserId, String toName, BigDecimal amount) {}
}
