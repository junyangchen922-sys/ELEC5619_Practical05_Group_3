package com.elec5619.tripplanner.dto;

import com.elec5619.tripplanner.model.SettlementTransfer;
import com.elec5619.tripplanner.model.SettlementTransferStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record SettlementTransferResponse(
        Long id,
        Long payerId,
        Long recipientId,
        BigDecimal amount,
        SettlementTransferStatus status,
        LocalDateTime sentAt,
        LocalDateTime receivedAt
) {
    public static SettlementTransferResponse from(SettlementTransfer transfer) {
        return new SettlementTransferResponse(
                transfer.getId(),
                transfer.getPayerId(),
                transfer.getRecipientId(),
                transfer.getAmount(),
                transfer.getStatus(),
                transfer.getSentAt(),
                transfer.getReceivedAt());
    }
}
