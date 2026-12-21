package org.allright.serverprocurement.purchaseorder.dto.response;

import lombok.Builder;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrder;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderStatus;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

@Builder
public record PurchaseOrderResponse(
        String poNumber,
        PurchaseOrderStatus status,
        String vendorCode,
        String vendorName,
        String warehouseCode,
        String warehouseName,
        LocalDate expectedDate,
        String note,
        String createdBy,
        OffsetDateTime createdAt,
        String confirmedBy,
        OffsetDateTime confirmedAt,
        LocalDate receivedDate,
        String receivedBy,
        String receiveNote,
        OffsetDateTime receivedAt,
        String canceledBy,
        OffsetDateTime canceledAt,
        String cancelReason,
        Integer totalAmount,
        List<PurchaseOrderLineResponse> lines,
        OffsetDateTime updatedAt,
        Long version
) {
    public static PurchaseOrderResponse from(PurchaseOrder purchaseOrder) {
        return PurchaseOrderResponse.builder()
                .poNumber(purchaseOrder.getPoNumber())
                .status(purchaseOrder.getStatus())
                .vendorCode(purchaseOrder.getVendorCode())
                .vendorName(purchaseOrder.getVendorName())
                .warehouseCode(purchaseOrder.getWarehouseCode())
                .warehouseName(purchaseOrder.getWarehouseName())
                .expectedDate(purchaseOrder.getExpectedDate())
                .note(purchaseOrder.getNote())
                .createdBy(purchaseOrder.getCreatedBy())
                .createdAt(purchaseOrder.getCreatedAt())
                .confirmedBy(purchaseOrder.getConfirmedBy())
                .confirmedAt(purchaseOrder.getConfirmedAt())
                .receivedBy(purchaseOrder.getReceivedBy())
                .receivedDate(purchaseOrder.getReceivedDate())
                .receivedAt(purchaseOrder.getReceivedAt())
                .receiveNote(purchaseOrder.getReceiveNote())
                .canceledBy(purchaseOrder.getCanceledBy())
                .canceledAt(purchaseOrder.getCanceledAt())
                .cancelReason(purchaseOrder.getCancelReason())
                .totalAmount(purchaseOrder.getTotalAmount())
                .lines(purchaseOrder.getLines().stream()
                        .map(PurchaseOrderLineResponse::from)
                        .toList())
                .updatedAt(purchaseOrder.getUpdatedAt())
                .version(purchaseOrder.getVersion())
                .build();
    }
}
