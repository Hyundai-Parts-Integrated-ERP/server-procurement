package org.allright.serverprocurement.purchaseorder.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CancelPurchaseOrderRequest(
        @NotNull Long version,
        @NotBlank @Size(max = 255) String reason
) { }
