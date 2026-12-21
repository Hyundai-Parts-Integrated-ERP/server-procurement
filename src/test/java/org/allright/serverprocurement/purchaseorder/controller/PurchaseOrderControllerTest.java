package org.allright.serverprocurement.purchaseorder.controller;

import org.allright.serverprocurement.global.auth.AuthHeaders;
import org.allright.serverprocurement.global.dto.PageResponse;
import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.global.exception.CommonErrorCode;
import org.allright.serverprocurement.global.exception.GlobalExceptionHandler;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderStatus;
import org.allright.serverprocurement.purchaseorder.dto.request.*;
import org.allright.serverprocurement.purchaseorder.dto.response.PurchaseOrderKpiResponse;
import org.allright.serverprocurement.purchaseorder.dto.response.PurchaseOrderResponse;
import org.allright.serverprocurement.purchaseorder.exception.PurchaseOrderErrorCode;
import org.allright.serverprocurement.purchaseorder.service.PurchaseOrderFacade;
import org.allright.serverprocurement.purchaseorder.service.PurchaseOrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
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

    static final String UPDATE_BODY = """
        {
          "vendorCode": "V001",
          "warehouseCode": "WH-HQ-001",
          "expectedDate": "2026-12-31",
          "memo": "수정 메모",
          "version": 3,
          "lines": [ { "sku": "OIL-FLT-001", "quantity": 5 } ]
        }
        """;

    MockHttpServletRequestBuilder modify(String role, String body) {
        return put(URL + "/PO-2026-0005")
                .contentType(MediaType.APPLICATION_JSON)
                .header(AuthHeaders.ROLE, role)
                .header(AuthHeaders.EMPLOYEE_NUMBER, "HQ002")
                .content(body);
    }

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new PurchaseOrderController(facade, purchaseOrderService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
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

    @Nested
    @DisplayName("PO 목록 조회")
    class Summary {
        @Test
        @DisplayName("목록: 조건이 없으면 0페이지 · 20개 · 최신순으로 서비스에 넘긴다")
        void list_defaults() throws Exception {
            when(purchaseOrderService.getPurchaseOrders(any(), any()))
                    .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

            mockMvc.perform(get(URL).header(AuthHeaders.ROLE, "HQ_STAFF"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.size").value(20));

            verify(purchaseOrderService).getPurchaseOrders(
                    new PurchaseOrderSearchRequest(null, null, null, null, null),
                    PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt")));
        }

        @Test
        @DisplayName("목록: 검색 조건과 페이지 · 정렬을 바인딩한다")
        void list_bindsParams() throws Exception {
            when(purchaseOrderService.getPurchaseOrders(any(), any()))
                    .thenReturn(new PageResponse<>(List.of(), 1, 50, 0, 0));

            mockMvc.perform(get(URL).header(AuthHeaders.ROLE, "HQ_STAFF")
                            .param("keyword", "0003")
                            .param("statuses", "DRAFT", "CONFIRMED")
                            .param("vendorCode", "V001")
                            .param("from", "2026-12-01")
                            .param("to", "2026-12-10")
                            .param("page", "1")
                            .param("size", "50")
                            .param("sort", "totalAmount,desc"))
                    .andExpect(status().isOk());

            verify(purchaseOrderService).getPurchaseOrders(
                    new PurchaseOrderSearchRequest("0003",
                            List.of(PurchaseOrderStatus.DRAFT, PurchaseOrderStatus.CONFIRMED), "V001",
                            LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 10)),
                    PageRequest.of(1, 50, Sort.by(Sort.Direction.DESC, "totalAmount")));
        }

        @Test
        @DisplayName("목록: 상태를 쉼표로 이어 보내도 여러 개로 받는다")
        void list_commaStatuses() throws Exception {
            when(purchaseOrderService.getPurchaseOrders(any(), any()))
                    .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

            mockMvc.perform(get(URL).header(AuthHeaders.ROLE, "HQ_STAFF").param("statuses", "DRAFT,CONFIRMED"))
                    .andExpect(status().isOk());

            ArgumentCaptor<PurchaseOrderSearchRequest> captor = ArgumentCaptor.forClass(PurchaseOrderSearchRequest.class);
            verify(purchaseOrderService).getPurchaseOrders(captor.capture(), any());
            assertThat(captor.getValue().statuses())
                    .containsExactly(PurchaseOrderStatus.DRAFT, PurchaseOrderStatus.CONFIRMED);
        }

        @Test
        @DisplayName("목록: 지점 역할이면 403")
        void list_branchForbidden() throws Exception {
            mockMvc.perform(get(URL).header(AuthHeaders.ROLE, "BRANCH_STAFF"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));

            verifyNoInteractions(purchaseOrderService);
        }

        @Test
        @DisplayName("목록: 없는 상태 값이면 400")
        void list_invalidStatus() throws Exception {
            mockMvc.perform(get(URL).header(AuthHeaders.ROLE, "HQ_STAFF").param("statuses", "SHIPPED"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

            verifyNoInteractions(purchaseOrderService);
        }

        @Test
        @DisplayName("목록: keyword가 20자를 넘으면 400")
        void list_keywordTooLong() throws Exception {
            mockMvc.perform(get(URL).header(AuthHeaders.ROLE, "HQ_STAFF").param("keyword", "k".repeat(21)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("keyword"));

            verifyNoInteractions(purchaseOrderService);
        }
    }

    @Nested
    @DisplayName("PO 수정 (DRAFT)")
    class modify {
        @Test
        @DisplayName("수정: 본사 역할이면 200이고 요청을 서비스에 넘긴다")
        void modify_ok() throws Exception {
            when(purchaseOrderService.modifyDraftPurchaseOrder(any(), any(), any()))
                    .thenReturn(PurchaseOrderResponse.builder()
                            .poNumber("PO-2026-0005").status(PurchaseOrderStatus.DRAFT).version(4L).lines(List.of()).build());

            mockMvc.perform(modify("HQ_STAFF", UPDATE_BODY))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.version").value(4));

            verify(purchaseOrderService).modifyDraftPurchaseOrder("HQ002", "PO-2026-0005",
                    new UpdatePurchaseOrderRequest("V001", "WH-HQ-001", LocalDate.of(2026, 12, 31), "수정 메모", 3L,
                            List.of(new CreatePurchaseOrderLineRequest("OIL-FLT-001", 5))));
        }

        @Test
        @DisplayName("수정: 지점 역할이면 403")
        void modify_branchForbidden() throws Exception {
            mockMvc.perform(modify("BRANCH_STAFF", UPDATE_BODY))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));

            verifyNoInteractions(purchaseOrderService);
        }

        @Test
        @DisplayName("수정: version이 없으면 400")
        void modify_missingVersion() throws Exception {
            String body = """
            { "vendorCode": "V001", "warehouseCode": "WH-HQ-001",
              "lines": [ { "sku": "OIL-FLT-001", "quantity": 5 } ] }
            """;

            mockMvc.perform(modify("HQ_STAFF", body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("version"));

            verifyNoInteractions(purchaseOrderService);
        }

        @Test
        @DisplayName("수정: 라인이 비어 있으면 400이고 서비스를 호출하지 않는다")
        void modify_emptyLines() throws Exception {
            String body = """
            { "vendorCode": "V001", "warehouseCode": "WH-HQ-001", "version": 3, "lines": [] }
            """;

            mockMvc.perform(modify("HQ_STAFF", body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("lines"));

            verifyNoInteractions(purchaseOrderService);
        }

        @Test
        @DisplayName("수정: 버전 충돌이면 409 CONCURRENT_MODIFICATION")
        void modify_conflict() throws Exception {
            when(purchaseOrderService.modifyDraftPurchaseOrder(any(), any(), any()))
                    .thenThrow(new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION));

            mockMvc.perform(modify("HQ_STAFF", UPDATE_BODY))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        }

        @Test
        @DisplayName("수정: DRAFT가 아니면 409 INVALID_STATUS_TRANSITION")
        void modify_notDraft() throws Exception {
            when(purchaseOrderService.modifyDraftPurchaseOrder(any(), any(), any()))
                    .thenThrow(new BusinessException(PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION));

            mockMvc.perform(modify("HQ_STAFF", UPDATE_BODY))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
        }
    }

    @Nested
    @DisplayName("확정")
    class Confirm {

        static final String CONFIRM_URL = URL + "/PO-2026-0005/confirm";

        MockHttpServletRequestBuilder confirm(String role, String body) {
            return post(CONFIRM_URL)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(AuthHeaders.ROLE, role)
                    .header(AuthHeaders.EMPLOYEE_NUMBER, "HQ001")
                    .content(body);
        }

        @Test
        @DisplayName("본사 역할이면 200이고 사번 · PO 번호 · version을 서비스에 넘긴다")
        void ok() throws Exception {
            when(purchaseOrderService.confirmDraftPurchaseOrder(any(), any(), any()))
                    .thenReturn(PurchaseOrderResponse.builder()
                            .poNumber("PO-2026-0005").status(PurchaseOrderStatus.CONFIRMED).lines(List.of()).build());

            mockMvc.perform(confirm("HQ_MANAGER", """
                        { "version": 3 }
                        """))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CONFIRMED"));

            verify(purchaseOrderService).confirmDraftPurchaseOrder("HQ001", "PO-2026-0005", 3L);
        }

        @Test
        @DisplayName("지점 역할이면 403")
        void branchForbidden() throws Exception {
            mockMvc.perform(confirm("BRANCH_MANAGER", """
                        { "version": 3 }
                        """))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));

            verifyNoInteractions(purchaseOrderService);
        }

        @Test
        @DisplayName("version이 없으면 400")
        void missingVersion() throws Exception {
            mockMvc.perform(confirm("HQ_STAFF", "{}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("version"));

            verifyNoInteractions(purchaseOrderService);
        }

        @Test
        @DisplayName("DRAFT가 아니면 409 INVALID_STATUS_TRANSITION")
        void notDraft() throws Exception {
            when(purchaseOrderService.confirmDraftPurchaseOrder(any(), any(), any()))
                    .thenThrow(new BusinessException(PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION));

            mockMvc.perform(confirm("HQ_STAFF", """
                        { "version": 3 }
                        """))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
        }

        @Test
        @DisplayName("버전이 다르면 409 CONCURRENT_MODIFICATION")
        void staleVersion() throws Exception {
            when(purchaseOrderService.confirmDraftPurchaseOrder(any(), any(), any()))
                    .thenThrow(new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION));

            mockMvc.perform(confirm("HQ_STAFF", """
                        { "version": 2 }
                        """))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        }
    }

    @Nested
    @DisplayName("취소")
    class Cancel {

        static final String CANCEL_URL = URL + "/PO-2026-0005/cancel";
        static final String BODY = """
            { "version": 3, "reason": "중복 작성" }
            """;

        MockHttpServletRequestBuilder cancel(String role, String body) {
            return post(CANCEL_URL)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(AuthHeaders.ROLE, role)
                    .header(AuthHeaders.EMPLOYEE_NUMBER, "HQ001")
                    .content(body);
        }

        @Test
        @DisplayName("매니저면 200이고 사번 · PO 번호 · 요청을 서비스에 넘긴다")
        void ok() throws Exception {
            when(purchaseOrderService.cancelPurchaseOrder(any(), any(), any()))
                    .thenReturn(PurchaseOrderResponse.builder()
                            .poNumber("PO-2026-0005").status(PurchaseOrderStatus.CANCELED).lines(List.of()).build());

            mockMvc.perform(cancel("HQ_MANAGER", BODY))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CANCELED"));

            verify(purchaseOrderService).cancelPurchaseOrder("HQ001", "PO-2026-0005",
                    new CancelPurchaseOrderRequest(3L, "중복 작성"));
        }

        @Test
        @DisplayName("HQ_STAFF는 403 (취소는 매니저 권한)")
        void staffForbidden() throws Exception {
            mockMvc.perform(cancel("HQ_STAFF", BODY))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));

            verifyNoInteractions(purchaseOrderService);
        }

        @Test
        @DisplayName("사유가 비어 있으면 400")
        void blankReason() throws Exception {
            mockMvc.perform(cancel("HQ_MANAGER", """
                        { "version": 3, "reason": " " }
                        """))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("reason"));

            verifyNoInteractions(purchaseOrderService);
        }

        @Test
        @DisplayName("version이 없으면 400")
        void missingVersion() throws Exception {
            mockMvc.perform(cancel("HQ_MANAGER", """
                        { "reason": "중복 작성" }
                        """))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("version"));

            verifyNoInteractions(purchaseOrderService);
        }

        @Test
        @DisplayName("이미 입고 · 취소됐으면 409 INVALID_STATUS_TRANSITION")
        void notCancelable() throws Exception {
            when(purchaseOrderService.cancelPurchaseOrder(any(), any(), any()))
                    .thenThrow(new BusinessException(PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION));

            mockMvc.perform(cancel("HQ_MANAGER", BODY))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
        }
    }

    @Nested
    @DisplayName("입고")
    class Receive {

        static final String RECEIVE_URL = URL + "/PO-2026-0003/receive";
        static final String BODY = """
            {
              "version": 3,
              "receivedDate": "2026-12-13",
              "memo": "검수 이상 없음",
              "lines": [ { "lineNo": 1, "quantity": 150 }, { "lineNo": 2, "quantity": 100 } ]
            }
            """;

        MockHttpServletRequestBuilder receive(String role, String body) {
            return post(RECEIVE_URL)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(AuthHeaders.ROLE, role)
                    .header(AuthHeaders.EMPLOYEE_NUMBER, "HQ002")
                    .content(body);
        }

        @Test
        @DisplayName("HQ_STAFF면 200이고 요청을 서비스에 넘긴다")
        void ok() throws Exception {
            when(purchaseOrderService.receivePurchaseOrder(any(), any(), any()))
                    .thenReturn(PurchaseOrderResponse.builder()
                            .poNumber("PO-2026-0003").status(PurchaseOrderStatus.RECEIVED).lines(List.of()).build());

            mockMvc.perform(receive("HQ_STAFF", BODY))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("RECEIVED"));

            verify(purchaseOrderService).receivePurchaseOrder("HQ002", "PO-2026-0003",
                    new ReceivePurchaseOrderRequest(LocalDate.of(2026, 12, 13), "검수 이상 없음",
                            List.of(new ReceivePurchaseOrderLineRequest(1, 150),
                                    new ReceivePurchaseOrderLineRequest(2, 100)), 3L));
        }

        @Test
        @DisplayName("지점 역할이면 403")
        void branchForbidden() throws Exception {
            mockMvc.perform(receive("BRANCH_STAFF", BODY))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));

            verifyNoInteractions(purchaseOrderService);
        }

        @Test
        @DisplayName("입고 일자가 없으면 400")
        void missingDate() throws Exception {
            mockMvc.perform(receive("HQ_STAFF", """
                        { "version": 3, "lines": [ { "lineNo": 1, "quantity": 150 } ] }
                        """))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("receivedDate"));

            verifyNoInteractions(purchaseOrderService);
        }

        @Test
        @DisplayName("라인 수량이 1 미만이면 400")
        void nonPositiveQuantity() throws Exception {
            mockMvc.perform(receive("HQ_STAFF", """
                        { "version": 3, "receivedDate": "2026-12-13",
                          "lines": [ { "lineNo": 1, "quantity": 0 } ] }
                        """))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("lines[0].quantity"));

            verifyNoInteractions(purchaseOrderService);
        }

        @Test
        @DisplayName("부분 입고면 400 PARTIAL_RECEIPT_NOT_SUPPORTED")
        void partial() throws Exception {
            when(purchaseOrderService.receivePurchaseOrder(any(), any(), any()))
                    .thenThrow(new BusinessException(PurchaseOrderErrorCode.PARTIAL_RECEIPT_NOT_SUPPORTED));

            mockMvc.perform(receive("HQ_STAFF", BODY))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("PARTIAL_RECEIPT_NOT_SUPPORTED"));
        }

        @Test
        @DisplayName("이미 입고됐으면 409 INVALID_STATUS_TRANSITION")
        void alreadyReceived() throws Exception {
            when(purchaseOrderService.receivePurchaseOrder(any(), any(), any()))
                    .thenThrow(new BusinessException(PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION));

            mockMvc.perform(receive("HQ_STAFF", BODY))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
        }
    }

    @Nested
    @DisplayName("요약(KPI)")
    class Kpi {

        static final String KPI_URL = URL + "/summary";

        @Test
        @DisplayName("HQ_STAFF면 200이고 건수를 반환한다")
        void ok() throws Exception {
            when(purchaseOrderService.getKpi()).thenReturn(PurchaseOrderKpiResponse.of(9, 3, 4, 0));

            mockMvc.perform(get(KPI_URL).header(AuthHeaders.ROLE, "HQ_STAFF"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.activeCount").value(9))
                    .andExpect(jsonPath("$.draftCount").value(3))
                    .andExpect(jsonPath("$.inTransitCount").value(4))
                    .andExpect(jsonPath("$.delayedCount").value(0));
        }

        @Test
        @DisplayName("PO 상세 조회로 잘못 연결되지 않는다")
        void notRoutedToDetail() throws Exception {
            when(purchaseOrderService.getKpi()).thenReturn(PurchaseOrderKpiResponse.of(0, 0, 0, 0));

            mockMvc.perform(get(KPI_URL).header(AuthHeaders.ROLE, "HQ_STAFF"))
                    .andExpect(status().isOk());

            verify(purchaseOrderService, never()).getPurchaseOrder(any());
        }

        @Test
        @DisplayName("지점 역할이면 403")
        void branchForbidden() throws Exception {
            mockMvc.perform(get(KPI_URL).header(AuthHeaders.ROLE, "BRANCH_MANAGER"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));

            verifyNoInteractions(purchaseOrderService);
        }
    }
}