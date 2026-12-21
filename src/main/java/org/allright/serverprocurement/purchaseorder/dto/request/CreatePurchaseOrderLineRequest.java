package org.allright.serverprocurement.purchaseorder.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreatePurchaseOrderLineRequest(
        @NotBlank String sku,
        @NotNull @Positive Integer quantity
) { }
