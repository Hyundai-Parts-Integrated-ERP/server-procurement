package org.allright.serverprocurement.purchaseorder.controller;

import lombok.RequiredArgsConstructor;
import org.allright.serverprocurement.global.auth.AuthHeaders;
import org.allright.serverprocurement.global.auth.ProcurementPermission;
import org.allright.serverprocurement.global.dto.PageResponse;
import org.allright.serverprocurement.purchaseorder.controller.docs.PurchaseOrderControllerDocs;
import org.allright.serverprocurement.purchaseorder.dto.request.*;
import org.allright.serverprocurement.purchaseorder.dto.response.PurchaseOrderKpiResponse;
import org.allright.serverprocurement.purchaseorder.dto.response.PurchaseOrderResponse;
import org.allright.serverprocurement.purchaseorder.dto.response.PurchaseOrderSummaryResponse;
import org.allright.serverprocurement.purchaseorder.service.PurchaseOrderFacade;
import org.allright.serverprocurement.purchaseorder.service.PurchaseOrderService;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/procurement/purchase-orders")
public class PurchaseOrderController implements PurchaseOrderControllerDocs {

    private final PurchaseOrderFacade purchaseOrderFacade;
    private final PurchaseOrderService purchaseOrderService;

    @Override
    @PostMapping
    public ResponseEntity<PurchaseOrderResponse> createPurchaseOrder(
            @RequestHeader(AuthHeaders.ROLE) String role,
            @RequestHeader(AuthHeaders.EMPLOYEE_NUMBER) String employeeNumber,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestBody CreatePurchaseOrderRequest req
    ) {
        ProcurementPermission.requireHq(role);
        PurchaseOrderResponse response = purchaseOrderFacade.createPurchaseOrder(
                employeeNumber, idempotencyKey, req);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Override
    @GetMapping("/{poNumber}")
    public PurchaseOrderResponse getPurchaseOrder(
            @RequestHeader(AuthHeaders.ROLE) String role,
            @PathVariable String poNumber
    ) {
        ProcurementPermission.requireHq(role);
        return purchaseOrderService.getPurchaseOrder(poNumber);
    }

    @Override
    @GetMapping
    public PageResponse<PurchaseOrderSummaryResponse> getPurchaseOrders(
            @RequestHeader(AuthHeaders.ROLE) String role,
            @ModelAttribute PurchaseOrderSearchRequest searchRequest,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        ProcurementPermission.requireHq(role);
        return purchaseOrderService.getPurchaseOrders(searchRequest, pageable);
    }

    // PUT은 애초에 멱등이라 idempotencyKey가 불필요하다.
    @Override
    @PutMapping("/{poNumber}")
    public PurchaseOrderResponse modifyDraftPurchaseOrder(
            @RequestHeader(AuthHeaders.ROLE) String role,
            @RequestHeader(AuthHeaders.EMPLOYEE_NUMBER) String employeeNumber,
            @PathVariable String poNumber,
            @RequestBody UpdatePurchaseOrderRequest req
    ) {
        ProcurementPermission.requireHq(role);
        return purchaseOrderService.modifyDraftPurchaseOrder(
                employeeNumber, poNumber, req);
    }

    @Override
    @PostMapping("/{poNumber}/confirm")
    public PurchaseOrderResponse confirmDraftPurchaseOrder(
            @RequestHeader(AuthHeaders.ROLE) String role,
            @RequestHeader(AuthHeaders.EMPLOYEE_NUMBER) String employeeNumber,
            @PathVariable String poNumber,
            @RequestBody PurchaseOrderVersionRequest req
    ) {
        ProcurementPermission.requireHq(role);
        return purchaseOrderService.confirmDraftPurchaseOrder(
                employeeNumber, poNumber, req.version());
    }

    @Override
    @PostMapping("/{poNumber}/cancel")
    public PurchaseOrderResponse cancelPurchaseOrder(
            @RequestHeader(AuthHeaders.ROLE) String role,
            @RequestHeader(AuthHeaders.EMPLOYEE_NUMBER) String employeeNumber,
            @PathVariable String poNumber,
            @RequestBody CancelPurchaseOrderRequest req
    ) {
        ProcurementPermission.requireHqManager(role);
        return purchaseOrderService.cancelPurchaseOrder(
                employeeNumber, poNumber, req);
    }

    @Override
    @PostMapping("/{poNumber}/receive")
    public PurchaseOrderResponse receivePurchaseOrder(
            @RequestHeader(AuthHeaders.ROLE) String role,
            @RequestHeader(AuthHeaders.EMPLOYEE_NUMBER) String employeeNumber,
            @PathVariable String poNumber,
            @RequestBody ReceivePurchaseOrderRequest req
    ) {
        ProcurementPermission.requireHq(role);
        return purchaseOrderService.receivePurchaseOrder(
                employeeNumber, poNumber, req);
    }

    @Override
    @GetMapping("/summary")
    public PurchaseOrderKpiResponse getKpi(
            @RequestHeader(AuthHeaders.ROLE) String role
    ) {
        ProcurementPermission.requireHq(role);
        return purchaseOrderService.getKpi();
    }
}
