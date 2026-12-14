package org.allright.serverprocurement.purchaseorder.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record ReceivePurchaseOrderLineRequest(
        @NotNull @Positive Integer lineNo,
        @NotNull @Positive Integer quantity
) { }
