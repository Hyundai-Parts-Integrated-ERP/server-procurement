package org.allright.serverprocurement.purchaseorder.event;

import java.time.LocalDate;

// PurchaseOrderService가 Notification 서버에 보내는 쪽지 개념이다.
// 무슨 일이 있었는지 구분하고(poNumber, vendorName, expectedDate),
// 알림에 필요한 값(confirmedBy, traceId)을 전달하는 역할이다.
public record PurchaseOrderConfirmedEvent(
        String poNumber,
        String vendorName,
        LocalDate expectedDate,
        String confirmedBy,
        String traceId
) { }
