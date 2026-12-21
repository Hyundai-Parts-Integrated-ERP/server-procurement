package org.allright.serverprocurement.purchaseorder.controller;

import lombok.RequiredArgsConstructor;
import org.allright.serverprocurement.purchaseorder.controller.docs.InternalPurchaseOrderControllerDocs;
import org.allright.serverprocurement.purchaseorder.dto.response.DashboardSummaryResponse;
import org.allright.serverprocurement.purchaseorder.dto.response.PurchaseOrderHistoryResponse;
import org.allright.serverprocurement.purchaseorder.service.InternalPurchaseOrderService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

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

    @Override
    @GetMapping("/histories")
    public List<PurchaseOrderHistoryResponse> getPurchaseOrderHistories(
            @RequestParam String performedBy
    ) {
        return internalPurchaseOrderService.getPurchaseOrderHistories(performedBy);
    }
}
