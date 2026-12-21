package org.allright.serverprocurement.purchaseorder.dto.request;

import jakarta.validation.constraints.Size;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderStatus;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.List;

public record PurchaseOrderSearchRequest(
        @Size(max = 20) String keyword,
        List<PurchaseOrderStatus> statuses,
        @Size(max = 10) String vendorCode,

        // 작성일 시작(포함), 생략하면 to의 90일 전
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,

        // 작성일 끝(포함), 생략하면 오늘
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
) { }
