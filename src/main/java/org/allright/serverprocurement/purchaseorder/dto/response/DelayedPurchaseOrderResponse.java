package org.allright.serverprocurement.purchaseorder.dto.response;

import lombok.Builder;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrder;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

// ChronoUnit: 두 날짜 사이가 며칠인지 셀 수 있도록 돕는 enum. JDK에 기본으로 들어있다.

@Builder
public record DelayedPurchaseOrderResponse(
        String poNo,        // sales와 통일한 이름
        String vendorName,
        LocalDate expectedDate,
        long delayDays
) {
    public static DelayedPurchaseOrderResponse of(
            PurchaseOrder purchaseOrder,
            LocalDate today
    ) {
        return DelayedPurchaseOrderResponse.builder()
                .poNo(purchaseOrder.getPoNumber())
                .vendorName(purchaseOrder.getVendorName())
                .expectedDate(purchaseOrder.getExpectedDate())
                .delayDays(ChronoUnit.DAYS
                        .between(purchaseOrder.getExpectedDate(), today))
                .build();
    }
}
