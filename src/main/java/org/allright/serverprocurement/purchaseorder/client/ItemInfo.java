package org.allright.serverprocurement.purchaseorder.client;

public record ItemInfo(
        String sku,
        String name,
        String unit,
        int unitPrice,
        boolean active
) { }
