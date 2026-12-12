package com.splitwise.expensetracker.service;

import com.splitwise.expensetracker.dto.CreateSettlementRequest;
import com.splitwise.expensetracker.dto.SettlementResponse;
import com.splitwise.expensetracker.model.Group;
import com.splitwise.expensetracker.model.GroupMember;
import com.splitwise.expensetracker.model.Settlement;
import com.splitwise.expensetracker.model.User;
import com.splitwise.expensetracker.repository.GroupMemberRepository;
import com.splitwise.expensetracker.repository.GroupRepository;
import com.splitwise.expensetracker.repository.SettlementRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class SettlementService {

    private final GroupService groupService;
    private final GroupRepository groupRepository;
    private final GroupMemberRepository groupMemberRepository;
    private final SettlementRepository settlementRepository;

    public SettlementService(GroupService groupService,
                             GroupRepository groupRepository,
                             GroupMemberRepository groupMemberRepository,
                             SettlementRepository settlementRepository) {
        this.groupService = groupService;
        this.groupRepository = groupRepository;
        this.groupMemberRepository = groupMemberRepository;
        this.settlementRepository = settlementRepository;
    }

    @Transactional
    public SettlementResponse recordSettlement(Long groupId, CreateSettlementRequest request, Long requesterId) {
        groupService.ensureMember(groupId, requesterId);

        Group group = groupRepository.findById(groupId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Group not found"));

        Map<Long, User> membersById = groupMemberRepository.findMembersWithUser(groupId).stream()
                .collect(Collectors.toMap(gm -> gm.getUser().getId(), GroupMember::getUser));

        Long payerId = request.payerUserId() != null ? request.payerUserId() : requesterId;
        Long payeeId = request.payeeUserId();

        if (payerId.equals(payeeId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Payer and payee cannot be the same user");
        }

        User payer = membersById.get(payerId);
        User payee = membersById.get(payeeId);
        if (payer == null || payee == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Both payer and payee must be members of the group");
        }

        BigDecimal amount = normalizeMoney(request.amount());
        Settlement saved = settlementRepository.save(new Settlement(group, payer, payee, amount));

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<SettlementResponse> getSettlementHistory(Long groupId, Long requesterId) {
        groupService.ensureMember(groupId, requesterId);
        return settlementRepository.findByGroupIdWithUsers(groupId).stream()
                .map(this::toResponse)
                .toList();
    }

    private BigDecimal normalizeMoney(BigDecimal value) {
        if (value.stripTrailingZeros().scale() > 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Amount cannot have more than 2 decimal places");
        }
        return value.setScale(2, RoundingMode.UNNECESSARY);
    }

    private SettlementResponse toResponse(Settlement s) {
        return new SettlementResponse(
                s.getId(),
                s.getGroup().getId(),
                s.getPayer().getId(),
                s.getPayer().getName(),
                s.getPayee().getId(),
                s.getPayee().getName(),
                s.getAmount(),
                s.getSettledAt()
        );
    }
}
