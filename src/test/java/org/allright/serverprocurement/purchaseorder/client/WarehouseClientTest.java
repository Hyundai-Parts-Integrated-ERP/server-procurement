package org.allright.serverprocurement.purchaseorder.client;

import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.global.exception.CommonErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.Optional;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class WarehouseClientTest {
    private MockRestServiceServer server;
    private WarehouseClient warehouseClient;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        warehouseClient = new WarehouseClient(builder, "http://inventory", "test-token");
    }

    @Test
    void 창고를_조회한다() {
        server.expect(requestTo("http://inventory/internal/warehouses/WH-HQ-001"))
                .andExpect(header("X-Internal-Token", "test-token"))
                .andRespond(withSuccess("""
                        {"code":"WH-HQ-001","name":"서울 창고","type":"HQ","supplyWarehouseCode":null,"active":true}
                        """, MediaType.APPLICATION_JSON));

        Optional<WarehouseInfo> result = warehouseClient.find("WH-HQ-001");

        assertThat(result).isPresent();
        assertThat(result.get().isHq()).isTrue();
        assertThat(result.get().name()).isEqualTo("서울 창고");
    }

    @Test
    void 없는_창고면_빈_값을_반환한다() {
        server.expect(requestTo("http://inventory/internal/warehouses/WH-XX-999"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThat(warehouseClient.find("WH-XX-999")).isEmpty();
    }

    @Test
    void Inventory가_5xx를_응답하면_연동_실패로_변환한다() {
        server.expect(requestTo("http://inventory/internal/warehouses/WH-HQ-001"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> warehouseClient.find("WH-HQ-001"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.UPSTREAM_UNAVAILABLE);
    }
}