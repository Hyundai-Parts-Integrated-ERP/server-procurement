package org.allright.serverprocurement.purchaseorder.service;

import lombok.RequiredArgsConstructor;
import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.global.exception.CommonErrorCode;
import org.allright.serverprocurement.purchaseorder.dto.CreatePurchaseOrderRequest;
import org.allright.serverprocurement.purchaseorder.dto.PurchaseOrderResponse;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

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
            return purchaseOrderService.findReplay(idempotencyKey, req)
                    .orElseThrow(() -> new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION, e));
        }
    }
}
