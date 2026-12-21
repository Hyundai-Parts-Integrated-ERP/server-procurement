package org.allright.serverprocurement.vendor.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateVendorRequest(
        @NotBlank @Size(max = 50) String name,
        @NotBlank @Size(max = 255) String address,
        @Size(max = 50) String contactPerson,
        @NotBlank @Size(max = 50) String phone,
        @Size(max = 255) String paymentTerms,
        @NotNull Long version
) { }
