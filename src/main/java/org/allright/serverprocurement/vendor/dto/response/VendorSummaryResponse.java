package org.allright.serverprocurement.vendor.dto.response;

import lombok.Builder;
import org.allright.serverprocurement.vendor.domain.Vendor;

@Builder
public record VendorSummaryResponse(
        String code,
        String name,
        String address,
        String phone,
        String contactPerson,
        boolean active,
        Long version,
        long statusConfirmedCount
) {
    public static VendorSummaryResponse of(Vendor vendor, long confirmedCount) {
        return VendorSummaryResponse.builder()
                .code(vendor.getCode())
                .name(vendor.getName())
                .address(vendor.getAddress())
                .phone(vendor.getPhone())
                .contactPerson(vendor.getContactPerson())
                .active(vendor.isActive())
                .version(vendor.getVersion())
                .statusConfirmedCount(confirmedCount)
                .build();
    }
}
