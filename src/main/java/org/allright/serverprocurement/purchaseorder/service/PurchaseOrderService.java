package org.allright.serverprocurement.purchaseorder.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.allright.serverprocurement.global.dto.PageResponse;
import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.global.exception.CommonErrorCode;
import org.allright.serverprocurement.global.exception.ErrorResponse;
import org.allright.serverprocurement.purchaseorder.client.*;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrder;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderLine;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderStatus;
import org.allright.serverprocurement.purchaseorder.dto.request.*;
import org.allright.serverprocurement.purchaseorder.dto.response.PurchaseOrderKpiResponse;
import org.allright.serverprocurement.purchaseorder.dto.response.PurchaseOrderResponse;
import org.allright.serverprocurement.purchaseorder.dto.PurchaseOrderSearchCriteria;
import org.allright.serverprocurement.purchaseorder.dto.response.PurchaseOrderSummaryResponse;
import org.allright.serverprocurement.purchaseorder.event.PurchaseOrderConfirmedEvent;
import org.allright.serverprocurement.purchaseorder.event.PurchaseOrderReceivedEvent;
import org.allright.serverprocurement.purchaseorder.exception.PurchaseOrderErrorCode;
import org.allright.serverprocurement.purchaseorder.repository.PurchaseOrderRepository;
import org.allright.serverprocurement.purchaseorder.repository.PurchaseOrderSpecs;
import org.allright.serverprocurement.vendor.domain.Vendor;
import org.allright.serverprocurement.vendor.exception.VendorErrorCode;
import org.allright.serverprocurement.vendor.repository.VendorRepository;

