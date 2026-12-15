package org.allright.serverprocurement.vendor.dto;

// request DTO와 Specs 간 중간 연결다리
public record VendorSearchCriteria(
        String keyword,
        Boolean active
) { }
