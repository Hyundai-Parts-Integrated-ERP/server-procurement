package org.allright.serverprocurement.purchaseorder.service;

import lombok.RequiredArgsConstructor;
import org.allright.serverprocurement.global.dto.PageResponse;
import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.global.exception.CommonErrorCode;
import org.allright.serverprocurement.global.exception.ErrorResponse;
import org.allright.serverprocurement.purchaseorder.client.ItemClient;
import org.allright.serverprocurement.purchaseorder.client.ItemInfo;
import org.allright.serverprocurement.purchaseorder.client.WarehouseClient;
import org.allright.serverprocurement.purchaseorder.client.WarehouseInfo;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrder;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderStatus;
import org.allright.serverprocurement.purchaseorder.dto.*;
import org.allright.serverprocurement.purchaseorder.exception.PurchaseOrderErrorCode;
import org.allright.serverprocurement.purchaseorder.repository.PurchaseOrderRepository;
import org.allright.serverprocurement.purchaseorder.repository.PurchaseOrderSpecs;
import org.allright.serverprocurement.vendor.domain.Vendor;
import org.allright.serverprocurement.vendor.exception.VendorErrorCode;
import org.allright.serverprocurement.vendor.repository.VendorRepository;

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
            return replay.get();
        }

        // 공급사 검증
        Vendor vendor = vendorRepository.findByCode(req.vendorCode())
                .orElseThrow(() -> new BusinessException(VendorErrorCode.VENDOR_NOT_FOUND));

        if (!vendor.isActive()) {
            throw new BusinessException(VendorErrorCode.INACTIVE_VENDOR);
        }

        // 창고 검증
        WarehouseInfo warehouse = warehouseClient.find(req.warehouseCode())
                .orElseThrow(() -> new BusinessException(PurchaseOrderErrorCode.WAREHOUSE_NOT_FOUND));

        if (!warehouse.active()) {
            throw new BusinessException(PurchaseOrderErrorCode.INACTIVE_WAREHOUSE);
        }
        if (!warehouse.isHq()) {
            throw new BusinessException(PurchaseOrderErrorCode.NOT_HQ_WAREHOUSE);
        }

        // SKU 검증
        List<String> skus = req.lines().stream()
                .map(CreatePurchaseOrderLineRequest::sku)
                .toList();

        if (new HashSet<>(skus).size() != skus.size()) {
            throw new BusinessException(PurchaseOrderErrorCode.DUPLICATE_SKU);
        }

        // Internal: server-item
        Map<String, ItemInfo> items = itemClient.lookup(skus);

        OffsetDateTime now = OffsetDateTime.now(clock);

        // PurchaseOrder을 먼저 DRAFT로 생성
        PurchaseOrder purchaseOrder = PurchaseOrder.draft(
                nextPoNumber(now), vendor, warehouse.code(),
                warehouse.name(), req.expectedDate(), req.memo(),
                employeeNumber, idempotencyKey, requestHash,
                now);

        // PurchaseOrderLine
        for (CreatePurchaseOrderLineRequest line : req.lines()) {
            ItemInfo item = items.get(line.sku());
            if (item == null || !item.active()) {
                throw new BusinessException(PurchaseOrderErrorCode.ITEM_NOT_USABLE);
            }

            purchaseOrder.addLine(item.sku(), item.name(),
                    item.unit(), item.unitPrice(), line.quantity(),
                    now);
        }

        // CONFIRMED 상태로 요청이 왔다면 바로 CONFIRMED 상태로 변경
        if (Boolean.TRUE.equals(req.confirm())) {
            purchaseOrder.confirm(employeeNumber, now);
        }

        PurchaseOrder saved = purchaseOrderRepository.saveAndFlush(purchaseOrder);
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
}
