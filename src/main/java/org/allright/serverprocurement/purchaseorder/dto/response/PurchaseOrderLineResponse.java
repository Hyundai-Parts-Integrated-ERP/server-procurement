package org.allright.serverprocurement.purchaseorder.dto.response;

import lombok.Builder;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderLine;

import java.time.OffsetDateTime;

@Builder
public record PurchaseOrderLineResponse(
        Integer lineNo,
        String sku,
        String itemName,
        String unit,
        Integer quantity,
        Integer receivedQuantity,
        Integer unitPrice,
        Integer lineAmount,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
    public static PurchaseOrderLineResponse from(PurchaseOrderLine line) {
        return PurchaseOrderLineResponse.builder()
                .lineNo(line.getLineNo())
                .sku(line.getSku())
                .itemName(line.getItemName())
                .unit(line.getUnit())
                .quantity(line.getQuantity())
                .receivedQuantity(line.getReceivedQuantity())
                .unitPrice(line.getUnitPrice())
                .lineAmount(line.getLineAmount())
                .createdAt(line.getCreatedAt())
                .updatedAt(line.getUpdatedAt())
                .build();
    }
}
