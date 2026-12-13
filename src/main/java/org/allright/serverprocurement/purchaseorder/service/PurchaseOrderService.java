package org.allright.serverprocurement.purchaseorder.service;

import lombok.RequiredArgsConstructor;
import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.purchaseorder.client.ItemClient;
import org.allright.serverprocurement.purchaseorder.client.ItemInfo;
import org.allright.serverprocurement.purchaseorder.client.WarehouseClient;
import org.allright.serverprocurement.purchaseorder.client.WarehouseInfo;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrder;
import org.allright.serverprocurement.purchaseorder.dto.CreatePurchaseOrderLineRequest;
import org.allright.serverprocurement.purchaseorder.dto.CreatePurchaseOrderRequest;
import org.allright.serverprocurement.purchaseorder.dto.PurchaseOrderResponse;
import org.allright.serverprocurement.purchaseorder.exception.PurchaseOrderErrorCode;
import org.allright.serverprocurement.purchaseorder.repository.PurchaseOrderRepository;
import org.allright.serverprocurement.vendor.domain.Vendor;
import org.allright.serverprocurement.vendor.exception.VendorErrorCode;
import org.allright.serverprocurement.vendor.repository.VendorRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class PurchaseOrderService {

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

    private String nextPoNumber(OffsetDateTime now) {
        String prefix = "PO-" + now.getYear() + "-";
        int next = purchaseOrderRepository
                .findTopByPoNumberStartingWithOrderByPoNumberDesc(prefix)
                .map(po -> Integer.parseInt(po.getPoNumber().substring(prefix.length())) + 1)
                .orElse(1);

        return prefix + String.format("%04d", next);
    }
}
