package org.allright.serverprocurement.purchaseorder.dto.response;

import lombok.Builder;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderAction;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderHistory;

import java.time.OffsetDateTime;

// 마이페이지 내 활동용 응답. Sales의 지점 발주 활동 응답과 같은 형식을 쓴다.
@Builder
public record PurchaseOrderActivityResponse(
        String orderType,
        String orderNumber,
        PurchaseOrderAction action,
        OffsetDateTime occurredAt
) {
    private static final String ORDER_TYPE = "PO";

    public static PurchaseOrderActivityResponse from(PurchaseOrderHistory purchaseOrderHistory) {
        return PurchaseOrderActivityResponse.builder()
                .orderType(ORDER_TYPE)
                .orderNumber(purchaseOrderHistory.getPoNumber())
                .action(purchaseOrderHistory.getAction())
                .occurredAt(purchaseOrderHistory.getPerformedAt())
                .build();
    }
}
