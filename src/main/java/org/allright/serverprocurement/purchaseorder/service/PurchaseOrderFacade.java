package org.allright.serverprocurement.purchaseorder.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.global.exception.CommonErrorCode;
import org.allright.serverprocurement.purchaseorder.dto.request.CreatePurchaseOrderRequest;
import org.allright.serverprocurement.purchaseorder.dto.response.PurchaseOrderResponse;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class PurchaseOrderFacade {

    private final PurchaseOrderService purchaseOrderService;

    public PurchaseOrderResponse createPurchaseOrder(
            String employeeNumber,
            String idempotencyKey,
            CreatePurchaseOrderRequest req
    ) {
        try {
            return purchaseOrderService.createPurchaseOrder(
                    employeeNumber, idempotencyKey, req);

        } catch (DataIntegrityViolationException e) {
            log.warn("구매 주문 생성 중 동시 요청 충돌 employeeNumber={} idempotencyKey={}",
                    employeeNumber, idempotencyKey);
            return purchaseOrderService.findReplay(idempotencyKey, req)
                    .orElseThrow(() -> new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION, e));
        }
    }
}
