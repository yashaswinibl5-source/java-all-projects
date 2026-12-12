package com.splitwise.expensetracker.service;

import com.splitwise.expensetracker.dto.BalanceResponse.SimplifiedDebt;
import com.splitwise.expensetracker.repository.ExpenseRepository;
import com.splitwise.expensetracker.repository.ExpenseSplitRepository;
import com.splitwise.expensetracker.repository.GroupMemberRepository;
import com.splitwise.expensetracker.repository.SettlementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class BalanceServiceTest {

    @Mock private GroupService groupService;
    @Mock private GroupMemberRepository groupMemberRepository;
    @Mock private ExpenseRepository expenseRepository;
    @Mock private ExpenseSplitRepository expenseSplitRepository;
    @Mock private SettlementRepository settlementRepository;

    private BalanceService balanceService;

    @BeforeEach
    void setUp() {
        balanceService = new BalanceService(
                groupService,
                groupMemberRepository,
                expenseRepository,
                expenseSplitRepository,
                settlementRepository
        );
    }

    @Test
    void simplifyDebts_minimizesChainToMinimumTransfers() {
        Map<Long, BigDecimal> nets = new LinkedHashMap<>();
        nets.put(1L, new BigDecimal("130.00"));
        nets.put(2L, new BigDecimal("-20.00"));
        nets.put(3L, new BigDecimal("-110.00"));

        Map<Long, String> names = Map.of(1L, "Alice", 2L, "Bob", 3L, "Charlie");

        List<SimplifiedDebt> transfers = balanceService.simplifyDebts(nets, names);

        assertEquals(2, transfers.size());
        assertEquals(new SimplifiedDebt(3L, "Charlie", 1L, "Alice", new BigDecimal("110.00")), transfers.get(0));
        assertEquals(new SimplifiedDebt(2L, "Bob", 1L, "Alice", new BigDecimal("20.00")), transfers.get(1));
    }

    @Test
    void simplifyDebts_returnsEmptyWhenAllSettled() {
        Map<Long, BigDecimal> nets = Map.of(
                1L, new BigDecimal("0.00"),
                2L, new BigDecimal("0.00")
        );
        Map<Long, String> names = Map.of(1L, "Alice", 2L, "Bob");

        assertTrue(balanceService.simplifyDebts(nets, names).isEmpty());
    }
}
