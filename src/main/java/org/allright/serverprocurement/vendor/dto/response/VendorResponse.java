package org.allright.serverprocurement.vendor.dto.response;

import lombok.Builder;
import org.allright.serverprocurement.vendor.domain.Vendor;

@Builder
public record VendorResponse(
        String code,
        String name,
        String address,
        String contactPerson,
        String phone,
        String paymentTerms,
        boolean active,
        Long version
) {
    public static VendorResponse from(Vendor vendor) {
        return VendorResponse.builder()
                .code(vendor.getCode())
                .name(vendor.getName())
                .address(vendor.getAddress())
                .contactPerson(vendor.getContactPerson())
                .phone(vendor.getPhone())
                .paymentTerms(vendor.getPaymentTerms())
                .active(vendor.isActive())
                .version(vendor.getVersion())
                .build();
    }
}
