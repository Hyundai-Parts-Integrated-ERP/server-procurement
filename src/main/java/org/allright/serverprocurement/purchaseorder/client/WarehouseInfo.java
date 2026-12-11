package org.allright.serverprocurement.purchaseorder.client;

public record WarehouseInfo(
        String code,
        String name,
        String type,
        String supplyWarehouseCode,
        boolean active
) {
    public boolean isHq() {
        return "HQ".equals(type);
    }
}
