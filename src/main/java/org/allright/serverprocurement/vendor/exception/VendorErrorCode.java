package org.allright.serverprocurement.vendor.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.allright.serverprocurement.global.exception.ErrorCode;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum VendorErrorCode implements ErrorCode {

    VENDOR_NOT_FOUND(
            HttpStatus.NOT_FOUND, "VENDOR_NOT_FOUND", "공급사를 찾을 수 없습니다."),
    INACTIVE_VENDOR(
            HttpStatus.BAD_REQUEST, "INACTIVE_VENDOR", "활성화되지 않은 공급사입니다."),
    DUPLICATE_VENDOR_CODE(
            HttpStatus.CONFLICT, "DUPLICATE_VENDOR_CODE", "이미 존재하는 공급사입니다.")
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
