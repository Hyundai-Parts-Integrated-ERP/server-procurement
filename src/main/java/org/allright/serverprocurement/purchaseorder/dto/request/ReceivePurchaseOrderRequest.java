package org.allright.serverprocurement.purchaseorder.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record ReceivePurchaseOrderRequest(
        @NotNull LocalDate receivedDate,
        @Size(max = 500) String memo,
        @NotEmpty List<@Valid ReceivePurchaseOrderLineRequest> lines,
        @NotNull Long version
) { }
