package org.allright.serverprocurement.purchaseorder.repository;

import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrder;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderStatus;
import org.allright.serverprocurement.vendor.domain.Vendor;
import org.allright.serverprocurement.vendor.repository.VendorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)  // 내장 DB 대신 DB_URL 사용
class PurchaseOrderRepositoryTest {

    static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-20T10:00:00+09:00");
    static final LocalDate TODAY = LocalDate.of(2026, 12, 20);

    @Autowired
    PurchaseOrderRepository purchaseOrderRepository;

    @Autowired
    VendorRepository vendorRepository;

    Vendor vendor;

    @BeforeEach
    void setUp() {
        vendor = vendorRepository.save(Vendor.builder().code("VD-TEST").name("테스트공급사")
                .phone("02-000-0000").address("서울").active(true).at(NOW).build());
    }

    PurchaseOrder save(String poNumber, LocalDate expectedDate, boolean confirm) {
        PurchaseOrder po = PurchaseOrder.draft(poNumber, vendor, "WH-HQ-001", "서울 창고",
                expectedDate, null, "HQ002", poNumber, "hash", NOW);
        po.addLine("ENG-OIL-5W30-1L", "엔진오일 5W-30 1L", "EA", 8000, 10, NOW);
        if (confirm) {
            po.confirm("HQ001", NOW);
        }
        return purchaseOrderRepository.saveAndFlush(po);
    }

    Map<PurchaseOrderStatus, Long> statusCounts() {
        return purchaseOrderRepository.countGroupByStatus().stream()
                .collect(Collectors.toMap(PurchaseOrderRepository.StatusCount::getStatus,
                        PurchaseOrderRepository.StatusCount::getTotal));
    }

    @Nested
    @DisplayName("대시보드 집계 쿼리")
    class Dashboard {

        @Test
        @DisplayName("countGroupByStatus: 상태별 건수가 별칭으로 매핑된다")
        void groupByStatus() {
            Map<PurchaseOrderStatus, Long> before = statusCounts();

            save("PO-TEST-0001", TODAY, false);
            save("PO-TEST-0002", TODAY, true);
            save("PO-TEST-0003", TODAY, true);

            Map<PurchaseOrderStatus, Long> after = statusCounts();
            assertThat(after.getOrDefault(PurchaseOrderStatus.DRAFT, 0L)
                    - before.getOrDefault(PurchaseOrderStatus.DRAFT, 0L)).isEqualTo(1);
            assertThat(after.getOrDefault(PurchaseOrderStatus.CONFIRMED, 0L)
                    - before.getOrDefault(PurchaseOrderStatus.CONFIRMED, 0L)).isEqualTo(2);
        }

        @Test
        @DisplayName("Between은 양 끝 날짜를 포함하고, Before는 당일을 제외한다")
        void dateBoundaries() {
            long arrivingBefore = purchaseOrderRepository.countByStatusAndExpectedDateBetween(
                    PurchaseOrderStatus.CONFIRMED, TODAY, TODAY.plusDays(7));
            long delayedBefore = purchaseOrderRepository.countByStatusAndExpectedDateBefore(
                    PurchaseOrderStatus.CONFIRMED, TODAY);

            save("PO-TEST-0011", TODAY.minusDays(1), true);   // 지연
            save("PO-TEST-0012", TODAY, true);                // 도착 예정 (당일)
            save("PO-TEST-0013", TODAY.plusDays(7), true);    // 도착 예정 (7일째)
            save("PO-TEST-0014", TODAY.plusDays(8), true);    // 범위 밖
            save("PO-TEST-0015", TODAY.minusDays(3), false);  // DRAFT는 제외

            assertThat(purchaseOrderRepository.countByStatusAndExpectedDateBetween(
                    PurchaseOrderStatus.CONFIRMED, TODAY, TODAY.plusDays(7)) - arrivingBefore).isEqualTo(2);
            assertThat(purchaseOrderRepository.countByStatusAndExpectedDateBefore(
                    PurchaseOrderStatus.CONFIRMED, TODAY) - delayedBefore).isEqualTo(1);
        }
    }
}