package org.allright.serverprocurement.purchaseorder.client;

import org.allright.serverprocurement.global.auth.AuthHeaders;
import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.global.exception.CommonErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Optional;

@Component
public class WarehouseClient {

    private final RestClient restClient;

    public WarehouseClient(
            RestClient.Builder builder,
            @Value("${services.inventory.base-url}") String baseUrl,
            @Value("${internal.token}") String internalToken
    ) {
        this.restClient = builder
                .baseUrl(baseUrl)
                .defaultHeader(AuthHeaders.INTERNAL_TOKEN, internalToken)
                .build();
    }

    // 창고 코드로 조회한다. 없는 창고면 빈 값을 반환한다.
    public Optional<WarehouseInfo> find(String code) {
        try {
            WarehouseInfo warehouse = restClient.get()
                    .uri("/internal/warehouses/{code}", code)
                    .retrieve()
                    .body(WarehouseInfo.class);

            if (warehouse == null) {
                throw new BusinessException(CommonErrorCode.UPSTREAM_UNAVAILABLE);
            }

            return Optional.of(warehouse);
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        } catch (RestClientException e) {
            throw new BusinessException(CommonErrorCode.UPSTREAM_UNAVAILABLE, e);
        }
    }
}
