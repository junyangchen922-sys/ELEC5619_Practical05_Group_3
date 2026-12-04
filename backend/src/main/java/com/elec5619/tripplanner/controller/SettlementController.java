package com.elec5619.tripplanner.controller;

import com.elec5619.tripplanner.dto.ApiResponse;
import com.elec5619.tripplanner.dto.SettlementResponse;
import com.elec5619.tripplanner.dto.SettlementTransferResponse;
import com.elec5619.tripplanner.service.SettlementService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import static com.elec5619.tripplanner.controller.AuthenticationUtils.getAuthenticatedUserId;

@RestController
@RequestMapping("/api/trips/{tripId}/settlement")
public class SettlementController {

    private final SettlementService settlementService;

    public SettlementController(SettlementService settlementService) {
        this.settlementService = settlementService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<SettlementResponse>> getSettlement(
            @PathVariable Long tripId,
            Authentication authentication
    ) {
        Long userId = getAuthenticatedUserId(authentication);

        return ResponseEntity.ok(ApiResponse.success(
                "Settlement retrieved successfully",
                settlementService.getSettlement(tripId, userId)));
    }

    @PostMapping("/transfers/{transferId}/sent")
    public ResponseEntity<ApiResponse<SettlementTransferResponse>> markSent(
            @PathVariable Long tripId,
            @PathVariable Long transferId,
            Authentication authentication
    ) {
        Long userId = getAuthenticatedUserId(authentication);

        return ResponseEntity.ok(ApiResponse.success(
                "Transfer marked as sent",
                settlementService.markSent(tripId, transferId, userId)));
    }

    @PostMapping("/transfers/{transferId}/confirm")
    public ResponseEntity<ApiResponse<SettlementTransferResponse>> confirmReceived(
            @PathVariable Long tripId,
            @PathVariable Long transferId,
            Authentication authentication
    ) {
        Long userId = getAuthenticatedUserId(authentication);

        return ResponseEntity.ok(ApiResponse.success(
                "Transfer confirmed as received",
                settlementService.confirmReceived(tripId, transferId, userId)));
    }

    @PostMapping("/transfers/{transferId}/withdraw")
    public ResponseEntity<ApiResponse<SettlementTransferResponse>> withdrawSent(
            @PathVariable Long tripId,
            @PathVariable Long transferId,
            Authentication authentication
    ) {
        Long userId = getAuthenticatedUserId(authentication);

        return ResponseEntity.ok(ApiResponse.success(
                "Transfer returned to awaiting payment",
                settlementService.withdrawSent(tripId, transferId, userId)));
    }

    @PostMapping("/transfers/{transferId}/dispute")
    public ResponseEntity<ApiResponse<SettlementTransferResponse>> disputeTransfer(
            @PathVariable Long tripId,
            @PathVariable Long transferId,
            Authentication authentication
    ) {
        Long userId = getAuthenticatedUserId(authentication);

        return ResponseEntity.ok(ApiResponse.success(
                "Transfer returned to proposed",
                settlementService.disputeTransfer(tripId, transferId, userId)));
    }
}
