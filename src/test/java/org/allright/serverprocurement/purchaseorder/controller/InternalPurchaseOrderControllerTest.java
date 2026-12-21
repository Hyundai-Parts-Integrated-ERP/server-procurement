package org.allright.serverprocurement.purchaseorder.controller;

import org.allright.serverprocurement.global.exception.GlobalExceptionHandler;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderAction;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderStatus;
import org.allright.serverprocurement.purchaseorder.dto.response.DashboardSummaryResponse;
import org.allright.serverprocurement.purchaseorder.dto.response.DelayedPurchaseOrderResponse;
import org.allright.serverprocurement.purchaseorder.dto.response.PurchaseOrderActivityResponse;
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
import java.time.OffsetDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.verifyNoInteractions;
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

    @Nested
    @DisplayName("사용자별 활동")
    class Activities {

        static final String ACTIVITIES_URL = "/internal/purchase-orders/activities";

        @Test
        @DisplayName("200이고 명세의 필드 이름으로 응답한다")
        void ok() throws Exception {
            when(internalPurchaseOrderService.getPurchaseOrderActivities("HQ001")).thenReturn(List.of(
                    new PurchaseOrderActivityResponse("PO", "PO-2026-0012", PurchaseOrderAction.CONFIRMED,
                            OffsetDateTime.parse("2026-12-21T14:30:00+09:00"))));

            mockMvc.perform(get(ACTIVITIES_URL).param("employeeNumber", "HQ001"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].orderType").value("PO"))
                    .andExpect(jsonPath("$[0].orderNumber").value("PO-2026-0012"))
                    .andExpect(jsonPath("$[0].action").value("CONFIRMED"))
                    .andExpect(jsonPath("$[0].occurredAt").exists());
        }

        @Test
        @DisplayName("활동이 없으면 200이고 빈 배열로 응답한다")
        void empty() throws Exception {
            when(internalPurchaseOrderService.getPurchaseOrderActivities("HQ999")).thenReturn(List.of());

            mockMvc.perform(get(ACTIVITIES_URL).param("employeeNumber", "HQ999"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$").isArray())
                    .andExpect(jsonPath("$").isEmpty());
        }

        @Test
        @DisplayName("employeeNumber가 없으면 400")
        void missingEmployeeNumber() throws Exception {
            mockMvc.perform(get(ACTIVITIES_URL))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

            verifyNoInteractions(internalPurchaseOrderService);
        }
    }
}
