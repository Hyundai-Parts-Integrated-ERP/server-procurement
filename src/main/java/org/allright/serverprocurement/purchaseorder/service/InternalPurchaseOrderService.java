package org.allright.serverprocurement.purchaseorder.service;

import lombok.RequiredArgsConstructor;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderHistory;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderStatus;
import org.allright.serverprocurement.purchaseorder.dto.response.DashboardSummaryResponse;
import org.allright.serverprocurement.purchaseorder.dto.response.DelayedPurchaseOrderResponse;
import org.allright.serverprocurement.purchaseorder.dto.response.PurchaseOrderActivityResponse;
import org.allright.serverprocurement.purchaseorder.repository.PurchaseOrderHistoryRepository;
import org.allright.serverprocurement.purchaseorder.repository.PurchaseOrderRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class InternalPurchaseOrderService {

    private static final int ARRIVING_WITHIN_DAYS = 7;
    private static final int DELAYED_LIMIT = 5;

    private final PurchaseOrderRepository purchaseOrderRepository;
    private final PurchaseOrderHistoryRepository purchaseOrderHistoryRepository;

    private final Clock clock;

    @Transactional(readOnly = true)
    public DashboardSummaryResponse getDashboard() {
        LocalDate today = LocalDate.now(clock);

        Map<PurchaseOrderStatus, Long> statusCounts = countByStatus();

        long arriving = purchaseOrderRepository
                .countByStatusAndExpectedDateBetween(
                        PurchaseOrderStatus.CONFIRMED,
                        today,
                        today.plusDays(ARRIVING_WITHIN_DAYS));

        long delayedCount = purchaseOrderRepository
                .countByStatusAndExpectedDateBefore(
                        PurchaseOrderStatus.CONFIRMED,
                        today);

        List<DelayedPurchaseOrderResponse> delayed = purchaseOrderRepository
                .findByStatusAndExpectedDateBefore(
                        PurchaseOrderStatus.CONFIRMED,
                        today,
                        PageRequest.of(0, DELAYED_LIMIT, Sort.by(
                                "expectedDate", "poNumber")))
                .stream()
                .map(po -> DelayedPurchaseOrderResponse.of(
                        po, today
                ))
                .toList();

        return DashboardSummaryResponse.of(
                statusCounts.get(PurchaseOrderStatus.CONFIRMED),
                arriving,
                delayedCount,
                statusCounts.get(PurchaseOrderStatus.DRAFT),
                statusCounts,
                delayed
        );
    }

    @Transactional(readOnly = true)
    public List<PurchaseOrderActivityResponse> getPurchaseOrderActivities(String employeeNumber) {
        List<PurchaseOrderHistory> histories = purchaseOrderHistoryRepository
                .findTop5ByPerformedByOrderByPerformedAtDescIdDesc(employeeNumber);

        return histories.stream()
                .map(PurchaseOrderActivityResponse::from)
                .toList();
    }

    private Map<PurchaseOrderStatus, Long> countByStatus() {
        Map<PurchaseOrderStatus, Long> counts = new EnumMap<>(PurchaseOrderStatus.class);

        // 0건인 상태도 응답에 0건으로 표시될 수 있도록 초기화
        for (PurchaseOrderStatus status : PurchaseOrderStatus.values()) {
            counts.put(status, 0L);
        }

        purchaseOrderRepository.countGroupByStatus()
                .forEach(count ->
                        counts.put(count.getStatus(), count.getTotal()));

        return counts;
    }
}
