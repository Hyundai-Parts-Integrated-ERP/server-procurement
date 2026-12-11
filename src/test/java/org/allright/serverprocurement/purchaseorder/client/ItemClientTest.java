package org.allright.serverprocurement.purchaseorder.client;

import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.global.exception.CommonErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.assertj.core.api.AssertionsForInterfaceTypes.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class ItemClientTest {
    private MockRestServiceServer server;
    private ItemClient itemClient;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        itemClient = new ItemClient(builder, "http://item", "test-token");
    }

    @Test
    void 부품을_조회하면_SKU별로_반환하고_없는_SKU는_빠진다() {
        server.expect(requestTo("http://item/internal/items/lookup"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Internal-Token", "test-token"))
                .andExpect(jsonPath("$.skus.length()").value(2))
                .andRespond(withSuccess("""
                        [{"sku":"AIR-FLT-002","name":"에어필터","unit":"EA","category":"엔진/필터",
                          "unitPrice":4500,"safetyStock":60,"active":true}]
                        """, MediaType.APPLICATION_JSON));

        Map<String, ItemInfo> result = itemClient.lookup(List.of("AIR-FLT-002", "NOT-EXIST", "AIR-FLT-002"));

        assertThat(result).containsOnlyKeys("AIR-FLT-002");
        assertThat(result.get("AIR-FLT-002").unitPrice()).isEqualTo(4500);
        server.verify();
    }

    @Test
    void 빈_목록이면_호출하지_않는다() {
        assertThat(itemClient.lookup(List.of())).isEmpty();
        server.verify();   // 요청이 한 건도 없어야 통과
    }

    @Test
    void Item이_5xx를_응답하면_연동_실패로_변환한다() {
        server.expect(requestTo("http://item/internal/items/lookup"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> itemClient.lookup(List.of("AIR-FLT-002")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.UPSTREAM_UNAVAILABLE);
    }

    @Test
    void 연결에_실패하면_연동_실패로_변환한다() {
        server.expect(requestTo("http://item/internal/items/lookup"))
                .andRespond(withException(new IOException("connection refused")));

        assertThatThrownBy(() -> itemClient.lookup(List.of("AIR-FLT-002")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.UPSTREAM_UNAVAILABLE);
    }
}