package org.allright.serverprocurement.purchaseorder.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.allright.serverprocurement.global.exception.ErrorCode;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum PurchaseOrderErrorCode implements ErrorCode {

    PURCHASE_ORDER_NOT_FOUND(
            HttpStatus.NOT_FOUND, "PURCHASE_ORDER_NOT_FOUND", "구매 주문을 찾을 수 없습니다.")

   ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
