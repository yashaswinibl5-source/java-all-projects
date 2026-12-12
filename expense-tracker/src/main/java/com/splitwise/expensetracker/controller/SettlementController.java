package com.splitwise.expensetracker.controller;

import com.splitwise.expensetracker.dto.CreateSettlementRequest;
import com.splitwise.expensetracker.dto.SettlementResponse;
import com.splitwise.expensetracker.security.JwtService.UserPrincipal;
import com.splitwise.expensetracker.service.SettlementService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/groups/{groupId}/settlements")
public class SettlementController {

    private final SettlementService settlementService;

    public SettlementController(SettlementService settlementService) {
        this.settlementService = settlementService;
    }

    @PostMapping
    public ResponseEntity<SettlementResponse> recordSettlement(
            @PathVariable Long groupId,
            @Valid @RequestBody CreateSettlementRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(settlementService.recordSettlement(groupId, request, principal.id()));
    }

    @GetMapping
    public ResponseEntity<List<SettlementResponse>> getSettlementHistory(
            @PathVariable Long groupId,
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(settlementService.getSettlementHistory(groupId, principal.id()));
    }
}
