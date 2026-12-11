package org.allright.serverprocurement.purchaseorder.client;

import org.allright.serverprocurement.global.auth.AuthHeaders;
import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.global.exception.CommonErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class ItemClient {

    // RestClient: HTTP 호출 도구
    private final RestClient restClient;

    // RestClient.Builder: Spring이 준비해 둔 빌더. 타임아웃 명세까지 들어가 있다.
    // .defaultHeader(): 모든 요청에 특정 헤더를 자동으로 붙이는 기능이다.
    public ItemClient(
            RestClient.Builder builder,
            @Value("${services.item.base-url}") String baseUrl,
            @Value("${internal.token}") String internalToken
    ) {
        this.restClient = builder
                .baseUrl(baseUrl)
                .defaultHeader(AuthHeaders.INTERNAL_TOKEN, internalToken)
                .build();
    }

    // SKU 별 부품 정보를 불러온다.
    // 존재하지 않는 SKU는 결과에 포함되지 않으므로 없는 부품은 호출한 곳에서 자체적으로 판단한다.
    public Map<String, ItemInfo> lookup(Collection<String> skus) {
        List<String> distinctSkus = skus.stream()
                .distinct()
                .toList();

        // 빈 목록은 받으나 마나이므로 여기서 미리 거른다.
        if (distinctSkus.isEmpty()) { return Map.of(); }

        try {

            // .post(): POST http://(base-url)/(uri) 로 메서드를 호출한다.
            // 첫 번째 .body(): 요청 본문인 { "skus": [...] } 을 담는다.
            // .retrieve(): 여기서 실제로 요청이 나간다. 이때의 요청서는 다음과 같은 형태이다.
            //      POST /internal/items/lookup HTTP/1.1
            //      Host: server-item:8082
            //      Content-Type: application/json
            //      X-Internal-Token: (생성자에서 설정한 토큰)
            //
            //      {"skus":["AIR-FLT-002","CAB-FLT-003"]}
            //
            //      응답이 오면 상태코드를 먼저 확인한다.
            //      2xx이면 다음 단계로, 4xx이나 5xx이면 예외를 던진다.

            // 두 번째 .body(): 응답 본문 JSON을 어떤 Java 타입으로 바꿀지 알려 준다.
            //      단순히 List.class로 작성하면 좋겠지만, List<>.class 라는 문법은 자바에 없다.
            //      자바는 실행할 때 제네릭 타입 정보를 지우기 때문이다.
            //      그러면 각 항목이 ItemInfo가 아니라, 단순한 Map으로 바뀐다.

            // ParameterizedTypeReference<T>: 위 응답 본문 JSON을 Java 타입으로 바꾸는 방법이다.
            //      끝의 중괄호 {}는 이 타입을 상속한 이름 없는 클래스를 하나 만든다는 의미이다.
            //      클래스를 상속할 때 적은 제네릭 정보(List<ItemInfo>)는 지워지지 않는다.
            List<ItemInfo> items = restClient.post()
                    .uri("/internal/items/lookup")
                    .body(new LookupRequest(distinctSkus))
                    .retrieve()
                    .body(new ParameterizedTypeReference<List<ItemInfo>>() {});

            if (items == null) {
                throw new BusinessException(CommonErrorCode.UPSTREAM_UNAVAILABLE);
            }

            // 받아온 item 정보들을 Map으로 변환한다.
            //      .collect(): 흘러온(stream) 항목들을 모아서 결과물 하나를 만든다.
            //      Collectors.toMap(key, value): Map으로 변환한다.
            //          ItemInfo::sku: 항목에서 sku()를 꺼내 키로 쓴다는 의미이다.
            //          Function.identity(): 받은 것을 그대로 돌려준다는 의미이다.
            // [{sku: "A", ...}, {sku: "B", ...}] -> {"A": {...}, "B": {...}}
            return items.stream()
                    .collect(Collectors.toMap(ItemInfo::sku, Function.identity()));

        } catch (RestClientException e) {
            // RestClientException: RestClient가 던지는 모든 예외의 부모
            // 호출하려는 서비스가 꺼져있거나, 타임 아웃이거나, 4xx, 5xx로 응답할 때 나온다.
            throw new BusinessException(CommonErrorCode.UPSTREAM_UNAVAILABLE, e);
        }
    }

    private record LookupRequest(List<String> skus) { }
}
