package org.allright.serverprocurement.vendor.dto.request;

import jakarta.validation.constraints.Size;

public record VendorSearchRequest(
        @Size(max = 20) String keyword,
        Boolean active      // null이면 전체 조회가 될 수 있게끔 boolean대신 Boolean 사용
) { }
