package org.allright.serverprocurement.purchaseorder.dto.request;

import jakarta.validation.constraints.NotNull;

public record PurchaseOrderVersionRequest(
        @NotNull Long version
) { }
