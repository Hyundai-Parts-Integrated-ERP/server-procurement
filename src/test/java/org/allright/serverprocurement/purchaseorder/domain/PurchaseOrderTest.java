package org.allright.serverprocurement.purchaseorder.domain;

import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.purchaseorder.exception.PurchaseOrderErrorCode;
import org.allright.serverprocurement.vendor.domain.Vendor;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PurchaseOrderTest {

    static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-13T10:00:00+09:00");

    PurchaseOrder po;

    @BeforeEach
    void setUp() {
        po = PurchaseOrder.draft("PO-2026-0001", vendor("V001", "한빛부품"), "WH-HQ-001", "서울 창고",
                LocalDate.of(2026, 12, 20), null, "HQ002", "key-1", "hash-1", NOW);
    }

    // ---------- fixtures ----------

    static Vendor vendor(String code, String name) {
        return Vendor.builder()
                .code(code).name(name).phone("02-000-0000").address("서울")
                .active(true).at(NOW).build();
    }

    // 라인 하나를 붙이고 확정한 PO로 만든다.
    void confirmWithOneLine() {
        po.addLine("ENG-OIL-5W30-1L", "엔진오일", "EA", 8000, 10, NOW);
        po.confirm("HQ001", NOW);
    }

    static void assertErrorCode(ThrowingCallable call, PurchaseOrderErrorCode expected) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(expected);
    }

    // ---------- 생성 ----------

    @Nested
    @DisplayName("생성 (draft)")
    class Draft {

        @Test
        @DisplayName("DRAFT로 시작하고 라인과 합계가 비어 있다")
        void initialState() {
            assertThat(po.getStatus()).isEqualTo(PurchaseOrderStatus.DRAFT);
            assertThat(po.getLines()).isEmpty();
            assertThat(po.getTotalAmount()).isZero();
        }

        @Test
        @DisplayName("멱등성 키와 요청 해시를 함께 저장한다")
        void keepsIdempotencyKeyAndHash() {
            assertThat(po.getIdempotencyKey()).isEqualTo("key-1");
            assertThat(po.getRequestHash()).isEqualTo("hash-1");
        }

        @Test
        @DisplayName("공급사 코드 · 이름을 생성 시점 값으로 스냅샷한다")
        void snapshotsVendor() {
            assertThat(po.getVendorCode()).isEqualTo("V001");
            assertThat(po.getVendorName()).isEqualTo("한빛부품");
        }
    }

    // ---------- 라인 추가 ----------

    @Nested
    @DisplayName("라인 추가 (addLine)")
    class AddLine {

        @Test
        @DisplayName("라인 번호는 추가한 순서대로 1부터 매겨지고 합계가 누적된다")
        void numbersAndTotals() {
            po.addLine("ENG-OIL-5W30-1L", "엔진오일", "EA", 8000, 10, NOW);
            po.addLine("OIL-FLT-001", "오일필터", "EA", 3000, 5, NOW);

            assertThat(po.getLines()).extracting(PurchaseOrderLine::getLineNo).containsExactly(1, 2);
            assertThat(po.getLines()).extracting(PurchaseOrderLine::getReceivedQuantity).containsOnly(0);
            assertThat(po.getLineCount()).isEqualTo(2);
            assertThat(po.getTotalQuantity()).isEqualTo(15);
            assertThat(po.getTotalAmount()).isEqualTo(8000 * 10 + 3000 * 5);
        }

        @Test
        @DisplayName("확정된 PO에는 라인을 추가할 수 없다")
        void notDraft() {
            confirmWithOneLine();

            assertErrorCode(() -> po.addLine("OIL-FLT-001", "오일필터", "EA", 3000, 5, NOW),
                    PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION);
        }
    }

    // ---------- 확정 ----------

    @Nested
    @DisplayName("확정 (confirm)")
    class Confirm {

        @Test
        @DisplayName("CONFIRMED가 되고 확정자와 확정 시각이 남는다")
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
        void withoutLines() {
            assertErrorCode(() -> po.confirm("HQ001", NOW), PurchaseOrderErrorCode.EMPTY_LINE);
        }

        @Test
        @DisplayName("이미 확정된 PO는 다시 확정할 수 없다")
        void twice() {
            confirmWithOneLine();

            assertErrorCode(() -> po.confirm("HQ001", NOW), PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION);
        }
    }

    // ---------- 헤더 수정 ----------

    @Nested
    @DisplayName("헤더 수정 (update)")
    class Update {

        @Test
        @DisplayName("헤더를 바꾸고 공급사명 · 창고명을 수정 시점 값으로 다시 스냅샷한다")
        void update() {
            OffsetDateTime later = NOW.plusMinutes(10);

            po.update(vendor("V002", "만도오토"), "WH-HQ-002", "부산 창고",
                    LocalDate.of(2026, 12, 31), "메모 수정", later);

            assertThat(po.getVendorCode()).isEqualTo("V002");
            assertThat(po.getVendorName()).isEqualTo("만도오토");
            assertThat(po.getWarehouseCode()).isEqualTo("WH-HQ-002");
            assertThat(po.getWarehouseName()).isEqualTo("부산 창고");
            assertThat(po.getExpectedDate()).isEqualTo(LocalDate.of(2026, 12, 31));
            assertThat(po.getNote()).isEqualTo("메모 수정");
            assertThat(po.getUpdatedAt()).isEqualTo(later);
        }

        @Test
        @DisplayName("라인은 건드리지 않는다")
        void keepsLines() {
            po.addLine("ENG-OIL-5W30-1L", "엔진오일", "EA", 8000, 10, NOW);

            po.update(vendor("V002", "만도오토"), "WH-HQ-002", "부산 창고", null, null, NOW);

            assertThat(po.getLines()).hasSize(1);
            assertThat(po.getTotalAmount()).isEqualTo(8000 * 10);
        }

        @Test
        @DisplayName("확정된 PO는 수정할 수 없고 헤더가 그대로 남는다")
        void notDraft() {
            confirmWithOneLine();

            assertErrorCode(() -> po.update(vendor("V002", "만도오토"), "WH-HQ-002", "부산 창고", null, null, NOW),
                    PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION);
            assertThat(po.getVendorCode()).isEqualTo("V001");
        }
    }

    // ---------- 라인 비우기 ----------

    @Nested
    @DisplayName("라인 비우기 (clearLines)")
    class ClearLines {

        @Test
        @DisplayName("라인과 합계를 모두 비운다")
        void clears() {
            po.addLine("ENG-OIL-5W30-1L", "엔진오일", "EA", 8000, 10, NOW);
            po.addLine("OIL-FLT-001", "오일필터", "EA", 3000, 5, NOW);

            po.clearLines(NOW);

            assertThat(po.getLines()).isEmpty();
            assertThat(po.getLineCount()).isZero();
            assertThat(po.getTotalQuantity()).isZero();
            assertThat(po.getTotalAmount()).isZero();
        }

        @Test
        @DisplayName("비운 뒤 다시 추가하면 라인 번호가 1부터 시작하고 합계가 새로 계산된다")
        void restartsNumbering() {
            po.addLine("ENG-OIL-5W30-1L", "엔진오일", "EA", 8000, 10, NOW);
            po.addLine("OIL-FLT-001", "오일필터", "EA", 3000, 5, NOW);
            po.clearLines(NOW);

            po.addLine("TIR-205-55-16", "타이어", "EA", 88000, 2, NOW);

            assertThat(po.getLines()).extracting(PurchaseOrderLine::getLineNo).containsExactly(1);
            assertThat(po.getTotalQuantity()).isEqualTo(2);
            assertThat(po.getTotalAmount()).isEqualTo(88000 * 2);
        }

        @Test
        @DisplayName("확정된 PO는 라인을 비울 수 없고 라인이 그대로 남는다")
        void notDraft() {
            confirmWithOneLine();

            assertErrorCode(() -> po.clearLines(NOW), PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION);
            assertThat(po.getLines()).hasSize(1);
        }
    }

    // ---------- 요청 해시 비교 ----------

    @Nested
    @DisplayName("요청 해시 비교 (hasSameRequest)")
    class HasSameRequest {

        @Test
        @DisplayName("저장된 해시와 같으면 true, 다르면 false")
        void compares() {
            assertThat(po.hasSameRequest("hash-1")).isTrue();
            assertThat(po.hasSameRequest("hash-2")).isFalse();
        }
    }

    @Nested
    @DisplayName("취소 (cancel)")
    class Cancel {

        @Test
        @DisplayName("DRAFT를 취소하면 CANCELED가 되고 취소자 · 시각 · 사유가 남는다")
        void fromDraft() {
            OffsetDateTime later = NOW.plusMinutes(30);

            po.cancel("HQ001", "중복 작성", later);

            assertThat(po.getStatus()).isEqualTo(PurchaseOrderStatus.CANCELED);
            assertThat(po.getCanceledBy()).isEqualTo("HQ001");
            assertThat(po.getCanceledAt()).isEqualTo(later);
            assertThat(po.getCancelReason()).isEqualTo("중복 작성");
            assertThat(po.getUpdatedAt()).isEqualTo(later);
        }

        @Test
        @DisplayName("CONFIRMED도 취소할 수 있다")
        void fromConfirmed() {
            confirmWithOneLine();

            po.cancel("HQ001", "공급사 납품 불가", NOW);

            assertThat(po.getStatus()).isEqualTo(PurchaseOrderStatus.CANCELED);
        }

        @Test
        @DisplayName("RECEIVED는 취소할 수 없다")
        void received() {
            ReflectionTestUtils.setField(po, "status", PurchaseOrderStatus.RECEIVED);

            assertErrorCode(() -> po.cancel("HQ001", "사유", NOW), PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION);
            assertThat(po.getCanceledBy()).isNull();
        }

        @Test
        @DisplayName("이미 취소된 PO는 다시 취소할 수 없고 처음 기록이 유지된다")
        void twice() {
            po.cancel("HQ001", "처음 사유", NOW);

            assertErrorCode(() -> po.cancel("HQ002", "다른 사유", NOW.plusMinutes(1)),
                    PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION);
            assertThat(po.getCanceledBy()).isEqualTo("HQ001");
            assertThat(po.getCancelReason()).isEqualTo("처음 사유");
        }

        @Test
        @DisplayName("취소된 PO는 수정 · 확정할 수 없다")
        void canceledIsFinal() {
            po.addLine("ENG-OIL-5W30-1L", "엔진오일", "EA", 8000, 10, NOW);
            po.cancel("HQ001", "사유", NOW);

            assertErrorCode(() -> po.confirm("HQ001", NOW), PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION);
            assertErrorCode(() -> po.clearLines(NOW), PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION);
        }
    }

    @Nested
    @DisplayName("입고 (receive)")
    class Receive {

        static final LocalDate RECEIVED_DATE = LocalDate.of(2026, 12, 13);

        @BeforeEach
        void confirmWithTwoLines() {
            po.addLine("AIR-FLT-002", "에어필터", "EA", 4000, 150, NOW);
            po.addLine("CAB-FLT-003", "캐빈필터", "EA", 7500, 100, NOW);
            po.confirm("HQ001", NOW);
        }

        @Test
        @DisplayName("모든 라인을 남은 수량 그대로 받으면 RECEIVED가 되고 라인 입고 수량이 채워진다")
        void fullReceipt() {
            OffsetDateTime later = NOW.plusDays(1);

            po.receive("HQ002", RECEIVED_DATE, "검수 이상 없음", Map.of(1, 150, 2, 100), later);

            assertThat(po.getStatus()).isEqualTo(PurchaseOrderStatus.RECEIVED);
            assertThat(po.getReceivedBy()).isEqualTo("HQ002");
            assertThat(po.getReceivedAt()).isEqualTo(later);
            assertThat(po.getReceivedDate()).isEqualTo(RECEIVED_DATE);
            assertThat(po.getReceiveNote()).isEqualTo("검수 이상 없음");
            assertThat(po.getLines()).extracting(PurchaseOrderLine::getReceivedQuantity).containsExactly(150, 100);
            assertThat(po.getLines()).extracting(PurchaseOrderLine::getRemainingQuantity).containsOnly(0);
        }

        @Test
        @DisplayName("수량이 남은 수량보다 적으면 PARTIAL_RECEIPT_NOT_SUPPORTED이고 그대로 남는다")
        void partialQuantity() {
            assertErrorCode(() -> po.receive("HQ002", RECEIVED_DATE, null, Map.of(1, 140, 2, 100), NOW),
                    PurchaseOrderErrorCode.PARTIAL_RECEIPT_NOT_SUPPORTED);
            assertThat(po.getStatus()).isEqualTo(PurchaseOrderStatus.CONFIRMED);
            assertThat(po.getLines()).extracting(PurchaseOrderLine::getReceivedQuantity).containsOnly(0);
        }

        @Test
        @DisplayName("빠진 라인이 있으면 PARTIAL_RECEIPT_NOT_SUPPORTED")
        void missingLine() {
            assertErrorCode(() -> po.receive("HQ002", RECEIVED_DATE, null, Map.of(1, 150), NOW),
                    PurchaseOrderErrorCode.PARTIAL_RECEIPT_NOT_SUPPORTED);
        }

        @Test
        @DisplayName("없는 라인 번호가 섞여 있으면 PARTIAL_RECEIPT_NOT_SUPPORTED")
        void unknownLine() {
            assertErrorCode(() -> po.receive("HQ002", RECEIVED_DATE, null, Map.of(1, 150, 3, 100), NOW),
                    PurchaseOrderErrorCode.PARTIAL_RECEIPT_NOT_SUPPORTED);
        }

        @Test
        @DisplayName("이미 입고된 PO는 다시 입고할 수 없다")
        void twice() {
            po.receive("HQ002", RECEIVED_DATE, null, Map.of(1, 150, 2, 100), NOW);

            assertErrorCode(() -> po.receive("HQ002", RECEIVED_DATE, null, Map.of(1, 150, 2, 100), NOW),
                    PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION);
        }

        @Test
        @DisplayName("입고된 PO는 취소할 수 없다")
        void receivedCannotBeCanceled() {
            po.receive("HQ002", RECEIVED_DATE, null, Map.of(1, 150, 2, 100), NOW);

            assertErrorCode(() -> po.cancel("HQ001", "사유", NOW), PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION);
        }
    }

    @Test
    @DisplayName("입고 (receive): DRAFT는 입고할 수 없다")
    void receive_draft() {
        po.addLine("AIR-FLT-002", "에어필터", "EA", 4000, 150, NOW);

        assertErrorCode(() -> po.receive("HQ002", LocalDate.of(2026, 12, 13), null, Map.of(1, 150), NOW),
                PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION);
    }
}