package org.allright.serverprocurement.vendor.dto;

import jakarta.validation.constraints.NotNull;

public record ChangeVendorStatusRequest(
        @NotNull Boolean active,
        @NotNull Long version
) {
}
