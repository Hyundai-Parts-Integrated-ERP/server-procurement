package org.allright.serverprocurement.purchaseorder.dto;

import jakarta.validation.constraints.NotNull;

public record PurchaseOrderVersionRequest(
        @NotNull Long version
) { }
