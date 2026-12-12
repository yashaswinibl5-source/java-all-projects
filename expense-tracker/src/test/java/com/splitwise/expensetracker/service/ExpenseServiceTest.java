package com.splitwise.expensetracker.service;

import com.splitwise.expensetracker.dto.CreateExpenseRequest;
import com.splitwise.expensetracker.dto.CreateExpenseRequest.SplitInput;
import com.splitwise.expensetracker.dto.ExpenseResponse;
import com.splitwise.expensetracker.model.*;
import com.splitwise.expensetracker.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExpenseServiceTest {

    @Mock private GroupService groupService;
    @Mock private GroupRepository groupRepository;
    @Mock private GroupMemberRepository groupMemberRepository;
    @Mock private ExpenseRepository expenseRepository;
    @Mock private ExpenseSplitRepository expenseSplitRepository;

    private ExpenseService expenseService;
    private Group group;
    private User u1;
    private User u2;
    private User u3;

    @BeforeEach
    void setUp() {
        expenseService = new ExpenseService(
                groupService,
                groupRepository,
                groupMemberRepository,
                expenseRepository,
                expenseSplitRepository
        );
        u1 = new User("Alice", "alice@test.com", "h");
        u2 = new User("Bob", "bob@test.com", "h");
        u3 = new User("Charlie", "charlie@test.com", "h");
        ReflectionTestUtils.setField(u1, "id", 1L);
        ReflectionTestUtils.setField(u2, "id", 2L);
        ReflectionTestUtils.setField(u3, "id", 3L);

        group = new Group("Goa Trip", u1);
        ReflectionTestUtils.setField(group, "id", 10L);
    }

    @Test
    void addExpense_equalSplitDistributesPennyRemainderExactly() {
        mockGroupAndMembers();

        CreateExpenseRequest request = new CreateExpenseRequest(
                "Cab",
                new BigDecimal("100.00"),
                1L,
                SplitType.EQUAL,
                List.of(new SplitInput(1L, null), new SplitInput(2L, null), new SplitInput(3L, null))
        );

        ExpenseResponse response = expenseService.addExpense(10L, request, 1L);

        assertEquals(3, response.splits().size());
        assertEquals(new BigDecimal("33.34"), response.splits().get(0).shareAmount());
        assertEquals(new BigDecimal("33.33"), response.splits().get(1).shareAmount());
        assertEquals(new BigDecimal("33.33"), response.splits().get(2).shareAmount());
    }

    @Test
    void addExpense_exactSplitRejectsMismatchedTotal() {
        when(groupRepository.findById(10L)).thenReturn(Optional.of(group));
        when(groupMemberRepository.findMembersWithUser(10L)).thenReturn(List.of(
                new GroupMember(group, u1),
                new GroupMember(group, u2)
        ));

        CreateExpenseRequest request = new CreateExpenseRequest(
                "Dinner",
                new BigDecimal("100.00"),
                1L,
                SplitType.EXACT,
                List.of(new SplitInput(1L, new BigDecimal("60.00")), new SplitInput(2L, new BigDecimal("30.00")))
        );

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> expenseService.addExpense(10L, request, 1L));
        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }

    @Test
    void addExpense_percentSplitSumsToExactTotal() {
        mockGroupAndMembers();

        CreateExpenseRequest request = new CreateExpenseRequest(
                "Hotel",
                new BigDecimal("100.00"),
                1L,
                SplitType.PERCENT,
                List.of(
                        new SplitInput(1L, new BigDecimal("33.3")),
                        new SplitInput(2L, new BigDecimal("33.3")),
                        new SplitInput(3L, new BigDecimal("33.4"))
                )
        );

        ExpenseResponse response = expenseService.addExpense(10L, request, 1L);

        BigDecimal total = response.splits().stream()
                .map(ExpenseResponse.SplitDetail::shareAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, new BigDecimal("100.00").compareTo(total));
    }

    @Test
    void exportGroupExpensesCsv_escapesQuotesAndFormulaPrefixes() {
        Expense malicious = new Expense(group, u1, "=1+1, \"VIP\"", new BigDecimal("50.00"), SplitType.EQUAL);
        ReflectionTestUtils.setField(malicious, "id", 99L);
        ExpenseSplit split = new ExpenseSplit(malicious, u1, new BigDecimal("50.00"));

        when(expenseRepository.findByGroupIdWithPayer(10L)).thenReturn(List.of(malicious));
        when(expenseSplitRepository.findByGroupIdWithUser(10L)).thenReturn(List.of(split));

        String csv = expenseService.exportGroupExpensesCsv(10L, 1L);

        assertTrue(csv.contains("\"'=1+1, \"\"VIP\"\"\""));
    }

    private void mockGroupAndMembers() {
        when(groupRepository.findById(10L)).thenReturn(Optional.of(group));
        when(groupMemberRepository.findMembersWithUser(10L)).thenReturn(List.of(
                new GroupMember(group, u1),
                new GroupMember(group, u2),
                new GroupMember(group, u3)
        ));
        when(expenseRepository.save(any(Expense.class))).thenAnswer(inv -> {
            Expense e = inv.getArgument(0);
            ReflectionTestUtils.setField(e, "id", 1L);
            return e;
        });
        when(expenseSplitRepository.save(any(ExpenseSplit.class))).thenAnswer(inv -> inv.getArgument(0));
    }
}
