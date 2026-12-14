package org.allright.serverprocurement.vendor.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateVendorRequest(
        @NotBlank @Size(max = 10) String code,
        @NotBlank @Size(max = 50) String name,
        @NotBlank @Size(max = 255) String address,
        @Size(max = 50) String contactPerson,
        @NotBlank @Size(max = 50) String phone,
        @Size(max = 255) String paymentTerms
) { }
