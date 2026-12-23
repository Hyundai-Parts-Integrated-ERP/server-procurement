package org.allright.serverprocurement.purchaseorder.client;

import org.allright.serverprocurement.global.auth.AuthHeaders;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class NotificationClient {

    private final RestClient restClient;

    public NotificationClient(
            RestClient.Builder builder,
            @Value("${services.notification.base-url}") String baseUrl,
            @Value("${internal.token}") String internalToken
    ) {
        this.restClient = builder
                .baseUrl(baseUrl)
                .defaultHeader(AuthHeaders.INTERNAL_TOKEN, internalToken)
                .build();
    }

    public void publish(NotificationRequest request, String userId, String traceId) {
        restClient.post()
                .uri("/internal/notifications")
                .header("X-User-Id", userId)
                .header("X-Trace-Id", traceId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .toBodilessEntity();
    }
}
