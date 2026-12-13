package org.allright.serverprocurement.purchaseorder.domain;

import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.purchaseorder.exception.PurchaseOrderErrorCode;
import org.allright.serverprocurement.vendor.domain.Vendor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PurchaseOrderTest {
    static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-13T10:00:00+09:00");

    PurchaseOrder po;

    @BeforeEach
    void setUp() {
        Vendor vendor = Vendor.builder()
                .code("V001").name("한빛부품").phone("02-000-0000").address("서울")
                .active(true).at(NOW).build();
        po = PurchaseOrder.draft("PO-2026-0001", vendor, "WH-HQ-001", "서울 창고",
                LocalDate.of(2026, 12, 20), null, "HQ002", "key-1", "hash-1", NOW);
    }

    @Test
    @DisplayName("draft로 만든 PO는 DRAFT이고 라인과 합계가 비어 있다")
    void draft() {
        assertThat(po.getStatus()).isEqualTo(PurchaseOrderStatus.DRAFT);
        assertThat(po.getLines()).isEmpty();
        assertThat(po.getTotalAmount()).isZero();
        assertThat(po.getIdempotencyKey()).isEqualTo("key-1");
        assertThat(po.getRequestHash()).isEqualTo("hash-1");
    }

    @Test
    @DisplayName("라인 번호는 추가한 순서대로 1부터 매겨지고 합계가 누적된다")
    void addLine_numbersAndTotals() {
        po.addLine("ENG-OIL-5W30-1L", "엔진오일", "EA", 8000, 10, NOW);
        po.addLine("OIL-FLT-001", "오일필터", "EA", 3000, 5, NOW);

        assertThat(po.getLines()).extracting(PurchaseOrderLine::getLineNo).containsExactly(1, 2);
        assertThat(po.getLines()).extracting(PurchaseOrderLine::getReceivedQuantity).containsOnly(0);
        assertThat(po.getLineCount()).isEqualTo(2);
        assertThat(po.getTotalQuantity()).isEqualTo(15);
        assertThat(po.getTotalAmount()).isEqualTo(8000 * 10 + 3000 * 5);
    }

    @Test
    @DisplayName("confirm하면 CONFIRMED가 되고 확정자와 확정 시각이 남는다")
    void confirm() {
        po.addLine("ENG-OIL-5W30-1L", "엔진오일", "EA", 8000, 10, NOW);
        OffsetDateTime later = NOW.plusMinutes(5);

        po.confirm("HQ001", later);

        assertThat(po.getStatus()).isEqualTo(PurchaseOrderStatus.CONFIRMED);
        assertThat(po.getConfirmedBy()).isEqualTo("HQ001");
        assertThat(po.getConfirmedAt()).isEqualTo(later);
        assertThat(po.getUpdatedAt()).isEqualTo(later);
    }

    @Test
    @DisplayName("라인이 없으면 확정할 수 없다")
    void confirm_withoutLines() {
        assertThatThrownBy(() -> po.confirm("HQ001", NOW))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(PurchaseOrderErrorCode.EMPTY_LINE);
    }

    @Test
    @DisplayName("이미 확정된 PO는 다시 확정할 수 없다")
    void confirm_twice() {
        po.addLine("ENG-OIL-5W30-1L", "엔진오일", "EA", 8000, 10, NOW);
        po.confirm("HQ001", NOW);

        assertThatThrownBy(() -> po.confirm("HQ001", NOW))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(PurchaseOrderErrorCode.INVALID_STATUS);
    }

    @Test
    @DisplayName("확정된 PO에는 라인을 추가할 수 없다")
    void addLine_afterConfirm() {
        po.addLine("ENG-OIL-5W30-1L", "엔진오일", "EA", 8000, 10, NOW);
        po.confirm("HQ001", NOW);

        assertThatThrownBy(() -> po.addLine("OIL-FLT-001", "오일필터", "EA", 3000, 5, NOW))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(PurchaseOrderErrorCode.INVALID_STATUS);
    }

    @Test
    @DisplayName("저장된 해시와 같은 해시인지 비교한다")
    void hasSameRequest() {
        assertThat(po.hasSameRequest("hash-1")).isTrue();
        assertThat(po.hasSameRequest("hash-2")).isFalse();
    }
}