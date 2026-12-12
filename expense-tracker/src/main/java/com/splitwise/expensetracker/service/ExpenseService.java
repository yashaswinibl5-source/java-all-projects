package com.splitwise.expensetracker.service;

import com.splitwise.expensetracker.dto.CreateExpenseRequest;
import com.splitwise.expensetracker.dto.CreateExpenseRequest.SplitInput;
import com.splitwise.expensetracker.dto.ExpenseResponse;
import com.splitwise.expensetracker.dto.ExpenseResponse.SplitDetail;
import com.splitwise.expensetracker.model.*;
import com.splitwise.expensetracker.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ExpenseService {

    private static final BigDecimal ONE_HUNDRED = new BigDecimal("100");

    private final GroupService groupService;
    private final GroupRepository groupRepository;
    private final GroupMemberRepository groupMemberRepository;
    private final ExpenseRepository expenseRepository;
    private final ExpenseSplitRepository expenseSplitRepository;

    public ExpenseService(GroupService groupService,
                          GroupRepository groupRepository,
                          GroupMemberRepository groupMemberRepository,
                          ExpenseRepository expenseRepository,
                          ExpenseSplitRepository expenseSplitRepository) {
        this.groupService = groupService;
        this.groupRepository = groupRepository;
        this.groupMemberRepository = groupMemberRepository;
        this.expenseRepository = expenseRepository;
        this.expenseSplitRepository = expenseSplitRepository;
    }

    @Transactional
    public ExpenseResponse addExpense(Long groupId, CreateExpenseRequest request, Long requesterId) {
        groupService.ensureMember(groupId, requesterId);

        Group group = groupRepository.findById(groupId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Group not found"));

        Map<Long, User> membersById = groupMemberRepository.findMembersWithUser(groupId).stream()
                .collect(Collectors.toMap(gm -> gm.getUser().getId(), GroupMember::getUser));

        Long payerId = request.paidByUserId() != null ? request.paidByUserId() : requesterId;
        User payer = membersById.get(payerId);
        if (payer == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payer must be a member of the group");
        }

        BigDecimal totalAmount = normalizeMoney(request.amount());
        Map<Long, BigDecimal> sharesByUserId = calculateShares(totalAmount, request.splitType(), request.splits(), membersById);

        Expense expense = expenseRepository.save(
                new Expense(group, payer, request.description().trim(), totalAmount, request.splitType())
        );

        List<ExpenseSplit> savedSplits = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal> entry : sharesByUserId.entrySet()) {
            User participant = membersById.get(entry.getKey());
            savedSplits.add(expenseSplitRepository.save(new ExpenseSplit(expense, participant, entry.getValue())));
        }

        return toResponse(expense, savedSplits);
    }

    @Transactional(readOnly = true)
    public List<ExpenseResponse> getGroupExpenses(Long groupId, Long requesterId) {
        groupService.ensureMember(groupId, requesterId);

        List<Expense> expenses = expenseRepository.findByGroupIdWithPayer(groupId);
        Map<Long, List<ExpenseSplit>> splitsByExpense = expenseSplitRepository.findByGroupIdWithUser(groupId)
                .stream()
                .collect(Collectors.groupingBy(s -> s.getExpense().getId()));

        return expenses.stream()
                .map(e -> toResponse(e, splitsByExpense.getOrDefault(e.getId(), List.of())))
                .toList();
    }

    @Transactional(readOnly = true)
    public String exportGroupExpensesCsv(Long groupId, Long requesterId) {
        List<ExpenseResponse> expenses = getGroupExpenses(groupId, requesterId);
        StringBuilder sb = new StringBuilder();
        sb.append("Expense ID,Date,Description,Amount,Split Type,Paid By,Splits\n");

        for (ExpenseResponse expense : expenses) {
            String splitsSummary = expense.splits().stream()
                    .map(s -> s.userName() + ": " + s.shareAmount())
                    .collect(Collectors.joining("; "));

            sb.append(expense.id()).append(',')
                    .append(escapeCsv(expense.createdAt().toString())).append(',')
                    .append(escapeCsv(expense.description())).append(',')
                    .append(expense.amount()).append(',')
                    .append(expense.splitType()).append(',')
                    .append(escapeCsv(expense.paidByName())).append(',')
                    .append(escapeCsv(splitsSummary))
                    .append('\n');
        }
        return sb.toString();
    }

    private String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        String safe = value;
        if (!safe.isEmpty() && "=+-@".indexOf(safe.charAt(0)) >= 0) {
            safe = "'" + safe;
        }
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    private Map<Long, BigDecimal> calculateShares(BigDecimal totalAmount,
                                                  SplitType splitType,
                                                  List<SplitInput> inputs,
                                                  Map<Long, User> membersById) {
        Map<Long, BigDecimal> result = new LinkedHashMap<>();

        for (SplitInput input : inputs) {
            if (!membersById.containsKey(input.userId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "All split users must belong to the group");
            }
            if (result.containsKey(input.userId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Duplicate user in splits: " + input.userId());
            }
            result.put(input.userId(), BigDecimal.ZERO);
        }

        int n = inputs.size();
        switch (splitType) {
            case EQUAL -> {
                long totalCents = totalAmount.movePointRight(2).longValueExact();
                long baseCents = totalCents / n;
                long remainder = totalCents % n;
                for (int i = 0; i < n; i++) {
                    long cents = baseCents + (i < remainder ? 1 : 0);
                    result.put(inputs.get(i).userId(), BigDecimal.valueOf(cents, 2));
                }
            }
            case EXACT -> {
                BigDecimal sum = BigDecimal.ZERO;
                for (SplitInput input : inputs) {
                    if (input.value() == null || input.value().compareTo(BigDecimal.ZERO) < 0) {
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "EXACT split requires non-negative values");
                    }
                    BigDecimal share = normalizeMoney(input.value());
                    result.put(input.userId(), share);
                    sum = sum.add(share);
                }
                if (sum.compareTo(totalAmount) != 0) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "EXACT splits must sum to " + totalAmount);
                }
            }
            case PERCENT -> {
                BigDecimal percentSum = BigDecimal.ZERO;
                BigDecimal allocated = BigDecimal.ZERO;
                for (int i = 0; i < n; i++) {
                    SplitInput input = inputs.get(i);
                    if (input.value() == null || input.value().compareTo(BigDecimal.ZERO) < 0) {
                        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "PERCENT split requires non-negative percentages");
                    }
                    percentSum = percentSum.add(input.value());
                    BigDecimal share = (i < n - 1)
                            ? totalAmount.multiply(input.value()).divide(ONE_HUNDRED, 2, RoundingMode.HALF_UP)
                            : totalAmount.subtract(allocated);
                    allocated = allocated.add(share);
                    result.put(input.userId(), share);
                }
                if (percentSum.compareTo(ONE_HUNDRED) != 0) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "PERCENT splits must sum to 100");
                }
            }
        }
        return result;
    }

    private BigDecimal normalizeMoney(BigDecimal value) {
        if (value.stripTrailingZeros().scale() > 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Amount cannot have more than 2 decimal places");
        }
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }

    private ExpenseResponse toResponse(Expense expense, List<ExpenseSplit> splits) {
        List<SplitDetail> splitDetails = splits.stream()
                .map(s -> new SplitDetail(s.getUser().getId(), s.getUser().getName(), s.getShareAmount()))
                .toList();

        return new ExpenseResponse(
                expense.getId(),
                expense.getGroup().getId(),
                expense.getDescription(),
                expense.getAmount(),
                expense.getSplitType(),
                expense.getPaidBy().getId(),
                expense.getPaidBy().getName(),
                expense.getCreatedAt(),
                splitDetails
        );
    }
}
