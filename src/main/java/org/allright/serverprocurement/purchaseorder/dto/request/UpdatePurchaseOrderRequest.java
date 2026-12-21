package org.allright.serverprocurement.purchaseorder.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record UpdatePurchaseOrderRequest(
        @NotBlank String vendorCode,
        @NotBlank String warehouseCode,
        LocalDate expectedDate,
        @Size(max = 500) String memo,
        @NotNull Long version,
        @NotEmpty List<@Valid CreatePurchaseOrderLineRequest> lines
) { }
