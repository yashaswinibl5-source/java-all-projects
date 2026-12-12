package com.splitwise.expensetracker.dto;

import com.splitwise.expensetracker.model.SplitType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

public record CreateExpenseRequest(
        @NotBlank @Size(max = 255) String description,
        @NotNull @DecimalMin("0.01") BigDecimal amount,
        Long paidByUserId,
        @NotNull SplitType splitType,
        @NotEmpty @Valid List<SplitInput> splits
) {
    public record SplitInput(
            @NotNull Long userId,
            BigDecimal value
    ) {}
}
