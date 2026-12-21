package org.allright.serverprocurement.purchaseorder.dto.response;

import lombok.Builder;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrder;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderStatus;

import java.time.LocalDate;
import java.time.OffsetDateTime;

@Builder
public record PurchaseOrderSummaryResponse(
        String poNumber,
        String vendorCode,
        String vendorName,
        String warehouseCode,
        String warehouseName,
        PurchaseOrderStatus status,
        OffsetDateTime createdAt,
        LocalDate expectedDate,
        Integer lineCount,
        Integer totalQuantity,
        Integer totalAmount
) {
    public static PurchaseOrderSummaryResponse from(PurchaseOrder purchaseOrder) {
        return PurchaseOrderSummaryResponse.builder()
                .poNumber(purchaseOrder.getPoNumber())
                .vendorCode(purchaseOrder.getVendorCode())
                .vendorName(purchaseOrder.getVendorName())
                .warehouseCode(purchaseOrder.getWarehouseCode())
                .warehouseName(purchaseOrder.getWarehouseName())
                .status(purchaseOrder.getStatus())
                .createdAt(purchaseOrder.getCreatedAt())
                .expectedDate(purchaseOrder.getExpectedDate())
                .lineCount(purchaseOrder.getLineCount())
                .totalQuantity(purchaseOrder.getTotalQuantity())
                .totalAmount(purchaseOrder.getTotalAmount())
                .build();
    }
}
