package com.splitwise.expensetracker.service;

import com.splitwise.expensetracker.dto.BalanceResponse;
import com.splitwise.expensetracker.dto.BalanceResponse.SimplifiedDebt;
import com.splitwise.expensetracker.dto.BalanceResponse.UserBalance;
import com.splitwise.expensetracker.model.Expense;
import com.splitwise.expensetracker.model.ExpenseSplit;
import com.splitwise.expensetracker.model.GroupMember;
import com.splitwise.expensetracker.model.Settlement;
import com.splitwise.expensetracker.repository.ExpenseRepository;
import com.splitwise.expensetracker.repository.ExpenseSplitRepository;
import com.splitwise.expensetracker.repository.GroupMemberRepository;
import com.splitwise.expensetracker.repository.SettlementRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Service
public class BalanceService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);

    private final GroupService groupService;
    private final GroupMemberRepository groupMemberRepository;
    private final ExpenseRepository expenseRepository;
    private final ExpenseSplitRepository expenseSplitRepository;
    private final SettlementRepository settlementRepository;

    public BalanceService(GroupService groupService,
                          GroupMemberRepository groupMemberRepository,
                          ExpenseRepository expenseRepository,
                          ExpenseSplitRepository expenseSplitRepository,
                          SettlementRepository settlementRepository) {
        this.groupService = groupService;
        this.groupMemberRepository = groupMemberRepository;
        this.expenseRepository = expenseRepository;
        this.expenseSplitRepository = expenseSplitRepository;
        this.settlementRepository = settlementRepository;
    }

    @Transactional(readOnly = true)
    public BalanceResponse getGroupBalances(Long groupId, Long requesterId) {
        groupService.ensureMember(groupId, requesterId);

        List<GroupMember> members = groupMemberRepository.findMembersWithUser(groupId);
        Map<Long, String> namesById = new LinkedHashMap<>();
        Map<Long, BigDecimal> netBalances = new LinkedHashMap<>();

        for (GroupMember member : members) {
            Long userId = member.getUser().getId();
            namesById.put(userId, member.getUser().getName());
            netBalances.put(userId, ZERO);
        }

        for (Expense expense : expenseRepository.findByGroupIdWithPayer(groupId)) {
            netBalances.merge(expense.getPaidBy().getId(), expense.getAmount(), BigDecimal::add);
        }

        for (ExpenseSplit split : expenseSplitRepository.findByGroupIdWithUser(groupId)) {
            netBalances.merge(split.getUser().getId(), split.getShareAmount().negate(), BigDecimal::add);
        }

        for (Settlement settlement : settlementRepository.findByGroupIdWithUsers(groupId)) {
            netBalances.merge(settlement.getPayer().getId(), settlement.getAmount(), BigDecimal::add);
            netBalances.merge(settlement.getPayee().getId(), settlement.getAmount().negate(), BigDecimal::add);
        }

        List<UserBalance> memberBalances = netBalances.entrySet().stream()
                .map(e -> new UserBalance(e.getKey(), namesById.getOrDefault(e.getKey(), "Unknown"), e.getValue()))
                .toList();

        List<SimplifiedDebt> simplifiedDebts = simplifyDebts(netBalances, namesById);

        return new BalanceResponse(groupId, memberBalances, simplifiedDebts);
    }

    List<SimplifiedDebt> simplifyDebts(Map<Long, BigDecimal> netBalances, Map<Long, String> namesById) {
        Comparator<UserAmount> byDescAmount = Comparator.comparing(UserAmount::amount)
                .reversed()
                .thenComparing(UserAmount::userId);

        PriorityQueue<UserAmount> creditors = new PriorityQueue<>(byDescAmount);
        PriorityQueue<UserAmount> debtors = new PriorityQueue<>(byDescAmount);

        for (Map.Entry<Long, BigDecimal> entry : netBalances.entrySet()) {
            BigDecimal net = entry.getValue();
            int cmp = net.compareTo(BigDecimal.ZERO);
            if (cmp > 0) {
                creditors.add(new UserAmount(entry.getKey(), net));
            } else if (cmp < 0) {
                debtors.add(new UserAmount(entry.getKey(), net.abs()));
            }
        }

        List<SimplifiedDebt> transfers = new ArrayList<>();
        while (!creditors.isEmpty() && !debtors.isEmpty()) {
            UserAmount creditor = creditors.poll();
            UserAmount debtor = debtors.poll();

            BigDecimal transfer = creditor.amount().min(debtor.amount());
            transfers.add(new SimplifiedDebt(
                    debtor.userId(),
                    namesById.getOrDefault(debtor.userId(), "Unknown"),
                    creditor.userId(),
                    namesById.getOrDefault(creditor.userId(), "Unknown"),
                    transfer
            ));

            BigDecimal creditorLeft = creditor.amount().subtract(transfer);
            BigDecimal debtorLeft = debtor.amount().subtract(transfer);

            if (creditorLeft.compareTo(BigDecimal.ZERO) > 0) {
                creditors.add(new UserAmount(creditor.userId(), creditorLeft));
            }
            if (debtorLeft.compareTo(BigDecimal.ZERO) > 0) {
                debtors.add(new UserAmount(debtor.userId(), debtorLeft));
            }
        }
        return transfers;
    }

    private record UserAmount(Long userId, BigDecimal amount) {}
}
