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
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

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
                    LocalDate.of(2026, 12, 31), "메모 수정", "HQ002",  later);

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
            po.addLine("ENG-OIL-5W30-1L", "엔진오일", "EA", 8000,
                    10, NOW);

            po.update(vendor("V002", "만도오토"), "WH-HQ-002",
                    "부산 창고", null, null, "HQ002",NOW);

            assertThat(po.getLines()).hasSize(1);
            assertThat(po.getTotalAmount()).isEqualTo(8000 * 10);
        }

        @Test
        @DisplayName("확정된 PO는 수정할 수 없고 헤더가 그대로 남는다")
        void notDraft() {
            confirmWithOneLine();

            assertErrorCode(() -> po.
                            update(vendor("V002", "만도오토"),
                                    "WH-HQ-002", "부산 창고",
                                    null, null, "HQ002",NOW),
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

    // ---------- 처리 이력 ----------

    @Nested
    @DisplayName("처리 이력 (histories)")
    class Histories {

        static final LocalDate RECEIVED_DATE = LocalDate.of(2026, 12, 13);

        @Test
        @DisplayName("작성하면 CREATED 이력이 생긴다 (없음 → DRAFT, 작성자)")
        void created() {
            assertThat(po.getHistories()).singleElement().satisfies(h -> {
                assertThat(h.getAction()).isEqualTo(PurchaseOrderAction.CREATED);
                assertThat(h.getFromStatus()).isNull();
                assertThat(h.getToStatus()).isEqualTo(PurchaseOrderStatus.DRAFT);
                assertThat(h.getPoNumber()).isEqualTo("PO-2026-0001");
                assertThat(h.getPerformedBy()).isEqualTo("HQ002");
                assertThat(h.getPerformedAt()).isEqualTo(NOW);
                assertThat(h.getReceiptNo()).isNull();
                assertThat(h.getLines()).isEmpty();
            });
        }

        @Test
        @DisplayName("DRAFT 수정은 상태가 그대로여도 MODIFIED 이력을 남긴다")
        void modified() {
            OffsetDateTime later = NOW.plusMinutes(10);

            po.update(vendor("V002", "만도오토"), "WH-HQ-002", "부산 창고", null, null, "HQ003", later);

            assertThat(po.getHistories())
                    .extracting(PurchaseOrderHistory::getAction, PurchaseOrderHistory::getFromStatus,
                            PurchaseOrderHistory::getToStatus, PurchaseOrderHistory::getPerformedBy)
                    .containsExactly(
                            tuple(PurchaseOrderAction.CREATED, null, PurchaseOrderStatus.DRAFT, "HQ002"),
                            tuple(PurchaseOrderAction.MODIFIED, PurchaseOrderStatus.DRAFT, PurchaseOrderStatus.DRAFT, "HQ003"));
        }

        @Test
        @DisplayName("확정 후 입고하면 CONFIRMED · RECEIVED 이력이 순서대로 쌓이고, 입고 이력에 회차와 라인 수량이 남는다")
        void confirmedAndReceived() {
            po.addLine("AIR-FLT-002", "에어필터", "EA", 5000, 150, NOW);
            po.addLine("CAB-FLT-003", "캐빈필터", "EA", 7000, 100, NOW);
            po.confirm("HQ001", NOW);

            PurchaseOrderHistory receipt = po.receive("HQ002", RECEIVED_DATE, "검수 이상 없음",
                    Map.of(1, 150, 2, 100), NOW.plusDays(1));

            assertThat(po.getHistories())
                    .extracting(PurchaseOrderHistory::getAction)
                    .containsExactly(PurchaseOrderAction.CREATED, PurchaseOrderAction.CONFIRMED,
                            PurchaseOrderAction.RECEIVED);

            assertThat(receipt).isSameAs(po.getHistories().get(2));
            assertThat(receipt.getFromStatus()).isEqualTo(PurchaseOrderStatus.CONFIRMED);
            assertThat(receipt.getToStatus()).isEqualTo(PurchaseOrderStatus.RECEIVED);
            assertThat(receipt.getReceiptNo()).isEqualTo(1);
            assertThat(receipt.getReceivedDate()).isEqualTo(RECEIVED_DATE);
            assertThat(receipt.getNote()).isEqualTo("검수 이상 없음");
            assertThat(receipt.getLines())
                    .extracting(PurchaseOrderHistoryLine::getLineNo, PurchaseOrderHistoryLine::getSku,
                            PurchaseOrderHistoryLine::getQuantity)
                    .containsExactly(
                            tuple(1, "AIR-FLT-002", 150),
                            tuple(2, "CAB-FLT-003", 100));
        }

        @Test
        @DisplayName("확정 후 취소하면 CONFIRMED → CANCELED 이력에 사유가 남는다")
        void canceledAfterConfirm() {
            confirmWithOneLine();

            po.cancel("HQ001", "공급사 납품 불가", NOW.plusMinutes(5));

            PurchaseOrderHistory last = po.getHistories().get(po.getHistories().size() - 1);
            assertThat(last.getAction()).isEqualTo(PurchaseOrderAction.CANCELED);
            assertThat(last.getFromStatus()).isEqualTo(PurchaseOrderStatus.CONFIRMED);
            assertThat(last.getToStatus()).isEqualTo(PurchaseOrderStatus.CANCELED);
            assertThat(last.getNote()).isEqualTo("공급사 납품 불가");
        }

        @Test
        @DisplayName("처리에 실패하면 이력이 남지 않는다")
        void noHistoryOnFailure() {
            confirmWithOneLine();
            int before = po.getHistories().size();

            assertErrorCode(() -> po.update(vendor("V002", "만도오토"), "WH-HQ-002", "부산 창고",
                    null, null, "HQ002", NOW), PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION);
            assertErrorCode(() -> po.confirm("HQ001", NOW), PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION);

            assertThat(po.getHistories()).hasSize(before);
        }

        @Nested
        @DisplayName("시드 이력 (recordSeedHistories)")
        class Seed {

            static PurchaseOrder seeded(PurchaseOrderStatus status, OffsetDateTime confirmedAt,
                                        OffsetDateTime receivedAt, int receivedQuantity) {
                return PurchaseOrder.builder()
                        .poNumber("PO-2026-0001")
                        .vendor(vendor("V001", "한빛부품"))
                        .warehouseCode("WH-HQ-001").warehouseName("서울 창고")
                        .status(status)
                        .createdBy("HQ002").createdAt(NOW.minusDays(10))
                        .confirmedBy(confirmedAt != null ? "HQ001" : null).confirmedAt(confirmedAt)
                        .receivedBy(receivedAt != null ? "HQ002" : null)
                        .receivedDate(receivedAt != null ? receivedAt.toLocalDate() : null)
                        .receivedAt(receivedAt)
                        .idempotencyKey("seed:PO-2026-0001").requestHash("hash")
                        .lines(List.of(PurchaseOrderLine.builder()
                                .lineNo(1).sku("ENG-OIL-5W30-1L").itemName("엔진오일").unit("EA")
                                .unitPrice(8000).quantity(200).receivedQuantity(receivedQuantity)
                                .at(NOW.minusDays(10)).build()))
                        .build();
            }

            @Test
            @DisplayName("입고된 PO는 CREATED · CONFIRMED · RECEIVED를 원래 시각으로 만들고, 입고 수량은 받은 수량이다")
            void received() {
                OffsetDateTime confirmedAt = NOW.minusDays(9);
                OffsetDateTime receivedAt = NOW.minusDays(1);
                PurchaseOrder seeded = seeded(PurchaseOrderStatus.RECEIVED, confirmedAt, receivedAt, 200);

                seeded.recordSeedHistories();

                assertThat(seeded.getHistories())
                        .extracting(PurchaseOrderHistory::getAction, PurchaseOrderHistory::getToStatus,
                                PurchaseOrderHistory::getPerformedAt)
                        .containsExactly(
                                tuple(PurchaseOrderAction.CREATED, PurchaseOrderStatus.DRAFT, NOW.minusDays(10)),
                                tuple(PurchaseOrderAction.CONFIRMED, PurchaseOrderStatus.CONFIRMED, confirmedAt),
                                tuple(PurchaseOrderAction.RECEIVED, PurchaseOrderStatus.RECEIVED, receivedAt));

                PurchaseOrderHistory receipt = seeded.getHistories().get(2);
                assertThat(receipt.getReceiptNo()).isEqualTo(1);
                assertThat(receipt.getLines()).singleElement()
                        .extracting(PurchaseOrderHistoryLine::getQuantity)
                        .isEqualTo(200);    // 남은 수량(0)이 아니라 받은 수량
            }

            @Test
            @DisplayName("DRAFT PO는 CREATED만 만든다 (현재 상태와 관계없이 DRAFT에서 시작)")
            void draft() {
                PurchaseOrder seeded = seeded(PurchaseOrderStatus.DRAFT, null, null, 0);

                seeded.recordSeedHistories();

                assertThat(seeded.getHistories())
                        .extracting(PurchaseOrderHistory::getAction)
                        .containsExactly(PurchaseOrderAction.CREATED);
            }
        }
    }
}