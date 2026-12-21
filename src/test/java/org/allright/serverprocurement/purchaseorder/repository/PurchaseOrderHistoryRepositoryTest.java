package org.allright.serverprocurement.purchaseorder.repository;

import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrder;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderAction;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderHistory;
import org.allright.serverprocurement.vendor.domain.Vendor;
import org.allright.serverprocurement.vendor.repository.VendorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)  // 내장 DB 대신 DB_URL 사용
class PurchaseOrderHistoryRepositoryTest {

    static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-20T10:00:00+09:00");

    // 기존 데이터와 섞이지 않도록 시드에 없는 사번을 쓴다.
    static final String ME = "TEST-ME";
    static final String OTHER = "TEST-OTHER";

    @Autowired
    PurchaseOrderHistoryRepository purchaseOrderHistoryRepository;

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

    PurchaseOrder draft(String poNumber, String createdBy, OffsetDateTime at) {
        PurchaseOrder po = PurchaseOrder.draft(poNumber, vendor, "WH-HQ-001", "서울 창고",
                LocalDate.of(2026, 12, 27), null, createdBy, poNumber, "hash", at);
        po.addLine("ENG-OIL-5W30-1L", "엔진오일 5W-30 1L", "EA", 8000, 10, at);
        return po;
    }

    List<PurchaseOrderHistory> findMine() {
        return purchaseOrderHistoryRepository.findTop5ByPerformedByOrderByPerformedAtDescIdDesc(ME);
    }

    @Test
    @DisplayName("같은 PO라도 본인이 처리한 이력만 조회한다")
    void onlyMine() {
        PurchaseOrder po = draft("PO-TEST-0001", ME, NOW);
        po.confirm(OTHER, NOW.plusMinutes(1));
        purchaseOrderRepository.saveAndFlush(po);

        assertThat(findMine()).singleElement().satisfies(history -> {
            assertThat(history.getPoNumber()).isEqualTo("PO-TEST-0001");
            assertThat(history.getAction()).isEqualTo(PurchaseOrderAction.CREATED);
        });
    }

    @Test
    @DisplayName("저장 순서와 관계없이 처리 시각이 최신인 5건만 조회한다")
    void latestFive() {
        // 처리 시각: 0003 > 0006 > 0001 > 0005 > 0002 > 0004
        purchaseOrderRepository.saveAndFlush(draft("PO-TEST-0001", ME, NOW.plusMinutes(4)));
        purchaseOrderRepository.saveAndFlush(draft("PO-TEST-0002", ME, NOW.plusMinutes(2)));
        purchaseOrderRepository.saveAndFlush(draft("PO-TEST-0003", ME, NOW.plusMinutes(6)));
        purchaseOrderRepository.saveAndFlush(draft("PO-TEST-0004", ME, NOW.plusMinutes(1)));
        purchaseOrderRepository.saveAndFlush(draft("PO-TEST-0005", ME, NOW.plusMinutes(3)));
        purchaseOrderRepository.saveAndFlush(draft("PO-TEST-0006", ME, NOW.plusMinutes(5)));

        assertThat(findMine())
                .extracting(PurchaseOrderHistory::getPoNumber)
                .containsExactly("PO-TEST-0003", "PO-TEST-0006", "PO-TEST-0001", "PO-TEST-0005", "PO-TEST-0002");
    }

    @Test
    @DisplayName("작성과 동시에 확정해 시각이 같으면 나중에 기록된 확정이 먼저 나온다")
    void sameTimeOrderedByIdDesc() {
        PurchaseOrder po = draft("PO-TEST-0001", ME, NOW);
        po.confirm(ME, NOW);
        purchaseOrderRepository.saveAndFlush(po);

        assertThat(findMine())
                .extracting(PurchaseOrderHistory::getAction)
                .containsExactly(PurchaseOrderAction.CONFIRMED, PurchaseOrderAction.CREATED);
    }

    @Test
    @DisplayName("처리한 이력이 없으면 빈 목록이다")
    void empty() {
        assertThat(findMine()).isEmpty();
    }
}
