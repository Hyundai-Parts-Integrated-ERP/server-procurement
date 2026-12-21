package org.allright.serverprocurement.purchaseorder.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import org.allright.serverprocurement.global.util.Hashes;

import java.time.LocalDate;
import java.util.List;

public record CreatePurchaseOrderRequest(
        @NotBlank String vendorCode,
        @NotBlank String warehouseCode,
        LocalDate expectedDate,
        @Size(max = 500) String memo,
        Boolean confirm,
        @NotEmpty List<@Valid CreatePurchaseOrderLineRequest> lines
) {
    public String sha256() {
        return Hashes.sha256(toString());
    }
}
