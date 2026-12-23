package org.allright.serverprocurement.purchaseorder.event;

public record PurchaseOrderReceivedEvent(
        String poNumber,
        String vendorName,
        String warehouseName,
        int totalQuantity,
        String receivedBy,
        String traceId
) { }
