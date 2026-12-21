package org.allright.serverprocurement.purchaseorder.dto.response;

import lombok.Builder;

@Builder
public record PurchaseOrderKpiResponse(
        long activeCount,
        long draftCount,
        long inTransitCount,
        long delayedCount
) {
    public static PurchaseOrderKpiResponse of(long activeCount,
    long draftCount, long inTransitCount, long delayedCount) {
        return PurchaseOrderKpiResponse.builder()
                .activeCount(activeCount)
                .draftCount(draftCount)
                .inTransitCount(inTransitCount)
                .delayedCount(delayedCount)
                .build();
    }
}
