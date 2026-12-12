package com.splitwise.expensetracker.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record CreateSettlementRequest(
        Long payerUserId,
        @NotNull Long payeeUserId,
        @NotNull @DecimalMin("0.01") BigDecimal amount
) {}
