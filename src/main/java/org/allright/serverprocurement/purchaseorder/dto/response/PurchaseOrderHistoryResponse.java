package org.allright.serverprocurement.purchaseorder.dto.response;

import lombok.Builder;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderAction;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderHistory;

import java.time.OffsetDateTime;

@Builder
public record PurchaseOrderHistoryResponse(
        String poNumber,
        PurchaseOrderAction action,
        OffsetDateTime performedAt
) {
    public static PurchaseOrderHistoryResponse from(PurchaseOrderHistory purchaseOrderHistory) {
        return PurchaseOrderHistoryResponse.builder()
                .poNumber(purchaseOrderHistory.getPoNumber())
                .action(purchaseOrderHistory.getAction())
                .performedAt(purchaseOrderHistory.getPerformedAt())
                .build();
    }
}
