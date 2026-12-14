package org.allright.serverprocurement.purchaseorder.dto;

import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderStatus;

import java.time.OffsetDateTime;
import java.util.List;

// 요청 컬럼에 기본 값을 채우고, 기간을 OffsetDateTime 으로 지정
// request DTO와 Specs 간 중간 연결다리
public record PurchaseOrderSearchCriteria(
        String keyword,
        List<PurchaseOrderStatus> statuses,
        String vendorCode,
        OffsetDateTime start,
        OffsetDateTime end
) {
}
