package org.allright.serverprocurement.purchaseorder.service;

import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrder;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderAction;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderStatus;
import org.allright.serverprocurement.purchaseorder.dto.response.DashboardSummaryResponse;
import org.allright.serverprocurement.purchaseorder.dto.response.PurchaseOrderActivityResponse;
import org.allright.serverprocurement.purchaseorder.repository.PurchaseOrderHistoryRepository;
import org.allright.serverprocurement.purchaseorder.repository.PurchaseOrderRepository;
import org.allright.serverprocurement.vendor.domain.Vendor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

import static java.util.Map.entry;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InternalPurchaseOrderServiceTest {

    // 서울 2026-12-20 10:00
    static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-20T10:00:00+09:00");
    static final LocalDate TODAY = LocalDate.of(2026, 12, 20);

    @Mock
    PurchaseOrderRepository purchaseOrderRepository;

    @Mock
    PurchaseOrderHistoryRepository purchaseOrderHistoryRepository;

    InternalPurchaseOrderService service;

    @BeforeEach
    void setUp() {
        service = new InternalPurchaseOrderService(purchaseOrderRepository,
                purchaseOrderHistoryRepository,
                Clock.fixed(NOW.toInstant(), ZoneId.of("Asia/Seoul")));
    }

    static PurchaseOrderRepository.StatusCount count(PurchaseOrderStatus status, long total) {
        return new PurchaseOrderRepository.StatusCount() {
            public PurchaseOrderStatus getStatus() { return status; }
            public long getTotal() { return total; }
        };
    }

    static PurchaseOrder po(String poNumber, LocalDate expectedDate) {
        Vendor vendor = Vendor.builder().code("V001").name("만도오토").phone("02-000-0000")
                .address("서울").active(true).at(NOW).build();
        return PurchaseOrder.draft(poNumber, vendor, "WH-HQ-001", "서울 창고",
                expectedDate, null, "HQ002", poNumber, "hash", NOW);
    }

    @Nested
    @DisplayName("대시보드 요약")
    class Dashboard {

        @Test
        @DisplayName("건수와 상태별 건수를 모아 반환한다")
        void counts() {
            when(purchaseOrderRepository.countGroupByStatus()).thenReturn(List.of(
                    count(PurchaseOrderStatus.DRAFT, 1), count(PurchaseOrderStatus.CONFIRMED, 2),
                    count(PurchaseOrderStatus.RECEIVED, 12)));
            when(purchaseOrderRepository.countByStatusAndExpectedDateBetween(any(), any(), any())).thenReturn(1L);
            when(purchaseOrderRepository.countByStatusAndExpectedDateBefore(any(), any())).thenReturn(1L);
            when(purchaseOrderRepository.findByStatusAndExpectedDateBefore(any(), any(), any())).thenReturn(List.of());

            DashboardSummaryResponse res = service.getDashboard();

            assertThat(res.inProgressCount()).isEqualTo(2);
            assertThat(res.draftCount()).isEqualTo(1);
            assertThat(res.arrivingWithin7DaysCount()).isEqualTo(1);
            assertThat(res.delayedCount()).isEqualTo(1);
            assertThat(res.statusCounts()).containsExactly(
                    entry(PurchaseOrderStatus.DRAFT, 1L), entry(PurchaseOrderStatus.CONFIRMED, 2L),
                    entry(PurchaseOrderStatus.RECEIVED, 12L), entry(PurchaseOrderStatus.CANCELED, 0L));
        }

        @Test
        @DisplayName("PO가 하나도 없으면 모든 상태가 0이다")
        void empty() {
            when(purchaseOrderRepository.countGroupByStatus()).thenReturn(List.of());

            DashboardSummaryResponse res = service.getDashboard();

            assertThat(res.statusCounts()).hasSize(PurchaseOrderStatus.values().length).containsValues(0L);
            assertThat(res.statusCounts().values()).containsOnly(0L);
            assertThat(res.inProgressCount()).isZero();
            assertThat(res.draftCount()).isZero();
            assertThat(res.delayed()).isEmpty();
        }

        @Test
        @DisplayName("도착 예정은 오늘~오늘+7, 지연은 오늘 이전으로 CONFIRMED만 센다")
        void dateRanges() {
            when(purchaseOrderRepository.countGroupByStatus()).thenReturn(List.of());

            service.getDashboard();

            verify(purchaseOrderRepository).countByStatusAndExpectedDateBetween(
                    PurchaseOrderStatus.CONFIRMED, TODAY, LocalDate.of(2026, 12, 27));
            verify(purchaseOrderRepository).countByStatusAndExpectedDateBefore(
                    PurchaseOrderStatus.CONFIRMED, TODAY);
        }

        @Test
        @DisplayName("지연 목록은 오래 밀린 순으로 최대 5건만 조회한다")
        void delayedPage() {
            when(purchaseOrderRepository.countGroupByStatus()).thenReturn(List.of());

            service.getDashboard();

            ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
            verify(purchaseOrderRepository).findByStatusAndExpectedDateBefore(
                    eq(PurchaseOrderStatus.CONFIRMED), eq(TODAY), captor.capture());
            assertThat(captor.getValue().getPageNumber()).isZero();
            assertThat(captor.getValue().getPageSize()).isEqualTo(5);
            assertThat(captor.getValue().getSort()).isEqualTo(Sort.by("expectedDate", "poNumber"));
        }

        @Test
        @DisplayName("지연 항목에 PO 번호 · 공급사명 · 지연 일수를 담는다")
        void delayedItem() {
            when(purchaseOrderRepository.countGroupByStatus()).thenReturn(List.of());
            when(purchaseOrderRepository.findByStatusAndExpectedDateBefore(any(), any(), any()))
                    .thenReturn(List.of(po("PO-2026-0119", LocalDate.of(2026, 12, 18))));

            DashboardSummaryResponse res = service.getDashboard();

            assertThat(res.delayed()).singleElement().satisfies(d -> {
                assertThat(d.poNo()).isEqualTo("PO-2026-0119");
                assertThat(d.vendorName()).isEqualTo("만도오토");
                assertThat(d.expectedDate()).isEqualTo(LocalDate.of(2026, 12, 18));
                assertThat(d.delayDays()).isEqualTo(2);
            });
        }

        @Test
        @DisplayName("서울 자정 직후에도 서울 날짜를 오늘로 쓴다")
        void seoulDateAfterMidnight() {
            // 서울 2026-12-21 00:30 = UTC 2026-12-20 15:30
            InternalPurchaseOrderService seoul = new InternalPurchaseOrderService(purchaseOrderRepository,
                    purchaseOrderHistoryRepository,
                    Clock.fixed(OffsetDateTime.parse("2026-12-21T00:30:00+09:00").toInstant(), ZoneId.of("Asia/Seoul")));
            when(purchaseOrderRepository.countGroupByStatus()).thenReturn(List.of());

            seoul.getDashboard();

            verify(purchaseOrderRepository).countByStatusAndExpectedDateBefore(
                    PurchaseOrderStatus.CONFIRMED, LocalDate.of(2026, 12, 21));
        }
    }

    @Nested
    @DisplayName("사용자별 활동")
    class Activities {

        @Test
        @DisplayName("주문 종류 PO · 주문 번호 · 처리 종류 · 처리 시각을 담아 조회된 순서대로 반환한다")
        void mapsInOrder() {
            PurchaseOrder newer = po("PO-2026-0002", TODAY);
            PurchaseOrder older = po("PO-2026-0001", TODAY);
            when(purchaseOrderHistoryRepository.findTop5ByPerformedByOrderByPerformedAtDescIdDesc("HQ002"))
                    .thenReturn(List.of(newer.getHistories().get(0), older.getHistories().get(0)));

            List<PurchaseOrderActivityResponse> res = service.getPurchaseOrderActivities("HQ002");

            assertThat(res).containsExactly(
                    new PurchaseOrderActivityResponse("PO", "PO-2026-0002", PurchaseOrderAction.CREATED, NOW),
                    new PurchaseOrderActivityResponse("PO", "PO-2026-0001", PurchaseOrderAction.CREATED, NOW));
        }

        @Test
        @DisplayName("활동이 없으면 빈 목록을 반환한다")
        void empty() {
            when(purchaseOrderHistoryRepository.findTop5ByPerformedByOrderByPerformedAtDescIdDesc("HQ999"))
                    .thenReturn(List.of());

            assertThat(service.getPurchaseOrderActivities("HQ999")).isEmpty();
        }
    }
}
