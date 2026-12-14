package org.allright.serverprocurement.purchaseorder.client;

import org.allright.serverprocurement.global.auth.AuthHeaders;
import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.global.exception.CommonErrorCode;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrder;
import org.allright.serverprocurement.purchaseorder.exception.PurchaseOrderErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;

@Component
public class StockClient {

    private final RestClient restClient;

    public StockClient(
        RestClient.Builder builder,
        @Value("${services.inventory.base-url}") String baseUrl,
        @Value("${internal.token}") String internalToken
    ) {
        this.restClient = builder
                .baseUrl(baseUrl)
                .defaultHeader(AuthHeaders.INTERNAL_TOKEN, internalToken)
                .build();
    }

    // PO 입고분만큼 입고 창고의 재고 증가
    //      commandId: {PO_RECEIPT:poNumber}
    //      sourceType: PURCHASE_ORDER
    //      sourceNo: poNumber
    //      performedBy: employeeNumber
    //      lines: List<PurchaseOrderLine>
    public void increaseForReceipt(PurchaseOrder purchaseOrder, String performedBy) {
        StockCommandRequest request = new StockCommandRequest(
                "PO_RECEIPT:" + purchaseOrder.getPoNumber(),
                "PURCHASE_ORDER",
                purchaseOrder.getPoNumber(),
                performedBy,
                purchaseOrder.getLines().stream()
                        .map(line -> new Line(
                                line.getSku(), purchaseOrder.getWarehouseCode(), line.getQuantity()))
                        .toList());

        try {
            restClient.post()
                    .uri("/internal/stocks/increase")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .toBodilessEntity();
        } catch (HttpClientErrorException.NotFound e) {
            // 입고 창고가 없어진 경우
            throw new BusinessException(PurchaseOrderErrorCode.WAREHOUSE_NOT_FOUND, e);
        } catch (HttpClientErrorException.BadRequest e) {
            // 입고 창고가 비활성이 된 경우만 사용자에게 알린다. 그 외에는 요청을 잘못 만든 것.
            InventoryError error = e.getResponseBodyAs(InventoryError.class);
            if (error != null && "INACTIVE_WAREHOUSE".equals(error.code())) {
                throw new BusinessException(PurchaseOrderErrorCode.INACTIVE_WAREHOUSE, e);
            }
            throw new BusinessException(CommonErrorCode.UPSTREAM_UNAVAILABLE, e);
        } catch (RestClientException e) {
            // 409, 5xx, 연결 실패, 타임아웃
            //      409 (IDEMPOTENCY_KEY_REUSED): 같은 PO의 입고 내용이 바뀌었다는 뜻.
            //      입고 후에는 PO를 수정할 수 없으니 정상 흐름에선 생기지 않는다.
            throw new BusinessException(CommonErrorCode.UPSTREAM_UNAVAILABLE, e);
        }
    }

    private record StockCommandRequest(String commandId, String sourceType, String sourceNo,
                                       String performedBy, List<Line> lines) { }

    private record Line(String sku, String warehouseCode, int quantity) { }

    private record InventoryError(String code) { }
}
