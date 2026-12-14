package org.allright.serverprocurement.purchaseorder.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.allright.serverprocurement.global.exception.ErrorCode;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum PurchaseOrderErrorCode implements ErrorCode {

    // PurchaseOrder
    PURCHASE_ORDER_NOT_FOUND(
            HttpStatus.NOT_FOUND, "PURCHASE_ORDER_NOT_FOUND", "구매 주문을 찾을 수 없습니다."),
    INVALID_STATUS_TRANSITION(
            HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION", "현재 상태에서는 처리할 수 없습니다."),
    EMPTY_LINE(
            HttpStatus.BAD_REQUEST, "EMPTY_LINE", "발주 목록이 비어있습니다."),
    IDEMPOTENCY_KEY_REUSED(
            HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED", "같은 요청 키로 다른 요청이 들어왔습니다."),
    PARTIAL_RECEIPT_NOT_SUPPORTED(
            HttpStatus.BAD_REQUEST, "PARTIAL_RECEIPT_NOT_SUPPORTED", "전량 입고만 가능합니다. 모든 부품을 남은 수량 그대로 입력해 주세요."),

    // Warehouse
    WAREHOUSE_NOT_FOUND(
            HttpStatus.NOT_FOUND, "WAREHOUSE_NOT_FOUND", "창고를 찾을 수 없습니다."),
    INACTIVE_WAREHOUSE(
            HttpStatus.BAD_REQUEST, "INACTIVE_WAREHOUSE", "활성화 되어 있지 않은 창고입니다."),
    NOT_HQ_WAREHOUSE(
            HttpStatus.BAD_REQUEST, "NOT_HQ_WAREHOUSE", "본사 창고가 아닙니다."),

    // Item
    ITEM_NOT_FOUND(
            HttpStatus.NOT_FOUND, "ITEM_NOT_FOUND", "부품 정보를 찾을 수 없습니다."),
    DUPLICATE_SKU(
            HttpStatus.BAD_REQUEST, "DUPLICATE_SKU", "같은 SKU는 한 번만 입력할 수 있습니다."),
    INACTIVE_ITEM(
            HttpStatus.BAD_REQUEST, "INACTIVE_ITEM", "비활성 부품입니다."),
    PRICE_CHANGED(
            HttpStatus.CONFLICT, "PRICE_CHANGED", "작성 이후 단가가 변경되었습니다. 내용을 다시 저장한 뒤 확정해 주세요.")
   ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
