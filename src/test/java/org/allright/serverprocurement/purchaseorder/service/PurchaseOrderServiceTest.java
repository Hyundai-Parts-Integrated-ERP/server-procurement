package org.allright.serverprocurement.purchaseorder.service;

import org.allright.serverprocurement.global.dto.PageResponse;
import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.global.exception.CommonErrorCode;
import org.allright.serverprocurement.global.exception.ErrorCode;
import org.allright.serverprocurement.global.exception.ErrorResponse;
import org.allright.serverprocurement.purchaseorder.client.*;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrder;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderLine;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderStatus;
import org.allright.serverprocurement.purchaseorder.dto.PurchaseOrderSearchCriteria;
import org.allright.serverprocurement.purchaseorder.dto.request.*;
import org.allright.serverprocurement.purchaseorder.dto.response.*;
import org.allright.serverprocurement.purchaseorder.event.PurchaseOrderConfirmedEvent;
import org.allright.serverprocurement.purchaseorder.event.PurchaseOrderReceivedEvent;
import org.allright.serverprocurement.purchaseorder.exception.PurchaseOrderErrorCode;
import org.allright.serverprocurement.purchaseorder.repository.PurchaseOrderRepository;
import org.allright.serverprocurement.vendor.domain.Vendor;
import org.allright.serverprocurement.vendor.exception.VendorErrorCode;
import org.allright.serverprocurement.vendor.repository.VendorRepository;
import org.assertj.core.api.ThrowableAssert;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.*;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PurchaseOrderServiceTest {

    static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-13T10:00:00+09:00");
    static final String KEY = "7c1d2c1e-5b8a-4f0e-9a3d-2f6b1c9e4d10";

    @Mock
    VendorRepository vendorRepository;

    @Mock
    PurchaseOrderRepository purchaseOrderRepository;

    @Mock
    WarehouseClient warehouseClient;

    @Mock
    ItemClient itemClient;

    @Mock
    StockClient stockClient;

    @Mock
    ApplicationEventPublisher eventPublisher;

    PurchaseOrderService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.toInstant(), ZoneId.of("Asia/Seoul"));
        service = new PurchaseOrderService(vendorRepository, purchaseOrderRepository,
                warehouseClient, itemClient, stockClient, eventPublisher, clock);
    }

    // ---------- fixtures ----------

    static Vendor vendor(boolean active) {
        return Vendor.builder()
                .code("V001").name("한빛부품").phone("02-000-0000").address("서울")
                .active(active).at(NOW).build();
    }

    static WarehouseInfo warehouse(String type, boolean active) {
        return new WarehouseInfo("WH-HQ-001", "서울 창고", type, null, active);
    }

    static ItemInfo item(String sku, String name, int unitPrice, boolean active) {
        return new ItemInfo(sku, name, "EA", unitPrice, active);
    }

    static CreatePurchaseOrderLineRequest line(String sku, int quantity) {
        return new CreatePurchaseOrderLineRequest(sku, quantity);
    }

    static CreatePurchaseOrderRequest request(Boolean confirm, CreatePurchaseOrderLineRequest... lines) {
        return new CreatePurchaseOrderRequest("V001", "WH-HQ-001",
                LocalDate.of(2026, 12, 20), "보충 발주", confirm, List.of(lines));
    }

    static PurchaseOrder existingPo(String poNumber, String key, String hash) {
        PurchaseOrder po = PurchaseOrder.draft(poNumber, vendor(true), "WH-HQ-001", "서울 창고",
                LocalDate.of(2026, 12, 20), null, "HQ002", key, hash, NOW);
        po.addLine("ENG-OIL-5W30-1L", "엔진오일 5W-30 1L", "EA", 8000, 10, NOW);
        return po;
    }

    // 검증을 모두 통과하는 기본 스텁. 오류 테스트에서는 필요한 만큼만 따로 스텁한다.
    void stubUntilSave(Map<String, ItemInfo> items) {
        when(purchaseOrderRepository.findByIdempotencyKey(KEY)).thenReturn(Optional.empty());
        when(vendorRepository.findByCode("V001")).thenReturn(Optional.of(vendor(true)));
        when(warehouseClient.find("WH-HQ-001")).thenReturn(Optional.of(warehouse("HQ", true)));
        when(itemClient.lookup(any())).thenReturn(items);
        when(purchaseOrderRepository.findTopByPoNumberStartingWithOrderByPoNumberDesc("PO-2026-"))
                .thenReturn(Optional.empty());
        when(purchaseOrderRepository.saveAndFlush(any(PurchaseOrder.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    void assertError(ThrowableAssert.ThrowingCallable call, ErrorCode expected) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(expected);
        verify(purchaseOrderRepository, never()).saveAndFlush(any());
        verifyNoInteractions(eventPublisher);
    }

    PurchaseOrderConfirmedEvent publishedConfirmedEvent() {
        ArgumentCaptor<PurchaseOrderConfirmedEvent> captor =
                ArgumentCaptor.forClass(PurchaseOrderConfirmedEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        return captor.getValue();
    }

    static final Map<String, ItemInfo> TWO_ITEMS = Map.of(
            "ENG-OIL-5W30-1L", item("ENG-OIL-5W30-1L", "엔진오일 5W-30 1L", 8000, true),
            "OIL-FLT-001", item("OIL-FLT-001", "오일필터", 3000, true));

    // ---------- 정상 생성 ----------

    @Nested
    @DisplayName("정상 생성")
    class Create {

        @Test
        @DisplayName("DRAFT로 저장되고, 라인은 Item 마스터 값으로 스냅샷된다")
        void draft() {
            stubUntilSave(TWO_ITEMS);
            var req = request(false, line("ENG-OIL-5W30-1L", 10), line("OIL-FLT-001", 5));

            PurchaseOrderResponse res = service.createPurchaseOrder("HQ002", KEY, req);

            assertThat(res.poNumber()).isEqualTo("PO-2026-0001");
            assertThat(res.status()).isEqualTo(PurchaseOrderStatus.DRAFT);
            assertThat(res.vendorCode()).isEqualTo("V001");
            assertThat(res.warehouseName()).isEqualTo("서울 창고");
            assertThat(res.createdBy()).isEqualTo("HQ002");
            assertThat(res.createdAt()).isEqualTo(NOW);
            assertThat(res.confirmedBy()).isNull();
            assertThat(res.confirmedAt()).isNull();

            assertThat(res.lines()).extracting(PurchaseOrderLineResponse::lineNo).containsExactly(1, 2);
            assertThat(res.lines()).extracting(PurchaseOrderLineResponse::itemName)
                    .containsExactly("엔진오일 5W-30 1L", "오일필터");
            assertThat(res.lines()).extracting(PurchaseOrderLineResponse::unitPrice).containsExactly(8000, 3000);
            assertThat(res.totalAmount()).isEqualTo(8000 * 10 + 3000 * 5);
        }

        @Test
        @DisplayName("멱등성 키와 서버가 계산한 요청 해시가 함께 저장된다")
        void savesKeyAndHash() {
            stubUntilSave(TWO_ITEMS);
            var req = request(false, line("ENG-OIL-5W30-1L", 10));

            service.createPurchaseOrder("HQ002", KEY, req);

            ArgumentCaptor<PurchaseOrder> captor = ArgumentCaptor.forClass(PurchaseOrder.class);
            verify(purchaseOrderRepository).saveAndFlush(captor.capture());
            assertThat(captor.getValue().getIdempotencyKey()).isEqualTo(KEY);
            assertThat(captor.getValue().getRequestHash()).isEqualTo(req.sha256());
            assertThat(captor.getValue().getCreatedBy()).isEqualTo("HQ002");
        }

        @Test
        @DisplayName("confirm=true면 CONFIRMED로 저장되고 확정자는 작성자다")
        void confirmImmediately() {
            stubUntilSave(TWO_ITEMS);

            PurchaseOrderResponse res = service.createPurchaseOrder("HQ002", KEY,
                    request(true, line("ENG-OIL-5W30-1L", 10)));

            assertThat(res.status()).isEqualTo(PurchaseOrderStatus.CONFIRMED);
            assertThat(res.confirmedBy()).isEqualTo("HQ002");
            assertThat(res.confirmedAt()).isEqualTo(NOW);
        }

        @Test
        @DisplayName("confirm=true면 확정 이벤트를 발행한다")
        void confirmImmediately_publishesEvent() {
            stubUntilSave(TWO_ITEMS);

            service.createPurchaseOrder("HQ002", KEY, request(true, line("ENG-OIL-5W30-1L", 10)));

            PurchaseOrderConfirmedEvent event = publishedConfirmedEvent();
            assertThat(event.poNumber()).isEqualTo("PO-2026-0001");
            assertThat(event.vendorName()).isEqualTo("한빛부품");
            assertThat(event.expectedDate()).isEqualTo(LocalDate.of(2026, 12, 20));
            assertThat(event.confirmedBy()).isEqualTo("HQ002");
            assertThat(event.traceId()).isNotBlank();
        }

        @Test
        @DisplayName("DRAFT로 저장하면 확정 이벤트를 발행하지 않는다")
        void draft_doesNotPublishEvent() {
            stubUntilSave(TWO_ITEMS);

            service.createPurchaseOrder("HQ002", KEY, request(false, line("ENG-OIL-5W30-1L", 10)));

            verifyNoInteractions(eventPublisher);
        }

        @Test
        @DisplayName("그해 마지막 PO 번호 다음 번호를 4자리로 채워 붙인다")
        void nextPoNumber() {
            stubUntilSave(TWO_ITEMS);
            when(purchaseOrderRepository.findTopByPoNumberStartingWithOrderByPoNumberDesc("PO-2026-"))
                    .thenReturn(Optional.of(existingPo("PO-2026-0009", "other-key", "other-hash")));

            PurchaseOrderResponse res = service.createPurchaseOrder("HQ002", KEY,
                    request(false, line("ENG-OIL-5W30-1L", 10)));

            assertThat(res.poNumber()).isEqualTo("PO-2026-0010");
        }
    }

    // ---------- 멱등성 ----------

    @Nested
    @DisplayName("멱등성")
    class Idempotency {

        @Test
        @DisplayName("같은 키·같은 본문이면 외부 호출과 저장 없이 이전 결과를 돌려준다")
        void replay() {
            var req = request(false, line("ENG-OIL-5W30-1L", 10));
            when(purchaseOrderRepository.findByIdempotencyKey(KEY))
                    .thenReturn(Optional.of(existingPo("PO-2026-0003", KEY, req.sha256())));

            PurchaseOrderResponse res = service.createPurchaseOrder("HQ002", KEY, req);

            assertThat(res.poNumber()).isEqualTo("PO-2026-0003");
            verifyNoInteractions(vendorRepository, warehouseClient, itemClient);
            verify(purchaseOrderRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("이미 확정된 PO의 재요청이면 확정 이벤트를 다시 발행하지 않는다")
        void replay_doesNotPublishEvent() {
            var req = request(true, line("ENG-OIL-5W30-1L", 10));
            PurchaseOrder confirmed = existingPo("PO-2026-0003", KEY, req.sha256());
            confirmed.confirm("HQ002", NOW);
            when(purchaseOrderRepository.findByIdempotencyKey(KEY)).thenReturn(Optional.of(confirmed));

            PurchaseOrderResponse res = service.createPurchaseOrder("HQ002", KEY, req);

            assertThat(res.status()).isEqualTo(PurchaseOrderStatus.CONFIRMED);
            verifyNoInteractions(eventPublisher);
        }

        @Test
        @DisplayName("같은 키·다른 본문이면 IDEMPOTENCY_KEY_REUSED")
        void reusedKey() {
            var first = request(false, line("ENG-OIL-5W30-1L", 10));
            var changed = request(false, line("ENG-OIL-5W30-1L", 11));
            when(purchaseOrderRepository.findByIdempotencyKey(KEY))
                    .thenReturn(Optional.of(existingPo("PO-2026-0003", KEY, first.sha256())));

            assertError(() -> service.createPurchaseOrder("HQ002", KEY, changed),
                    PurchaseOrderErrorCode.IDEMPOTENCY_KEY_REUSED);
            verifyNoInteractions(vendorRepository, warehouseClient, itemClient);
        }

        @Test
        @DisplayName("본문 내용이 같으면 해시도 같다")
        void sameBodySameHash() {
            assertThat(request(false, line("ENG-OIL-5W30-1L", 10)).sha256())
                    .isEqualTo(request(false, line("ENG-OIL-5W30-1L", 10)).sha256())
                    .hasSize(64);
        }

        @Test
        @DisplayName("findReplay: 저장된 PO가 있으면 그 결과를, 없으면 빈 값을 돌려준다")
        void findReplay() {
            var req = request(false, line("ENG-OIL-5W30-1L", 10));
            when(purchaseOrderRepository.findByIdempotencyKey(KEY))
                    .thenReturn(Optional.of(existingPo("PO-2026-0003", KEY, req.sha256())))
                    .thenReturn(Optional.empty());

            assertThat(service.findReplay(KEY, req)).get()
                    .extracting(PurchaseOrderResponse::poNumber).isEqualTo("PO-2026-0003");
            assertThat(service.findReplay(KEY, req)).isEmpty();
        }
    }

    // ---------- 검증 실패 ----------

    @Nested
    @DisplayName("검증 실패")
    class Validation {

        final CreatePurchaseOrderRequest req = request(false, line("ENG-OIL-5W30-1L", 10));

        @BeforeEach
        void noPreviousRequest() {
            when(purchaseOrderRepository.findByIdempotencyKey(KEY)).thenReturn(Optional.empty());
        }

        @Test
        @DisplayName("공급사가 없으면 VENDOR_NOT_FOUND")
        void vendorNotFound() {
            when(vendorRepository.findByCode("V001")).thenReturn(Optional.empty());

            assertError(() -> service.createPurchaseOrder("HQ002", KEY, req), VendorErrorCode.VENDOR_NOT_FOUND);
            verifyNoInteractions(warehouseClient, itemClient);
        }

        @Test
        @DisplayName("공급사가 비활성이면 INACTIVE_VENDOR")
        void vendorInactive() {
            when(vendorRepository.findByCode("V001")).thenReturn(Optional.of(vendor(false)));

            assertError(() -> service.createPurchaseOrder("HQ002", KEY, req), VendorErrorCode.INACTIVE_VENDOR);
        }

        @Test
        @DisplayName("창고가 없으면 WAREHOUSE_NOT_FOUND")
        void warehouseNotFound() {
            when(vendorRepository.findByCode("V001")).thenReturn(Optional.of(vendor(true)));
            when(warehouseClient.find("WH-HQ-001")).thenReturn(Optional.empty());

            assertError(() -> service.createPurchaseOrder("HQ002", KEY, req),
                    PurchaseOrderErrorCode.WAREHOUSE_NOT_FOUND);
            verifyNoInteractions(itemClient);
        }

        @Test
        @DisplayName("창고가 비활성이면 INACTIVE_WAREHOUSE")
        void warehouseInactive() {
            when(vendorRepository.findByCode("V001")).thenReturn(Optional.of(vendor(true)));
            when(warehouseClient.find("WH-HQ-001")).thenReturn(Optional.of(warehouse("HQ", false)));

            assertError(() -> service.createPurchaseOrder("HQ002", KEY, req),
                    PurchaseOrderErrorCode.INACTIVE_WAREHOUSE);
        }

        @Test
        @DisplayName("본사 창고가 아니면 NOT_HQ_WAREHOUSE")
        void branchWarehouse() {
            when(vendorRepository.findByCode("V001")).thenReturn(Optional.of(vendor(true)));
            when(warehouseClient.find("WH-HQ-001")).thenReturn(Optional.of(warehouse("BRANCH", true)));

            assertError(() -> service.createPurchaseOrder("HQ002", KEY, req),
                    PurchaseOrderErrorCode.NOT_HQ_WAREHOUSE);
        }

        @Test
        @DisplayName("같은 SKU가 두 라인에 있으면 Item 조회 전에 DUPLICATE_SKU")
        void duplicateSku() {
            when(vendorRepository.findByCode("V001")).thenReturn(Optional.of(vendor(true)));
            when(warehouseClient.find("WH-HQ-001")).thenReturn(Optional.of(warehouse("HQ", true)));
            var dup = request(false, line("ENG-OIL-5W30-1L", 10), line("ENG-OIL-5W30-1L", 3));

            assertError(() -> service.createPurchaseOrder("HQ002", KEY, dup),
                    PurchaseOrderErrorCode.DUPLICATE_SKU);
            verifyNoInteractions(itemClient);
        }

        @Test
        @DisplayName("Item에 없는 SKU면 ITEM_NOT_FOUND")
        void itemMissing() {
            when(vendorRepository.findByCode("V001")).thenReturn(Optional.of(vendor(true)));
            when(warehouseClient.find("WH-HQ-001")).thenReturn(Optional.of(warehouse("HQ", true)));
            when(itemClient.lookup(any())).thenReturn(Map.of());
            when(purchaseOrderRepository.findTopByPoNumberStartingWithOrderByPoNumberDesc("PO-2026-"))
                    .thenReturn(Optional.empty());

            assertError(() -> service.createPurchaseOrder("HQ002", KEY, req),
                    PurchaseOrderErrorCode.ITEM_NOT_FOUND);
        }

        @Test
        @DisplayName("비활성 부품이면 INACTIVE_ITEM")
        void itemInactive() {
            when(vendorRepository.findByCode("V001")).thenReturn(Optional.of(vendor(true)));
            when(warehouseClient.find("WH-HQ-001")).thenReturn(Optional.of(warehouse("HQ", true)));
            when(itemClient.lookup(any())).thenReturn(Map.of(
                    "ENG-OIL-5W30-1L", item("ENG-OIL-5W30-1L", "엔진오일", 8000, false)));
            when(purchaseOrderRepository.findTopByPoNumberStartingWithOrderByPoNumberDesc("PO-2026-"))
                    .thenReturn(Optional.empty());

            assertError(() -> service.createPurchaseOrder("HQ002", KEY, req),
                    PurchaseOrderErrorCode.INACTIVE_ITEM);
        }
    }

    @Nested
    @DisplayName("상세 조회")
    class Detail {

        @Test
        @DisplayName("PO 번호로 찾아 라인까지 응답으로 바꾼다")
        void found() {
            when(purchaseOrderRepository.findByPoNumber("PO-2026-0003"))
                    .thenReturn(Optional.of(existingPo("PO-2026-0003", KEY, "hash")));

            PurchaseOrderResponse res = service.getPurchaseOrder("PO-2026-0003");

            assertThat(res.poNumber()).isEqualTo("PO-2026-0003");
            assertThat(res.status()).isEqualTo(PurchaseOrderStatus.DRAFT);
            assertThat(res.lines()).extracting(PurchaseOrderLineResponse::lineNo).containsExactly(1);
            assertThat(res.lines()).extracting(PurchaseOrderLineResponse::sku).containsExactly("ENG-OIL-5W30-1L");
            assertThat(res.totalAmount()).isEqualTo(8000 * 10);
        }

        @Test
        @DisplayName("없는 PO 번호면 PURCHASE_ORDER_NOT_FOUND")
        void notFound() {
            when(purchaseOrderRepository.findByPoNumber("PO-2026-9999")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getPurchaseOrder("PO-2026-9999"))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(PurchaseOrderErrorCode.PURCHASE_ORDER_NOT_FOUND);
        }

        @Test
        @DisplayName("조회는 외부 서비스를 호출하지 않는다")
        void noExternalCalls() {
            when(purchaseOrderRepository.findByPoNumber("PO-2026-0003"))
                    .thenReturn(Optional.of(existingPo("PO-2026-0003", KEY, "hash")));

            service.getPurchaseOrder("PO-2026-0003");

            verifyNoInteractions(vendorRepository, warehouseClient, itemClient);
        }
    }

    @Nested
    @DisplayName("목록 조회")
    class Search {

        static final ZoneOffset KST = ZoneOffset.ofHours(9);
        static final PurchaseOrderSearchRequest EMPTY =
                new PurchaseOrderSearchRequest(null, null, null, null, null);

        static PurchaseOrderSearchRequest period(LocalDate from, LocalDate to) {
            return new PurchaseOrderSearchRequest(null, null, null, from, to);
        }

        static PurchaseOrderSearchRequest statuses(List<PurchaseOrderStatus> statuses) {
            return new PurchaseOrderSearchRequest(null, statuses, null, null, null);
        }

        @SuppressWarnings("unchecked")
        void stubFindAll(List<PurchaseOrder> content) {
            when(purchaseOrderRepository.findAll(any(Specification.class), any(Pageable.class)))
                    .thenAnswer(inv -> new PageImpl<>(content, inv.getArgument(1), content.size()));
        }

        // ---------- 조건 확정 (toCriteria) ----------

        @Test
        @DisplayName("기간을 생략하면 오늘 기준 최근 90일을 서울 자정 기준으로 조회한다")
        void defaultPeriod() {
            PurchaseOrderSearchCriteria criteria = service.toCriteria(EMPTY);

            assertThat(criteria.start()).isEqualTo(OffsetDateTime.of(2026, 9, 14, 0, 0, 0, 0, KST));
            assertThat(criteria.end()).isEqualTo(OffsetDateTime.of(2026, 12, 14, 0, 0, 0, 0, KST));
        }

        @Test
        @DisplayName("지정한 기간은 to 다음 날 자정 전까지 포함한다")
        void givenPeriod() {
            PurchaseOrderSearchCriteria criteria =
                    service.toCriteria(period(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10)));

            assertThat(criteria.start()).isEqualTo(OffsetDateTime.of(2026, 12, 1, 0, 0, 0, 0, KST));
            assertThat(criteria.end()).isEqualTo(OffsetDateTime.of(2026, 12, 11, 0, 0, 0, 0, KST));
        }

        @Test
        @DisplayName("상태를 생략하거나 비우면 취소를 제외한 상태로 조회한다 (sales와 같음)")
        void defaultStatuses() {
            assertThat(service.toCriteria(EMPTY).statuses()).containsExactly(
                    PurchaseOrderStatus.DRAFT, PurchaseOrderStatus.CONFIRMED, PurchaseOrderStatus.RECEIVED);
            assertThat(service.toCriteria(statuses(List.of())).statuses()).containsExactly(
                    PurchaseOrderStatus.DRAFT, PurchaseOrderStatus.CONFIRMED, PurchaseOrderStatus.RECEIVED);
        }

        @Test
        @DisplayName("상태를 지정하면 그대로 조회한다 (취소만 따로 볼 수 있다)")
        void givenStatuses() {
            assertThat(service.toCriteria(statuses(List.of(PurchaseOrderStatus.CANCELED))).statuses())
                    .containsExactly(PurchaseOrderStatus.CANCELED);
        }

        @Test
        @DisplayName("키워드 · 공급사 코드는 그대로 넘긴다")
        void passesKeywordAndVendor() {
            PurchaseOrderSearchCriteria criteria = service.toCriteria(
                    new PurchaseOrderSearchRequest("0003", null, "V001", null, null));

            assertThat(criteria.keyword()).isEqualTo("0003");
            assertThat(criteria.vendorCode()).isEqualTo("V001");
        }

        @Test
        @DisplayName("from이 to보다 늦으면 VALIDATION_ERROR")
        void fromAfterTo() {
            assertError(() -> service.toCriteria(period(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 1))),
                    CommonErrorCode.VALIDATION_ERROR);
        }

        @Test
        @DisplayName("365일까지는 조회하고, 366일이면 VALIDATION_ERROR")
        void periodLimit() {
            LocalDate to = LocalDate.of(2026, 12, 13);

            assertThat(service.toCriteria(period(to.minusDays(364), to))).isNotNull();
            assertError(() -> service.toCriteria(period(to.minusDays(365), to)),
                    CommonErrorCode.VALIDATION_ERROR);
        }

        // ---------- 페이지 · 정렬 · 응답 (getPurchaseOrders) ----------

        @Test
        @DisplayName("요청 정렬 뒤에 id를 덧붙여 순서를 고정한다")
        @SuppressWarnings("unchecked")
        void appendsIdToSort() {
            stubFindAll(List.of());

            service.getPurchaseOrders(EMPTY, PageRequest.of(1, 50, Sort.by(Sort.Direction.DESC, "totalAmount")));

            ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
            verify(purchaseOrderRepository).findAll(any(Specification.class), captor.capture());
            assertThat(captor.getValue()).isEqualTo(PageRequest.of(1, 50,
                    Sort.by(Sort.Direction.DESC, "totalAmount").and(Sort.by("id"))));
        }

        @Test
        @DisplayName("정렬할 수 없는 항목이면 VALIDATION_ERROR이고 조회하지 않는다")
        @SuppressWarnings("unchecked")
        void invalidSort() {
            assertError(() -> service.getPurchaseOrders(EMPTY, PageRequest.of(0, 20, Sort.by("lines"))),
                    CommonErrorCode.VALIDATION_ERROR);
            verify(purchaseOrderRepository, never()).findAll(any(Specification.class), any(Pageable.class));
        }

        @Test
        @DisplayName("결과를 요약 응답과 페이지 정보로 바꾼다")
        void mapsSummary() {
            stubFindAll(List.of(existingPo("PO-2026-0003", KEY, "hash")));

            PageResponse<PurchaseOrderSummaryResponse> res =
                    service.getPurchaseOrders(EMPTY, PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt")));

            assertThat(res.content()).singleElement().satisfies(summary -> {
                assertThat(summary.poNumber()).isEqualTo("PO-2026-0003");
                assertThat(summary.status()).isEqualTo(PurchaseOrderStatus.DRAFT);
                assertThat(summary.lineCount()).isEqualTo(1);
                assertThat(summary.totalAmount()).isEqualTo(8000 * 10);
            });
            assertThat(res.page()).isZero();
            assertThat(res.size()).isEqualTo(20);
            assertThat(res.totalElements()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("DRAFT 수정")
    class Modify {

        static final String PO_NUMBER = "PO-2026-0005";

        PurchaseOrder draft;

        @BeforeEach
        void setUp() {
            draft = existingPo(PO_NUMBER, KEY, "hash");     // 라인 1개: ENG-OIL-5W30-1L 8000 × 10
            ReflectionTestUtils.setField(draft, "version", 3L);
        }

        static UpdatePurchaseOrderRequest update(Long version, CreatePurchaseOrderLineRequest... lines) {
            return new UpdatePurchaseOrderRequest("V001", "WH-HQ-001",
                    LocalDate.of(2026, 12, 31), "수정 메모", version, List.of(lines));
        }

        void stubUntilLookup(Map<String, ItemInfo> items) {
            when(purchaseOrderRepository.findByPoNumber(PO_NUMBER)).thenReturn(Optional.of(draft));
            when(vendorRepository.findByCode("V001")).thenReturn(Optional.of(vendor(true)));
            when(warehouseClient.find("WH-HQ-001")).thenReturn(Optional.of(warehouse("HQ", true)));
            when(itemClient.lookup(any())).thenReturn(items);
        }

        @Test
        @DisplayName("헤더와 라인을 요청 값으로 바꾸고, 라인 번호 · 합계를 다시 계산한다")
        void modify() {
            stubUntilLookup(TWO_ITEMS);

            PurchaseOrderResponse res = service.modifyDraftPurchaseOrder("HQ002", PO_NUMBER,
                    update(3L, line("OIL-FLT-001", 5), line("ENG-OIL-5W30-1L", 2)));

            assertThat(res.expectedDate()).isEqualTo(LocalDate.of(2026, 12, 31));
            assertThat(res.note()).isEqualTo("수정 메모");
            assertThat(res.lines()).extracting(PurchaseOrderLineResponse::lineNo).containsExactly(1, 2);
            assertThat(res.lines()).extracting(PurchaseOrderLineResponse::sku)
                    .containsExactly("OIL-FLT-001", "ENG-OIL-5W30-1L");
            assertThat(res.totalAmount()).isEqualTo(3000 * 5 + 8000 * 2);
            assertThat(res.status()).isEqualTo(PurchaseOrderStatus.DRAFT);
            verify(purchaseOrderRepository, atLeastOnce()).flush();
        }

        @Test
        @DisplayName("없는 PO면 PURCHASE_ORDER_NOT_FOUND")
        void notFound() {
            when(purchaseOrderRepository.findByPoNumber(PO_NUMBER)).thenReturn(Optional.empty());

            assertError(() -> service.modifyDraftPurchaseOrder("HQ002", PO_NUMBER, update(3L, line("OIL-FLT-001", 5))),
                    PurchaseOrderErrorCode.PURCHASE_ORDER_NOT_FOUND);
        }

        @Test
        @DisplayName("DRAFT가 아니면 외부 호출 없이 INVALID_STATUS_TRANSITION")
        void notDraft() {
            draft.confirm("HQ001", NOW);
            when(purchaseOrderRepository.findByPoNumber(PO_NUMBER)).thenReturn(Optional.of(draft));

            assertError(() -> service.modifyDraftPurchaseOrder("HQ002", PO_NUMBER, update(3L, line("OIL-FLT-001", 5))),
                    PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION);
            verifyNoInteractions(vendorRepository, warehouseClient, itemClient);
        }

        @Test
        @DisplayName("version이 다르면 외부 호출 없이 CONCURRENT_MODIFICATION")
        void staleVersion() {
            when(purchaseOrderRepository.findByPoNumber(PO_NUMBER)).thenReturn(Optional.of(draft));

            assertError(() -> service.modifyDraftPurchaseOrder("HQ002", PO_NUMBER, update(2L, line("OIL-FLT-001", 5))),
                    CommonErrorCode.CONCURRENT_MODIFICATION);
            verifyNoInteractions(vendorRepository, warehouseClient, itemClient);
            assertThat(draft.getLines()).hasSize(1);
        }

        @Test
        @DisplayName("검증에 실패하면 기존 라인을 건드리지 않는다 (비활성 공급사)")
        void inactiveVendor_keepsLines() {
            when(purchaseOrderRepository.findByPoNumber(PO_NUMBER)).thenReturn(Optional.of(draft));
            when(vendorRepository.findByCode("V001")).thenReturn(Optional.of(vendor(false)));

            assertError(() -> service.modifyDraftPurchaseOrder("HQ002", PO_NUMBER, update(3L, line("OIL-FLT-001", 5))),
                    VendorErrorCode.INACTIVE_VENDOR);
            assertThat(draft.getLines()).extracting(PurchaseOrderLine::getSku).containsExactly("ENG-OIL-5W30-1L");
            verify(purchaseOrderRepository, never()).flush();
        }

        @Test
        @DisplayName("같은 SKU가 두 라인에 있으면 Item 조회 전에 DUPLICATE_SKU")
        void duplicateSku() {
            when(purchaseOrderRepository.findByPoNumber(PO_NUMBER)).thenReturn(Optional.of(draft));
            when(vendorRepository.findByCode("V001")).thenReturn(Optional.of(vendor(true)));
            when(warehouseClient.find("WH-HQ-001")).thenReturn(Optional.of(warehouse("HQ", true)));

            assertError(() -> service.modifyDraftPurchaseOrder("HQ002", PO_NUMBER,
                            update(3L, line("OIL-FLT-001", 5), line("OIL-FLT-001", 1))),
                    PurchaseOrderErrorCode.DUPLICATE_SKU);
            verifyNoInteractions(itemClient);
        }

        @Test
        @DisplayName("Item에 없는 SKU면 ITEM_NOT_FOUND")
        void itemMissing() {
            stubUntilLookup(Map.of());

            assertError(() -> service.modifyDraftPurchaseOrder("HQ002", PO_NUMBER, update(3L, line("OIL-FLT-001", 5))),
                    PurchaseOrderErrorCode.ITEM_NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("확정")
    class Confirm {

        static final String PO_NUMBER = "PO-2026-0005";

        PurchaseOrder draft;

        @BeforeEach
        void setUp() {
            draft = existingPo(PO_NUMBER, KEY, "hash");     // V001 · WH-HQ-001 · ENG-OIL-5W30-1L 8000 × 10
            ReflectionTestUtils.setField(draft, "version", 3L);
        }

        void stubPo() {
            when(purchaseOrderRepository.findByPoNumber(PO_NUMBER)).thenReturn(Optional.of(draft));
        }

        void stubVendorAndWarehouse() {
            when(vendorRepository.findByCode("V001")).thenReturn(Optional.of(vendor(true)));
            when(warehouseClient.find("WH-HQ-001")).thenReturn(Optional.of(warehouse("HQ", true)));
        }

        @Test
        @DisplayName("CONFIRMED가 되고 확정자 · 확정 시각이 남는다")
        void confirm() {
            stubPo();
            stubVendorAndWarehouse();
            when(itemClient.lookup(any())).thenReturn(TWO_ITEMS);

            PurchaseOrderResponse res = service.confirmDraftPurchaseOrder("HQ001", PO_NUMBER, 3L);

            assertThat(res.status()).isEqualTo(PurchaseOrderStatus.CONFIRMED);
            assertThat(res.confirmedBy()).isEqualTo("HQ001");
            assertThat(res.confirmedAt()).isEqualTo(NOW);
            verify(purchaseOrderRepository).flush();
        }

        @Test
        @DisplayName("DB에 반영한 뒤 현재 요청의 traceId를 담아 확정 이벤트를 발행한다")
        void publishesEvent() {
            stubPo();
            stubVendorAndWarehouse();
            when(itemClient.lookup(any())).thenReturn(TWO_ITEMS);

            MDC.put("traceId", "trace-1");
            try {
                service.confirmDraftPurchaseOrder("HQ001", PO_NUMBER, 3L);
            } finally {
                MDC.remove("traceId");
            }

            InOrder inOrder = inOrder(purchaseOrderRepository, eventPublisher);
            inOrder.verify(purchaseOrderRepository).flush();
            inOrder.verify(eventPublisher).publishEvent(new PurchaseOrderConfirmedEvent(
                    PO_NUMBER, "한빛부품", LocalDate.of(2026, 12, 20), "HQ001", "trace-1"));
        }

        @Test
        @DisplayName("요청에 traceId가 없으면 새로 만들어 이벤트에 담는다")
        void publishesEvent_generatesTraceId() {
            stubPo();
            stubVendorAndWarehouse();
            when(itemClient.lookup(any())).thenReturn(TWO_ITEMS);

            service.confirmDraftPurchaseOrder("HQ001", PO_NUMBER, 3L);

            assertThat(publishedConfirmedEvent().traceId()).isNotBlank();
        }

        @Test
        @DisplayName("작성 이후 단가가 바뀌었으면 PRICE_CHANGED이고 DRAFT로 남는다")
        void priceChanged() {
            stubPo();
            stubVendorAndWarehouse();
            when(itemClient.lookup(any())).thenReturn(Map.of(
                    "ENG-OIL-5W30-1L", item("ENG-OIL-5W30-1L", "엔진오일", 9900, true)));

            assertError(() -> service.confirmDraftPurchaseOrder("HQ001", PO_NUMBER, 3L),
                    PurchaseOrderErrorCode.PRICE_CHANGED);
            assertThat(draft.getStatus()).isEqualTo(PurchaseOrderStatus.DRAFT);
            verify(purchaseOrderRepository, never()).flush();
        }

        @Test
        @DisplayName("없는 PO면 PURCHASE_ORDER_NOT_FOUND")
        void notFound() {
            when(purchaseOrderRepository.findByPoNumber(PO_NUMBER)).thenReturn(Optional.empty());

            assertError(() -> service.confirmDraftPurchaseOrder("HQ001", PO_NUMBER, 3L),
                    PurchaseOrderErrorCode.PURCHASE_ORDER_NOT_FOUND);
        }

        @Test
        @DisplayName("DRAFT가 아니면 외부 호출 없이 INVALID_STATUS_TRANSITION")
        void notDraft() {
            draft.confirm("HQ002", NOW);
            stubPo();

            assertError(() -> service.confirmDraftPurchaseOrder("HQ001", PO_NUMBER, 3L),
                    PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION);
            verifyNoInteractions(vendorRepository, warehouseClient, itemClient);
        }

        @Test
        @DisplayName("version이 다르면 외부 호출 없이 CONCURRENT_MODIFICATION")
        void staleVersion() {
            stubPo();

            assertError(() -> service.confirmDraftPurchaseOrder("HQ001", PO_NUMBER, 2L),
                    CommonErrorCode.CONCURRENT_MODIFICATION);
            verifyNoInteractions(vendorRepository, warehouseClient, itemClient);
            assertThat(draft.getStatus()).isEqualTo(PurchaseOrderStatus.DRAFT);
        }

        @Test
        @DisplayName("공급사가 비활성이 됐으면 INACTIVE_VENDOR이고 DRAFT로 남는다")
        void inactiveVendor() {
            stubPo();
            when(vendorRepository.findByCode("V001")).thenReturn(Optional.of(vendor(false)));

            assertError(() -> service.confirmDraftPurchaseOrder("HQ001", PO_NUMBER, 3L),
                    VendorErrorCode.INACTIVE_VENDOR);
            assertThat(draft.getStatus()).isEqualTo(PurchaseOrderStatus.DRAFT);
            verify(purchaseOrderRepository, never()).flush();
        }

        @Test
        @DisplayName("창고가 비활성이 됐으면 INACTIVE_WAREHOUSE")
        void inactiveWarehouse() {
            stubPo();
            when(vendorRepository.findByCode("V001")).thenReturn(Optional.of(vendor(true)));
            when(warehouseClient.find("WH-HQ-001")).thenReturn(Optional.of(warehouse("HQ", false)));

            assertError(() -> service.confirmDraftPurchaseOrder("HQ001", PO_NUMBER, 3L),
                    PurchaseOrderErrorCode.INACTIVE_WAREHOUSE);
            verifyNoInteractions(itemClient);
        }

        @Test
        @DisplayName("Item에 없는 SKU가 있으면 ITEM_NOT_FOUND")
        void itemMissing() {
            stubPo();
            stubVendorAndWarehouse();
            when(itemClient.lookup(any())).thenReturn(Map.of());

            assertError(() -> service.confirmDraftPurchaseOrder("HQ001", PO_NUMBER, 3L),
                    PurchaseOrderErrorCode.ITEM_NOT_FOUND);
        }

        @Test
        @DisplayName("부품이 비활성이 됐으면 INACTIVE_ITEM이고 DRAFT로 남는다")
        void inactiveItem() {
            stubPo();
            stubVendorAndWarehouse();
            when(itemClient.lookup(any())).thenReturn(Map.of(
                    "ENG-OIL-5W30-1L", item("ENG-OIL-5W30-1L", "엔진오일", 8000, false)));

            assertError(() -> service.confirmDraftPurchaseOrder("HQ001", PO_NUMBER, 3L),
                    PurchaseOrderErrorCode.INACTIVE_ITEM);
            assertThat(draft.getStatus()).isEqualTo(PurchaseOrderStatus.DRAFT);
        }

        @Test
        @DisplayName("단가가 바뀐 라인을 모두 위치 · SKU · 이전 · 현재 단가와 함께 알린다")
        void priceChangedLines() {
            draft.addLine("OIL-FLT-001", "오일필터", "EA", 3000, 5, NOW);   // lines[1]
            stubPo();
            stubVendorAndWarehouse();
            when(itemClient.lookup(any())).thenReturn(Map.of(
                    "ENG-OIL-5W30-1L", item("ENG-OIL-5W30-1L", "엔진오일", 9900, true),
                    "OIL-FLT-001", item("OIL-FLT-001", "오일필터", 3200, true)));

            assertThatThrownBy(() -> service.confirmDraftPurchaseOrder("HQ001", PO_NUMBER, 3L))
                    .isInstanceOfSatisfying(BusinessException.class, e -> {
                        assertThat(e.getErrorCode()).isEqualTo(PurchaseOrderErrorCode.PRICE_CHANGED);
                        assertThat(e.getErrors())
                                .extracting(ErrorResponse.FieldViolation::field, ErrorResponse.FieldViolation::reason)
                                .containsExactly(
                                        tuple("lines[0].unitPrice", "ENG-OIL-5W30-1L 단가가 8,000원에서 9,900원으로 변경되었습니다."),
                                        tuple("lines[1].unitPrice", "OIL-FLT-001 단가가 3,000원에서 3,200원으로 변경되었습니다."));
                    });
            assertThat(draft.getStatus()).isEqualTo(PurchaseOrderStatus.DRAFT);
        }

        @Test
        @DisplayName("단가가 그대로인 라인은 알리지 않는다")
        void onlyChangedLines() {
            draft.addLine("OIL-FLT-001", "오일필터", "EA", 3000, 5, NOW);
            stubPo();
            stubVendorAndWarehouse();
            when(itemClient.lookup(any())).thenReturn(Map.of(
                    "ENG-OIL-5W30-1L", item("ENG-OIL-5W30-1L", "엔진오일", 8000, true),
                    "OIL-FLT-001", item("OIL-FLT-001", "오일필터", 3200, true)));

            assertThatThrownBy(() -> service.confirmDraftPurchaseOrder("HQ001", PO_NUMBER, 3L))
                    .isInstanceOfSatisfying(BusinessException.class, e ->
                            assertThat(e.getErrors())
                                    .extracting(ErrorResponse.FieldViolation::field)
                                    .containsExactly("lines[1].unitPrice"));
        }
    }

    @Nested
    @DisplayName("취소")
    class Cancel {

        static final String PO_NUMBER = "PO-2026-0005";

        PurchaseOrder po;

        @BeforeEach
        void setUp() {
            po = existingPo(PO_NUMBER, KEY, "hash");
            ReflectionTestUtils.setField(po, "version", 3L);
        }

        static CancelPurchaseOrderRequest cancel(Long version) {
            return new CancelPurchaseOrderRequest(version, "중복 작성");
        }

        void stubPo() {
            when(purchaseOrderRepository.findByPoNumber(PO_NUMBER)).thenReturn(Optional.of(po));
        }

        @Test
        @DisplayName("CANCELED가 되고 취소자 · 시각 · 사유가 남으며, 외부 서비스는 부르지 않는다")
        void cancelDraft() {
            stubPo();

            PurchaseOrderResponse res = service.cancelPurchaseOrder("HQ001", PO_NUMBER, cancel(3L));

            assertThat(res.status()).isEqualTo(PurchaseOrderStatus.CANCELED);
            assertThat(res.canceledBy()).isEqualTo("HQ001");
            assertThat(res.canceledAt()).isEqualTo(NOW);
            assertThat(res.cancelReason()).isEqualTo("중복 작성");
            verify(purchaseOrderRepository).flush();
            verifyNoInteractions(vendorRepository, warehouseClient, itemClient);
        }

        @Test
        @DisplayName("CONFIRMED도 취소할 수 있다")
        void cancelConfirmed() {
            po.confirm("HQ002", NOW);
            stubPo();

            PurchaseOrderResponse res = service.cancelPurchaseOrder("HQ001", PO_NUMBER, cancel(3L));

            assertThat(res.status()).isEqualTo(PurchaseOrderStatus.CANCELED);
        }

        @Test
        @DisplayName("없는 PO면 PURCHASE_ORDER_NOT_FOUND")
        void notFound() {
            when(purchaseOrderRepository.findByPoNumber(PO_NUMBER)).thenReturn(Optional.empty());

            assertError(() -> service.cancelPurchaseOrder("HQ001", PO_NUMBER, cancel(3L)),
                    PurchaseOrderErrorCode.PURCHASE_ORDER_NOT_FOUND);
        }

        @Test
        @DisplayName("RECEIVED면 INVALID_STATUS_TRANSITION")
        void received() {
            ReflectionTestUtils.setField(po, "status", PurchaseOrderStatus.RECEIVED);
            stubPo();

            assertError(() -> service.cancelPurchaseOrder("HQ001", PO_NUMBER, cancel(3L)),
                    PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION);
            verify(purchaseOrderRepository, never()).flush();
        }

        @Test
        @DisplayName("이미 취소된 PO는 version이 달라도 INVALID_STATUS_TRANSITION (상태를 먼저 확인)")
        void alreadyCanceled_statusFirst() {
            po.cancel("HQ002", "처음 사유", NOW);
            stubPo();

            assertError(() -> service.cancelPurchaseOrder("HQ001", PO_NUMBER, cancel(2L)),
                    PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION);
        }

        @Test
        @DisplayName("version이 다르면 CONCURRENT_MODIFICATION이고 DRAFT로 남는다")
        void staleVersion() {
            stubPo();

            assertError(() -> service.cancelPurchaseOrder("HQ001", PO_NUMBER, cancel(2L)),
                    CommonErrorCode.CONCURRENT_MODIFICATION);
            assertThat(po.getStatus()).isEqualTo(PurchaseOrderStatus.DRAFT);
            verify(purchaseOrderRepository, never()).flush();
        }
    }

    @Nested
    @DisplayName("입고")
    class Receive {

        static final String PO_NUMBER = "PO-2026-0003";
        static final LocalDate TODAY = NOW.toLocalDate();

        PurchaseOrder po;

        @BeforeEach
        void setUp() {
            po = existingPo(PO_NUMBER, KEY, "hash");     // 라인 1: ENG-OIL-5W30-1L × 10
            po.confirm("HQ001", NOW);
            ReflectionTestUtils.setField(po, "version", 3L);
        }

        static ReceivePurchaseOrderRequest receive(LocalDate date, Long version,
                                                   ReceivePurchaseOrderLineRequest... lines) {
            return new ReceivePurchaseOrderRequest(date, "검수 이상 없음", List.of(lines), version);
        }

        static ReceivePurchaseOrderLineRequest line(int lineNo, int quantity) {
            return new ReceivePurchaseOrderLineRequest(lineNo, quantity);
        }

        void stubPo() {
            when(purchaseOrderRepository.findByPoNumber(PO_NUMBER)).thenReturn(Optional.of(po));
        }

        @Test
        @DisplayName("RECEIVED로 바꾸고 flush한 뒤 Inventory 재고 증가를 호출한다")
        void receive() {
            stubPo();

            PurchaseOrderResponse res = service.receivePurchaseOrder("HQ002", PO_NUMBER,
                    receive(TODAY, 3L, line(1, 10)));

            assertThat(res.status()).isEqualTo(PurchaseOrderStatus.RECEIVED);
            assertThat(res.receivedBy()).isEqualTo("HQ002");
            assertThat(res.receivedDate()).isEqualTo(TODAY);
            assertThat(res.receiveNote()).isEqualTo("검수 이상 없음");
            assertThat(res.lines()).extracting(PurchaseOrderLineResponse::receivedQuantity).containsExactly(10);

            // 버전 충돌을 먼저 드러낸 뒤 재고를 늘린다.
            InOrder inOrder = inOrder(purchaseOrderRepository, stockClient);
            inOrder.verify(purchaseOrderRepository).flush();
            inOrder.verify(stockClient).increaseForReceipt(po, "HQ002");
        }

        @Test
        @DisplayName("재고를 늘린 뒤 현재 요청의 traceId를 담아 입고 이벤트를 발행한다")
        void publishesEvent() {
            stubPo();

            MDC.put("traceId", "trace-1");
            try {
                service.receivePurchaseOrder("HQ002", PO_NUMBER, receive(TODAY, 3L, line(1, 10)));
            } finally {
                MDC.remove("traceId");
            }

            InOrder inOrder = inOrder(stockClient, eventPublisher);
            inOrder.verify(stockClient).increaseForReceipt(po, "HQ002");
            inOrder.verify(eventPublisher).publishEvent(new PurchaseOrderReceivedEvent(
                    PO_NUMBER, "한빛부품", "서울 창고", 10, "HQ002", "trace-1"));
        }

        @Test
        @DisplayName("없는 PO면 PURCHASE_ORDER_NOT_FOUND")
        void notFound() {
            when(purchaseOrderRepository.findByPoNumber(PO_NUMBER)).thenReturn(Optional.empty());

            assertError(() -> service.receivePurchaseOrder("HQ002", PO_NUMBER, receive(TODAY, 3L, line(1, 10))),
                    PurchaseOrderErrorCode.PURCHASE_ORDER_NOT_FOUND);
            verifyNoInteractions(stockClient);
        }

        @Test
        @DisplayName("CONFIRMED가 아니면 INVALID_STATUS_TRANSITION이고 재고를 건드리지 않는다")
        void notConfirmed() {
            ReflectionTestUtils.setField(po, "status", PurchaseOrderStatus.DRAFT);
            stubPo();

            assertError(() -> service.receivePurchaseOrder("HQ002", PO_NUMBER, receive(TODAY, 3L, line(1, 10))),
                    PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION);
            verifyNoInteractions(stockClient);
        }

        @Test
        @DisplayName("version이 다르면 CONCURRENT_MODIFICATION")
        void staleVersion() {
            stubPo();

            assertError(() -> service.receivePurchaseOrder("HQ002", PO_NUMBER, receive(TODAY, 2L, line(1, 10))),
                    CommonErrorCode.CONCURRENT_MODIFICATION);
            verifyNoInteractions(stockClient);
        }

        @Test
        @DisplayName("입고 일자가 오늘 이후면 VALIDATION_ERROR")
        void futureDate() {
            stubPo();

            assertError(() -> service.receivePurchaseOrder("HQ002", PO_NUMBER,
                            receive(TODAY.plusDays(1), 3L, line(1, 10))),
                    CommonErrorCode.VALIDATION_ERROR);
            verifyNoInteractions(stockClient);
        }

        @Test
        @DisplayName("수량이 남은 수량과 다르면 PARTIAL_RECEIPT_NOT_SUPPORTED이고 CONFIRMED로 남는다")
        void partial() {
            stubPo();

            assertError(() -> service.receivePurchaseOrder("HQ002", PO_NUMBER, receive(TODAY, 3L, line(1, 9))),
                    PurchaseOrderErrorCode.PARTIAL_RECEIPT_NOT_SUPPORTED);
            assertThat(po.getStatus()).isEqualTo(PurchaseOrderStatus.CONFIRMED);
            verify(purchaseOrderRepository, never()).flush();
            verifyNoInteractions(stockClient);
        }

        @Test
        @DisplayName("같은 라인 번호가 두 번 오면 PARTIAL_RECEIPT_NOT_SUPPORTED")
        void duplicateLine() {
            stubPo();

            assertError(() -> service.receivePurchaseOrder("HQ002", PO_NUMBER,
                            receive(TODAY, 3L, line(1, 10), line(1, 10))),
                    PurchaseOrderErrorCode.PARTIAL_RECEIPT_NOT_SUPPORTED);
            verifyNoInteractions(stockClient);
        }

        @Test
        @DisplayName("Inventory 반영에 실패하면 이벤트 발행 없이 예외를 그대로 올린다 (트랜잭션 롤백 대상)")
        void inventoryFails() {
            stubPo();
            doThrow(new BusinessException(CommonErrorCode.UPSTREAM_UNAVAILABLE))
                    .when(stockClient).increaseForReceipt(any(), any());

            assertError(() -> service.receivePurchaseOrder("HQ002", PO_NUMBER, receive(TODAY, 3L, line(1, 10))),
                    CommonErrorCode.UPSTREAM_UNAVAILABLE);
        }
    }
    @Nested
    @DisplayName("요약(KPI)")
    class Kpi {

        @Test
        @DisplayName("상태별 건수를 모아 반환한다")
        void counts() {
            when(purchaseOrderRepository.countByStatusNot(PurchaseOrderStatus.CANCELED)).thenReturn(9L);
            when(purchaseOrderRepository.countByStatus(PurchaseOrderStatus.DRAFT)).thenReturn(3L);
            when(purchaseOrderRepository.countByStatus(PurchaseOrderStatus.CONFIRMED)).thenReturn(4L);
            when(purchaseOrderRepository.countByStatusAndExpectedDateBefore(any(), any())).thenReturn(1L);

            PurchaseOrderKpiResponse res = service.getKpi();

            assertThat(res.activeCount()).isEqualTo(9);
            assertThat(res.draftCount()).isEqualTo(3);
            assertThat(res.inTransitCount()).isEqualTo(4);
            assertThat(res.delayedCount()).isEqualTo(1);
        }

        @Test
        @DisplayName("지연은 CONFIRMED 중 오늘(서울 기준) 이전 도착 예정일로 센다")
        void delayedUsesSeoulToday() {
            service.getKpi();

            verify(purchaseOrderRepository).countByStatusAndExpectedDateBefore(
                    PurchaseOrderStatus.CONFIRMED, LocalDate.of(2026, 12, 13));
        }

        @Test
        @DisplayName("서울 자정 직후에는 UTC 날짜가 아니라 서울 날짜를 쓴다")
        void seoulDateAfterMidnight() {
            // 서울 2026-12-14 00:30 = UTC 2026-12-13 15:30
            Clock clock = Clock.fixed(OffsetDateTime.parse("2026-12-14T00:30:00+09:00").toInstant(),
                    ZoneId.of("Asia/Seoul"));
            PurchaseOrderService seoulService = new PurchaseOrderService(vendorRepository, purchaseOrderRepository,
                    warehouseClient, itemClient, stockClient, eventPublisher, clock);

            seoulService.getKpi();

            verify(purchaseOrderRepository).countByStatusAndExpectedDateBefore(
                    PurchaseOrderStatus.CONFIRMED, LocalDate.of(2026, 12, 14));
        }
    }
}