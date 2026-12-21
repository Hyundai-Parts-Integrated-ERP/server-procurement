package org.allright.serverprocurement.purchaseorder.controller;

import org.allright.serverprocurement.global.exception.GlobalExceptionHandler;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderStatus;
import org.allright.serverprocurement.purchaseorder.dto.DashboardSummaryResponse;
import org.allright.serverprocurement.purchaseorder.dto.DelayedPurchaseOrderResponse;
import org.allright.serverprocurement.purchaseorder.service.InternalPurchaseOrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class InternalPurchaseOrderControllerTest {

    @Mock
    InternalPurchaseOrderService internalPurchaseOrderService;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new InternalPurchaseOrderController(internalPurchaseOrderService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Nested
    @DisplayName("대시보드 요약")
    class Dashboard {

        @Test
        @DisplayName("200이고 명세의 필드 이름으로 응답한다")
        void ok() throws Exception {
            Map<PurchaseOrderStatus, Long> statusCounts = new EnumMap<>(PurchaseOrderStatus.class);
            statusCounts.put(PurchaseOrderStatus.DRAFT, 1L);
            statusCounts.put(PurchaseOrderStatus.CONFIRMED, 2L);
            when(internalPurchaseOrderService.getDashboard()).thenReturn(DashboardSummaryResponse.of(
                    2, 1, 1, 1, statusCounts,
                    List.of(new DelayedPurchaseOrderResponse("PO-2026-0119", "만도오토", LocalDate.of(2026, 12, 18), 2))));

            mockMvc.perform(get("/internal/purchase-orders/summary"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.inProgressCount").value(2))
                    .andExpect(jsonPath("$.arrivingWithin7DaysCount").value(1))
                    .andExpect(jsonPath("$.delayedCount").value(1))
                    .andExpect(jsonPath("$.draftCount").value(1))
                    .andExpect(jsonPath("$.statusCounts.CONFIRMED").value(2))
                    .andExpect(jsonPath("$.delayed[0].poNo").value("PO-2026-0119"))
                    .andExpect(jsonPath("$.delayed[0].expectedDate").value("2026-12-18"))
                    .andExpect(jsonPath("$.delayed[0].delayDays").value(2));
        }
    }
}