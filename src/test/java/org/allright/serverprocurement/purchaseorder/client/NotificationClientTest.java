package org.allright.serverprocurement.purchaseorder.client;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class NotificationClientTest {

    static final String URL = "http://notification/internal/notifications";
    static final NotificationRequest REQUEST = new NotificationRequest(
            "PO_APPROVED", "NORMAL",
            new NotificationRequest.Recipients(List.of("HQ_STAFF"), "HQ"),
            "제목", "본문", "PO", "PO-2026-0005", List.of("INAPP"),
            "procurement:po-confirmed:PO-2026-0005");

    MockRestServiceServer server;
    NotificationClient notificationClient;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        notificationClient = new NotificationClient(builder, "http://notification", "test-token");
    }

    @Test
    @DisplayName("내부 토큰 · 사용자 · 추적 헤더와 함께 알림 발행을 요청한다")
    void sendsRequest() {
        server.expect(requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Internal-Token", "test-token"))
                .andExpect(header("X-User-Id", "HQ001"))
                .andExpect(header("X-Trace-Id", "trace-1"))
                .andExpect(content().json("""
                        {
                          "type": "PO_APPROVED",
                          "priority": "NORMAL",
                          "recipients": { "roles": ["HQ_STAFF"], "tenancyCode": "HQ" },
                          "title": "제목",
                          "body": "본문",
                          "sourceType": "PO",
                          "sourceNo": "PO-2026-0005",
                          "channels": ["INAPP"],
                          "eventId": "procurement:po-confirmed:PO-2026-0005"
                        }
                        """, true))
                .andRespond(withStatus(HttpStatus.ACCEPTED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{}"));

        notificationClient.publish(REQUEST, "HQ001", "trace-1");

        server.verify();
    }

    @Test
    @DisplayName("Notification이 실패로 응답하면 예외를 던진다 (Notifier가 처리)")
    void throwsOnError() {
        server.expect(requestTo(URL)).andRespond(withServerError());

        assertThatThrownBy(() -> notificationClient.publish(REQUEST, "HQ001", "trace-1"))
                .isInstanceOf(RestClientException.class);
        server.verify();
    }
}
