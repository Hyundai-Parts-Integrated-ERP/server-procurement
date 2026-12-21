package org.allright.serverprocurement.purchaseorder.dto.response;

import lombok.Builder;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderStatus;

import java.util.List;
import java.util.Map;

@Builder
public record DashboardSummaryResponse(
        long inProgressCount,
        long arrivingWithin7DaysCount,
        long delayedCount,
        long draftCount,
        Map<PurchaseOrderStatus, Long> statusCounts,
        List<DelayedPurchaseOrderResponse> delayed
) {
    public static DashboardSummaryResponse of(
            long inProgressCount,
            long arrivingWithin7DaysCount,
            long delayedCount,
            long draftCount,
            Map<PurchaseOrderStatus, Long> statusCounts,
            List<DelayedPurchaseOrderResponse> delayed
    ) {
        return DashboardSummaryResponse.builder()
                .inProgressCount(inProgressCount)
                .arrivingWithin7DaysCount(arrivingWithin7DaysCount)
                .delayedCount(delayedCount)
                .draftCount(draftCount)
                .statusCounts(statusCounts)
                .delayed(delayed)
                .build();
    }
}