import org.slf4j.MDC;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class PurchaseOrderService {

    private static final Set<String> SORTABLE_FIELDS =
            Set.of("createdAt", "expectedDate", "totalAmount", "poNumber");
    private static final int DEFAULT_PERIOD_DAYS = 90;
    private static final int MAX_PERIOD_DAYS = 365;
    private static final List<PurchaseOrderStatus> DEFAULT_STATUSES =
            List.of(PurchaseOrderStatus.DRAFT, PurchaseOrderStatus.CONFIRMED, PurchaseOrderStatus.RECEIVED);

    private final VendorRepository vendorRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;

    private final WarehouseClient warehouseClient;
    private final ItemClient itemClient;
    private final StockClient stockClient;

    // Spring이 제공하는 이벤트 발행 클래스
    private final ApplicationEventPublisher eventPublisher;

    private final Clock clock;

    @Transactional
    public PurchaseOrderResponse createPurchaseOrder(
            String employeeNumber,
            String idempotencyKey,
            CreatePurchaseOrderRequest req
    ) {
        // Idempotency, RequestHash 검증
        String requestHash = req.sha256();

        // 동시성 제어: 이미 처리한 요청이면 이전 결과 바로 반환
        Optional<PurchaseOrderResponse> replay = replayIfProcessed(
                idempotencyKey, requestHash);
        if (replay.isPresent()) {
            log.info("구매 주문 생성 재요청 employeeNumber={} idempotencyKey={} poNumber={}",
                    employeeNumber, idempotencyKey, replay.get().poNumber());
            return replay.get();
        }

        // 공급사, 창고, SKU 검증 (Internal 포함)
        Vendor vendor = requireActiveVendor(req.vendorCode());
        WarehouseInfo warehouse = requireHqWarehouse(req.warehouseCode());
        Map<String, ItemInfo> items = lookupItems(req.lines());

        OffsetDateTime now = OffsetDateTime.now(clock);

        // PurchaseOrder을 먼저 DRAFT로 생성
        PurchaseOrder purchaseOrder = PurchaseOrder.draft(
                nextPoNumber(now), vendor, warehouse.code(),
                warehouse.name(), req.expectedDate(), req.memo(),
                employeeNumber, idempotencyKey, requestHash,
                now);

        // PurchaseOrderLine
        addLines(purchaseOrder, req.lines(), items, now);

        // CONFIRMED 상태로 요청이 왔다면 바로 CONFIRMED 상태로 변경
        if (Boolean.TRUE.equals(req.confirm())) {
            purchaseOrder.confirm(employeeNumber, now);
        }

        PurchaseOrder saved = purchaseOrderRepository.saveAndFlush(purchaseOrder);

        // 알림
        if (saved.getStatus() == PurchaseOrderStatus.CONFIRMED) {
            publishConfirmed(saved, employeeNumber);
        }

        log.info("구매 주문 생성 성공 employeeNumber={} poNumber={} status={} lineCount={} totalQuantity={} version={}",
                employeeNumber, saved.getPoNumber(), saved.getStatus(),
                saved.getLineCount(), saved.getTotalQuantity(), saved.getVersion());
        return PurchaseOrderResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public Optional<PurchaseOrderResponse> findReplay(
            String idempotencyKey,
            CreatePurchaseOrderRequest req
    ) {
        return replayIfProcessed(idempotencyKey, req.sha256());
    }

    @Transactional(readOnly = true)
    public PurchaseOrderResponse getPurchaseOrder(String poNumber) {
        PurchaseOrder purchaseOrder = purchaseOrderRepository.findByPoNumber(poNumber)
                .orElseThrow(() -> new BusinessException(PurchaseOrderErrorCode.PURCHASE_ORDER_NOT_FOUND));

        return PurchaseOrderResponse.from(purchaseOrder);
    }

    private Optional<PurchaseOrderResponse> replayIfProcessed(
            String idempotencyKey,
            String requestHash
    ) {
        return purchaseOrderRepository.findByIdempotencyKey(idempotencyKey)
                .map(found -> {
                    if (!found.hasSameRequest(requestHash)) {
                        throw new BusinessException(PurchaseOrderErrorCode.IDEMPOTENCY_KEY_REUSED);
                    }

                    return PurchaseOrderResponse.from(found);
                });
    }

    @Transactional(readOnly = true)
    public PageResponse<PurchaseOrderSummaryResponse> getPurchaseOrders(
            PurchaseOrderSearchRequest searchRequest,
            Pageable pageable
    ) {
        validateSort(pageable.getSort());

        // 정렬 값이 같은 행의 순서를 id로 고정한다.
        // id는 허용 필드가 아니므로 클라이언트 정렬과 겹치지 않는다.
        Pageable stablePageable = PageRequest.of(
                pageable.getPageNumber(),
                pageable.getPageSize(),
                pageable.getSort().and(Sort.by("id"))
        );

        Page<PurchaseOrderSummaryResponse> purchaseOrders = purchaseOrderRepository
                .findAll(PurchaseOrderSpecs.search(toCriteria(searchRequest)), stablePageable)
                .map(PurchaseOrderSummaryResponse::from);

        return PageResponse.from(purchaseOrders);
    }

    @Transactional
    public PurchaseOrderResponse modifyDraftPurchaseOrder(
            String employeeNumber,
            String poNumber,
            UpdatePurchaseOrderRequest req
    ) {
        PurchaseOrder purchaseOrder = purchaseOrderRepository.findByPoNumber(poNumber)
                .orElseThrow(() -> new BusinessException(PurchaseOrderErrorCode.PURCHASE_ORDER_NOT_FOUND));

        purchaseOrder.requireDraft();
        if (!Objects.equals(purchaseOrder.getVersion(), req.version())) {
            throw new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION);
        }

        // 공급사, 창고, SKU 검증 (Internal 포함)
        Vendor vendor = requireActiveVendor(req.vendorCode());
        WarehouseInfo warehouse = requireHqWarehouse(req.warehouseCode());
        Map<String, ItemInfo> items = lookupItems(req.lines());

        OffsetDateTime now = OffsetDateTime.now(clock);

        purchaseOrder.update(vendor, warehouse.code(), warehouse.name(),
                req.expectedDate(), req.memo(), employeeNumber, now);

        purchaseOrder.clearLines(now);
        purchaseOrderRepository.flush();    // 기존 라인 삭제를 먼저 확정 (unique 제약 대비)
        addLines(purchaseOrder, req.lines(), items, now);

        purchaseOrderRepository.flush();
        log.info("구매 주문 수정 성공 employeeNumber={} poNumber={} lineCount={} version={}",
                employeeNumber, poNumber, purchaseOrder.getLineCount(), purchaseOrder.getVersion());

        return PurchaseOrderResponse.from(purchaseOrder);
    }

    @Transactional
    public PurchaseOrderResponse confirmDraftPurchaseOrder(
            String employeeNumber, String poNumber, Long version
    ) {
        PurchaseOrder purchaseOrder = purchaseOrderRepository.findByPoNumber(poNumber)
                .orElseThrow(() -> new BusinessException(PurchaseOrderErrorCode.PURCHASE_ORDER_NOT_FOUND));

        purchaseOrder.requireDraft();
        if (!Objects.equals(purchaseOrder.getVersion(), version)) {
            throw new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION);
        }

        requireActiveVendor(purchaseOrder.getVendorCode());
        requireHqWarehouse(purchaseOrder.getWarehouseCode());
        requireActiveItems(purchaseOrder.getLines());

        OffsetDateTime now = OffsetDateTime.now(clock);
        purchaseOrder.confirm(employeeNumber, now);

        purchaseOrderRepository.flush();
        log.info("구매 주문 확정 성공 employeeNumber={} poNumber={} lineCount={} version={}",
                employeeNumber, poNumber, purchaseOrder.getLineCount(), purchaseOrder.getVersion());

        // 알림
        publishConfirmed(purchaseOrder, employeeNumber);

        return PurchaseOrderResponse.from(purchaseOrder);
    }

    @Transactional
    public PurchaseOrderResponse cancelPurchaseOrder(
            String employeeNumber,
            String poNumber,
            CancelPurchaseOrderRequest req
    ) {
        PurchaseOrder purchaseOrder = purchaseOrderRepository.findByPoNumber(poNumber)
                .orElseThrow(() -> new BusinessException(PurchaseOrderErrorCode.PURCHASE_ORDER_NOT_FOUND));

        purchaseOrder.requireCancelable();
        if (!Objects.equals(purchaseOrder.getVersion(), req.version())) {
            throw new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION);
        }

        OffsetDateTime now = OffsetDateTime.now(clock);
        purchaseOrder.cancel(employeeNumber, req.reason(), now);

        purchaseOrderRepository.flush();
        log.info("구매 주문 취소 성공 employeeNumber={} poNumber={} lineCount={} version={}",
                employeeNumber, poNumber, purchaseOrder.getLineCount(), purchaseOrder.getVersion());

        return PurchaseOrderResponse.from(purchaseOrder);
    }

    @Transactional
    public PurchaseOrderResponse receivePurchaseOrder(
            String employeeNumber,
            String poNumber,
            ReceivePurchaseOrderRequest req
    ) {
        PurchaseOrder purchaseOrder = purchaseOrderRepository.findByPoNumber(poNumber)
                .orElseThrow(() -> new BusinessException(PurchaseOrderErrorCode.PURCHASE_ORDER_NOT_FOUND));

        purchaseOrder.requireReceivable();
        if (!Objects.equals(purchaseOrder.getVersion(), req.version())) {
            throw new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION);
        }

        // 도착한 날 판별
        if (req.receivedDate().isAfter(LocalDate.now(clock))) {
            throw validationError("receivedDate", "입고 일자는 오늘 이후일 수 없습니다.");
        }

        OffsetDateTime now = OffsetDateTime.now(clock);
        purchaseOrder.receive(employeeNumber, req.receivedDate(),
                req.memo(), toQuantitiesByLineNo(req.lines()), now);

        purchaseOrderRepository.flush();

        stockClient.increaseForReceipt(purchaseOrder, employeeNumber);

        log.info("구매 주문 입고 성공 employeeNumber={} poNumber={} lineCount={} totalQuantity={} version={}",
                employeeNumber, poNumber, purchaseOrder.getLineCount(), purchaseOrder.getTotalQuantity(),
                purchaseOrder.getVersion());

        // 알림
        publishReceived(purchaseOrder, employeeNumber);

        return PurchaseOrderResponse.from(purchaseOrder);
    }

    @Transactional(readOnly = true)
    public PurchaseOrderKpiResponse getKpi() {
        LocalDate today = LocalDate.now(clock);

        return PurchaseOrderKpiResponse.of(
                purchaseOrderRepository.countByStatusNot(PurchaseOrderStatus.CANCELED),
                purchaseOrderRepository.countByStatus(PurchaseOrderStatus.DRAFT),
                purchaseOrderRepository.countByStatus(PurchaseOrderStatus.CONFIRMED),
                purchaseOrderRepository.countByStatusAndExpectedDateBefore(PurchaseOrderStatus.CONFIRMED, today)
        );
    }

    private String nextPoNumber(OffsetDateTime now) {
        String prefix = "PO-" + now.getYear() + "-";
        int next = purchaseOrderRepository
                .findTopByPoNumberStartingWithOrderByPoNumberDesc(prefix)
                .map(po -> Integer.parseInt(po.getPoNumber().substring(prefix.length())) + 1)
                .orElse(1);

        return prefix + String.format("%04d", next);
    }

    // 기간: 생략하면 to는 오늘, from은 to의 90일 전이다.
    // 양 끝 날짜 포함 최대 365일이다.
    // 날짜는 서울 자정 기준 [from 00:00, to 다음 날 00:00)으로 바꾼다.
    public PurchaseOrderSearchCriteria toCriteria(PurchaseOrderSearchRequest req) {
        LocalDate today = LocalDate.now(clock);
        LocalDate to = req.to() != null ? req.to() : today;
        LocalDate from = req.from() != null ? req.from() : to.minusDays(DEFAULT_PERIOD_DAYS);
        List<PurchaseOrderStatus> statuses = req.statuses() == null || req.statuses().isEmpty()
                ? DEFAULT_STATUSES
                : req.statuses();

        if (from.isAfter(to)) {
            throw validationError("from", "to보다 늦을 수 없습니다.");
        }
        if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_PERIOD_DAYS) {
            throw validationError("from", "조회 기간은 최대 " + MAX_PERIOD_DAYS + "일입니다.");
        }

        ZoneId zone = clock.getZone();
        return new PurchaseOrderSearchCriteria(
                req.keyword(),
                statuses,
                req.vendorCode(),
                from.atStartOfDay(zone).toOffsetDateTime(),
                to.plusDays(1).atStartOfDay(zone).toOffsetDateTime()
        );
    }

    private void validateSort(Sort sort) {
        for (Sort.Order order : sort) {
            if (!SORTABLE_FIELDS.contains(order.getProperty())) {
                throw validationError("sort", "정렬할 수 없는 항목입니다: " + order.getProperty());
            }
        }
    }

    private static BusinessException validationError(String field, String reason) {
        return new BusinessException(CommonErrorCode.VALIDATION_ERROR,
                List.of(new ErrorResponse.FieldViolation(field, reason)));
    }

    private Vendor requireActiveVendor(String vendorCode) {
        Vendor vendor = vendorRepository.findByCode(vendorCode)
                .orElseThrow(() -> new BusinessException(VendorErrorCode.VENDOR_NOT_FOUND));

        if (!vendor.isActive()) {
            throw new BusinessException(VendorErrorCode.INACTIVE_VENDOR);
        }

        return vendor;
    }

    private WarehouseInfo requireHqWarehouse(String warehouseCode) {
        WarehouseInfo warehouse = warehouseClient.find(warehouseCode)
                .orElseThrow(() -> new BusinessException(PurchaseOrderErrorCode.WAREHOUSE_NOT_FOUND));

        if (!warehouse.active()) {
            throw new BusinessException(PurchaseOrderErrorCode.INACTIVE_WAREHOUSE);
        }
        if (!warehouse.isHq()) {
            throw new BusinessException(PurchaseOrderErrorCode.NOT_HQ_WAREHOUSE);
        }

        return warehouse;
    }

    private void requireActiveItems(List<PurchaseOrderLine> lines) {
        List<String> skus = lines.stream()
                .map(PurchaseOrderLine::getSku)
                .toList();

        Map<String, ItemInfo> items = itemClient.lookup(skus);

        List<ErrorResponse.FieldViolation> priceChanges = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            PurchaseOrderLine line = lines.get(i);
            ItemInfo item = items.get(line.getSku());

            if (item == null) {
                throw new BusinessException(PurchaseOrderErrorCode.ITEM_NOT_FOUND);
            }
            if (!item.active()) {
                throw new BusinessException(PurchaseOrderErrorCode.INACTIVE_ITEM);
            }
            if (item.unitPrice() != line.getUnitPrice()) {
                priceChanges.add(new ErrorResponse.FieldViolation(
                        "lines[%d].unitPrice".formatted(i),
                        "%s 단가가 %,d원에서 %,d원으로 변경되었습니다."
                                .formatted(line.getSku(), line.getUnitPrice(), item.unitPrice())));
            }
        }

        if (!priceChanges.isEmpty()) {
            throw new BusinessException(PurchaseOrderErrorCode.PRICE_CHANGED, priceChanges);
        }
    }

    private Map<String, ItemInfo> lookupItems(List<CreatePurchaseOrderLineRequest> lines) {
        List<String> skus = lines.stream()
                .map(CreatePurchaseOrderLineRequest::sku)
                .toList();

        if (new HashSet<>(skus).size() != skus.size()) {
            throw new BusinessException(PurchaseOrderErrorCode.DUPLICATE_SKU);
        }

        return itemClient.lookup(skus);
    }

    private static void addLines(
            PurchaseOrder purchaseOrder,
            List<CreatePurchaseOrderLineRequest> lines,
            Map<String, ItemInfo> items,
            OffsetDateTime now
    ) {
        for (CreatePurchaseOrderLineRequest line : lines) {
            ItemInfo item = items.get(line.sku());
            if (item == null) {
                throw new BusinessException(PurchaseOrderErrorCode.ITEM_NOT_FOUND);
            }
            if (!item.active()) {
                throw new BusinessException(PurchaseOrderErrorCode.INACTIVE_ITEM);
            }

            purchaseOrder.addLine(item.sku(), item.name(),
                    item.unit(), item.unitPrice(), line.quantity(), now);
        }
    }

    // 입고: 화면에서 받은 라인별 입고 수량 목록 중 같은 번호가 두 번 들어온 게 있는지 확인한다.
    private static Map<Integer, Integer> toQuantitiesByLineNo(
            List<ReceivePurchaseOrderLineRequest> lines
    ) {
        Map<Integer, Integer> quantities = new HashMap<>();
        for (ReceivePurchaseOrderLineRequest line : lines) {
            // 처음 보는 라인 번호면 null을 돌려주고, 아니라면 넣은 수량을 돌려준다.
            // null이 아니면 중복이라는 의미이므로 예외를 던진다.
            if (quantities.put(line.lineNo(), line.quantity()) != null) {
                throw new BusinessException(PurchaseOrderErrorCode.PARTIAL_RECEIPT_NOT_SUPPORTED);
            }
        }

        return quantities;
    }

    // Confirmed 알림
    private void publishConfirmed(PurchaseOrder purchaseOrder, String employeeNumber) {
        // publishEvent(): 타입에 맞는 구독자를 확인하고 어노테이션에 따라 실행한다.
        // 특징으로는 반환 값이 없다는 점이다. 구독자가 없어도 오류가 나지 않는 구조이다.
        eventPublisher.publishEvent(new PurchaseOrderConfirmedEvent(
                purchaseOrder.getPoNumber(), purchaseOrder.getVendorName(), purchaseOrder.getExpectedDate(),
                employeeNumber, currentTraceId()));
    }

    // Received 알림
    private void publishReceived(PurchaseOrder purchaseOrder, String employeeNumber) {
        // 재고 증가가 실패하면 예외가 나오므로 여기까지 오지 않는다.
        // 발행 후 커밋에 실패해도 AFTER_COMMIT이 있으므로 알림이 나가지 않는다.
        eventPublisher.publishEvent(new PurchaseOrderReceivedEvent(
                purchaseOrder.getPoNumber(), purchaseOrder.getVendorName(), purchaseOrder.getWarehouseName(),
                purchaseOrder.getTotalQuantity(), employeeNumber, currentTraceId()));
    }

    // 요청 하나를 추적하기 위한 traceId를 구하는 메서드
    // 이미 있는 ID를 꺼내고, 없으면 새로 만든다.
    // 요청 하나가 procurement -> notification -> user로 이어질 때 ID를 함께 보내면, 문제가 생겼을 때 그 ID로 관련 로그를 찾는 방식
    private static String currentTraceId() {
        String traceId = MDC.get("traceId");
        return traceId == null || traceId.isBlank() ? UUID.randomUUID().toString() : traceId;
    }
}
