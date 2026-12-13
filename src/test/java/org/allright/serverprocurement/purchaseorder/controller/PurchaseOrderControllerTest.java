package org.allright.serverprocurement.purchaseorder.controller;

import org.allright.serverprocurement.global.auth.AuthHeaders;
import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.global.exception.GlobalExceptionHandler;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderStatus;
import org.allright.serverprocurement.purchaseorder.dto.CreatePurchaseOrderLineRequest;
import org.allright.serverprocurement.purchaseorder.dto.CreatePurchaseOrderRequest;
import org.allright.serverprocurement.purchaseorder.dto.PurchaseOrderResponse;
import org.allright.serverprocurement.purchaseorder.exception.PurchaseOrderErrorCode;
import org.allright.serverprocurement.purchaseorder.service.PurchaseOrderFacade;
import org.allright.serverprocurement.purchaseorder.service.PurchaseOrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class PurchaseOrderControllerTest {
    static final String URL = "/api/v1/procurement/purchase-orders";
    static final String KEY = "7c1d2c1e-5b8a-4f0e-9a3d-2f6b1c9e4d10";
    static final String BODY = """
            {
              "vendorCode": "V001",
              "warehouseCode": "WH-HQ-001",
              "expectedDate": "2026-12-20",
              "memo": "보충 발주",
              "confirm": false,
              "lines": [ { "sku": "ENG-OIL-5W30-1L", "quantity": 10 } ]
            }
            """;

    @Mock
    PurchaseOrderFacade facade;

    @Mock
    PurchaseOrderService purchaseOrderService;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new PurchaseOrderController(facade, purchaseOrderService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    MockHttpServletRequestBuilder create(String role, String body) {
        return post(URL)
                .contentType(MediaType.APPLICATION_JSON)
                .header(AuthHeaders.ROLE, role)
                .header(AuthHeaders.EMPLOYEE_NUMBER, "HQ002")
                .header("Idempotency-Key", KEY)
                .content(body);
    }

    @Nested
    @DisplayName("생성")
    class Create {
        @Test
        @DisplayName("본사 역할이면 201과 생성 결과를 돌려주고, 헤더 값을 퍼사드에 넘긴다")
        void created () throws Exception {
        when(facade.createPurchaseOrder(eq("HQ002"), eq(KEY), any())).thenReturn(PurchaseOrderResponse.builder()
                .poNumber("PO-2026-0001").status(PurchaseOrderStatus.DRAFT).lines(List.of()).build());

        mockMvc.perform(create("HQ_STAFF", BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.poNumber").value("PO-2026-0001"))
                .andExpect(jsonPath("$.status").value("DRAFT"));

        verify(facade).createPurchaseOrder("HQ002", KEY, new CreatePurchaseOrderRequest(
                "V001", "WH-HQ-001", LocalDate.of(2026, 12, 20), "보충 발주", false,
                List.of(new CreatePurchaseOrderLineRequest("ENG-OIL-5W30-1L", 10))));
        }

        @Test
        @DisplayName("지점 역할이면 403이고 퍼사드를 호출하지 않는다")
        void branchForbidden () throws Exception {
        mockMvc.perform(create("BRANCH_STAFF", BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        verifyNoInteractions(facade);
        }

        @Test
        @DisplayName("Idempotency-Key 헤더가 없으면 400")
        void missingIdempotencyKey () throws Exception {
        mockMvc.perform(post(URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .header(AuthHeaders.ROLE, "HQ_STAFF")
                        .header(AuthHeaders.EMPLOYEE_NUMBER, "HQ002")
                        .content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        verifyNoInteractions(facade);
        }

        @Test
        @DisplayName("Idempotency-Key가 100자를 넘으면 400 (DB 길이 초과로 409가 되는 것을 막음)")
        void tooLongIdempotencyKey () throws Exception {
        mockMvc.perform(create("HQ_STAFF", BODY).header("Idempotency-Key", "k".repeat(101)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        verifyNoInteractions(facade);
        }

        @Test
        @DisplayName("라인이 비어 있으면 400")
        void emptyLines () throws Exception {
        String body = """
                { "vendorCode": "V001", "warehouseCode": "WH-HQ-001", "lines": [] }
                """;

        mockMvc.perform(create("HQ_STAFF", body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("lines"));

        verifyNoInteractions(facade);
        }

        @Test
        @DisplayName("수량이 1 미만이면 400이고 해당 라인 위치를 알려준다")
        void nonPositiveQuantity () throws Exception {
        String body = """
                { "vendorCode": "V001", "warehouseCode": "WH-HQ-001",
                  "lines": [ { "sku": "ENG-OIL-5W30-1L", "quantity": 0 } ] }
                """;

        mockMvc.perform(create("HQ_STAFF", body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("lines[0].quantity"));

        verifyNoInteractions(facade);
        }

        @Test
        @DisplayName("같은 키에 다른 본문이면 409 IDEMPOTENCY_KEY_REUSED")
        void reusedKey () throws Exception {
        when(facade.createPurchaseOrder(any(), any(), any()))
                .thenThrow(new BusinessException(PurchaseOrderErrorCode.IDEMPOTENCY_KEY_REUSED));

        mockMvc.perform(create("HQ_STAFF", BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
        }
    }

    @Nested
    @DisplayName("상세 조회")
    class Detail {
        @Test
        @DisplayName("상세 조회: 본사 역할이면 200과 PO를 돌려준다")
        void detail_ok() throws Exception {
            when(purchaseOrderService.getPurchaseOrder("PO-2026-0001")).thenReturn(PurchaseOrderResponse.builder()
                    .poNumber("PO-2026-0001").status(PurchaseOrderStatus.CONFIRMED).lines(List.of()).build());

            mockMvc.perform(get(URL + "/PO-2026-0001").header(AuthHeaders.ROLE, "HQ_MANAGER"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.poNumber").value("PO-2026-0001"))
                    .andExpect(jsonPath("$.status").value("CONFIRMED"));
        }

        @Test
        @DisplayName("상세 조회: 지점 역할이면 403이고 서비스를 호출하지 않는다")
        void detail_branchForbidden() throws Exception {
            mockMvc.perform(get(URL + "/PO-2026-0001").header(AuthHeaders.ROLE, "BRANCH_MANAGER"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));

            verifyNoInteractions(purchaseOrderService);
        }

        @Test
        @DisplayName("상세 조회: 역할 헤더가 없으면 400")
        void detail_missingRole() throws Exception {
            mockMvc.perform(get(URL + "/PO-2026-0001"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

            verifyNoInteractions(purchaseOrderService);
        }

        @Test
        @DisplayName("상세 조회: 없는 PO면 404 PURCHASE_ORDER_NOT_FOUND")
        void detail_notFound() throws Exception {
            when(purchaseOrderService.getPurchaseOrder("PO-2026-9999"))
                    .thenThrow(new BusinessException(PurchaseOrderErrorCode.PURCHASE_ORDER_NOT_FOUND));

            mockMvc.perform(get(URL + "/PO-2026-9999").header(AuthHeaders.ROLE, "HQ_STAFF"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("PURCHASE_ORDER_NOT_FOUND"));
        }
    }
}