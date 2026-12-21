package org.allright.serverprocurement.purchaseorder.controller;

import lombok.RequiredArgsConstructor;
import org.allright.serverprocurement.purchaseorder.controller.docs.InternalPurchaseOrderControllerDocs;
import org.allright.serverprocurement.purchaseorder.dto.DashboardSummaryResponse;
import org.allright.serverprocurement.purchaseorder.service.InternalPurchaseOrderService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/internal/purchase-orders")
public class InternalPurchaseOrderController implements InternalPurchaseOrderControllerDocs {

    private final InternalPurchaseOrderService internalPurchaseOrderService;

    @Override
    @GetMapping("/summary")
    public DashboardSummaryResponse getDashboard() {
        return internalPurchaseOrderService.getDashboard();
    }
}
