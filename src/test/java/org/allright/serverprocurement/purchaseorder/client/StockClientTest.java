package org.allright.serverprocurement.purchaseorder.client;

import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.global.exception.CommonErrorCode;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrder;
import org.allright.serverprocurement.purchaseorder.exception.PurchaseOrderErrorCode;
import org.allright.serverprocurement.vendor.domain.Vendor;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class StockClientTest {

    static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-14T10:00:00+09:00");
    static final String URL = "http://inventory/internal/stocks/increase";

    MockRestServiceServer server;
    StockClient stockClient;
    PurchaseOrder po;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        stockClient = new StockClient(builder, "http://inventory", "test-token");

        Vendor vendor = Vendor.builder()
                .code("VD-003").name("한빛부품").phone("02-000-0000").address("서울")
                .active(true).at(NOW).build();
        po = PurchaseOrder.draft("PO-2026-0003", vendor, "WH-HQ-001", "서울 창고",
                LocalDate.of(2026, 12, 20), null, "HQ002", "key", "hash", NOW);
        po.addLine("AIR-FLT-002", "에어필터", "EA", 4000, 150, NOW);
        po.addLine("CAB-FLT-003", "캐빈필터", "EA", 7500, 100, NOW);
    }

    static void assertErrorCode(ThrowingCallable call, Object expected) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(expected);
    }

    @Nested
    @DisplayName("요청")
    class Request {

        @Test
        @DisplayName("PO 번호로 고정한 commandId와 입고 창고 · 라인 수량으로 재고 증가를 요청한다")
        void sendsCommand() {
            server.expect(requestTo(URL))
                    .andExpect(method(HttpMethod.POST))
                    .andExpect(header("X-Internal-Token", "test-token"))
                    .andExpect(content().json("""
                            {
                              "commandId": "PO_RECEIPT:PO-2026-0003",
                              "sourceType": "PURCHASE_ORDER",
                              "sourceNo": "PO-2026-0003",
                              "performedBy": "HQ003",
                              "lines": [
                                { "sku": "AIR-FLT-002", "warehouseCode": "WH-HQ-001", "quantity": 150 },
                                { "sku": "CAB-FLT-003", "warehouseCode": "WH-HQ-001", "quantity": 100 }
                              ]
                            }
                            """, true))
                    .andRespond(withSuccess("""
                            { "movementIds": [1, 2], "stocks": [] }
                            """, MediaType.APPLICATION_JSON));

            assertThatCode(() -> stockClient.increaseForReceipt(po, "HQ003")).doesNotThrowAnyException();
            server.verify();
        }

        @Test
        @DisplayName("같은 PO는 몇 번을 보내도 같은 commandId를 쓴다 (재시도 시 재고 한 번만 반영)")
        void sameCommandIdOnRetry() {
            for (int i = 0; i < 2; i++) {
                server.expect(requestTo(URL))
                        .andExpect(jsonPath("$.commandId").value("PO_RECEIPT:PO-2026-0003"))
                        .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
            }

            stockClient.increaseForReceipt(po, "HQ003");
            stockClient.increaseForReceipt(po, "HQ003");
            server.verify();
        }
    }

    @Nested
    @DisplayName("에러 변환")
    class Errors {

        @Test
        @DisplayName("404면 WAREHOUSE_NOT_FOUND")
        void notFound() {
            server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.NOT_FOUND)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("""
                            { "code": "WAREHOUSE_NOT_FOUND", "message": "창고를 찾을 수 없습니다.", "traceId": "t" }
                            """));

            assertErrorCode(() -> stockClient.increaseForReceipt(po, "HQ003"),
                    PurchaseOrderErrorCode.WAREHOUSE_NOT_FOUND);
        }

        @Test
        @DisplayName("400 INACTIVE_WAREHOUSE면 INACTIVE_WAREHOUSE")
        void inactiveWarehouse() {
            server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("""
                            { "code": "INACTIVE_WAREHOUSE", "message": "비활성 창고입니다.", "traceId": "t" }
                            """));

            assertErrorCode(() -> stockClient.increaseForReceipt(po, "HQ003"),
                    PurchaseOrderErrorCode.INACTIVE_WAREHOUSE);
        }

        @Test
        @DisplayName("그 밖의 400은 요청을 잘못 만든 것이므로 UPSTREAM_UNAVAILABLE")
        void otherBadRequest() {
            server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("""
                            { "code": "VALIDATION_ERROR", "message": "입력값을 확인해 주세요.", "traceId": "t" }
                            """));

            assertErrorCode(() -> stockClient.increaseForReceipt(po, "HQ003"),
                    CommonErrorCode.UPSTREAM_UNAVAILABLE);
        }

        @Test
        @DisplayName("409(같은 commandId에 다른 본문)면 UPSTREAM_UNAVAILABLE")
        void conflict() {
            server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.CONFLICT)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("""
                            { "code": "IDEMPOTENCY_KEY_REUSED", "message": "같은 요청 키로 다른 요청이 들어왔습니다.", "traceId": "t" }
                            """));

            assertErrorCode(() -> stockClient.increaseForReceipt(po, "HQ003"),
                    CommonErrorCode.UPSTREAM_UNAVAILABLE);
        }

        @Test
        @DisplayName("5xx면 UPSTREAM_UNAVAILABLE이고 원인 예외를 함께 남긴다")
        void serverError() {
            server.expect(requestTo(URL)).andRespond(withServerError());

            assertThatThrownBy(() -> stockClient.increaseForReceipt(po, "HQ003"))
                    .isInstanceOf(BusinessException.class)
                    .hasCauseInstanceOf(HttpServerErrorException.class)
                    .extracting("errorCode")
                    .isEqualTo(CommonErrorCode.UPSTREAM_UNAVAILABLE);
        }
    }
}