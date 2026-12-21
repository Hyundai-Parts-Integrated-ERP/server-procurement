package org.allright.serverprocurement.vendor.controller;

import lombok.RequiredArgsConstructor;
import org.allright.serverprocurement.global.auth.AuthHeaders;
import org.allright.serverprocurement.global.auth.ProcurementPermission;
import org.allright.serverprocurement.global.dto.PageResponse;
import org.allright.serverprocurement.vendor.controller.docs.VendorControllerDocs;
import org.allright.serverprocurement.vendor.dto.request.ChangeVendorStatusRequest;
import org.allright.serverprocurement.vendor.dto.request.CreateVendorRequest;
import org.allright.serverprocurement.vendor.dto.request.UpdateVendorRequest;
import org.allright.serverprocurement.vendor.dto.request.VendorSearchRequest;
import org.allright.serverprocurement.vendor.dto.response.VendorResponse;
import org.allright.serverprocurement.vendor.dto.response.VendorSummaryResponse;
import org.allright.serverprocurement.vendor.service.VendorService;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/procurement/vendors")
public class VendorController implements VendorControllerDocs {

    private final VendorService vendorService;

    @Override
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public VendorResponse createVendor(
            @RequestHeader(AuthHeaders.ROLE) String role,
            @RequestHeader(AuthHeaders.EMPLOYEE_NUMBER) String employeeNumber,
            @RequestBody CreateVendorRequest req
    ) {
        ProcurementPermission.requireHqManager(role);
        return vendorService.createVendor(employeeNumber, req);
    }

    @Override
    @GetMapping
    public PageResponse<VendorSummaryResponse> getVendors(
            @RequestHeader(AuthHeaders.ROLE) String role,
            @ModelAttribute VendorSearchRequest searchRequest,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable
    ) {
        ProcurementPermission.requireHq(role);
        return vendorService.getVendors(searchRequest, pageable);
    }

    @Override
    @GetMapping("/{code}")
    public VendorResponse getVendor(
            @RequestHeader(AuthHeaders.ROLE) String role,
            @PathVariable String code
    ) {
        ProcurementPermission.requireHq(role);
        return vendorService.getVendor(code);
    }

    @Override
    @PutMapping("/{code}")
    public VendorResponse modifyVendor(
            @RequestHeader(AuthHeaders.ROLE) String role,
            @RequestHeader(AuthHeaders.EMPLOYEE_NUMBER) String employeeNumber,
            @PathVariable String code,
            @RequestBody UpdateVendorRequest req
    ) {
        ProcurementPermission.requireHqManager(role);
        return vendorService.modifyVendor(employeeNumber, code, req);
    }

    @Override
    @PatchMapping("/{code}/active")
    public VendorResponse changeVendorStatus(
            @RequestHeader(AuthHeaders.ROLE) String role,
            @RequestHeader(AuthHeaders.EMPLOYEE_NUMBER) String employeeNumber,
            @PathVariable String code,
            @RequestBody ChangeVendorStatusRequest req
    ) {
        ProcurementPermission.requireHqManager(role);
        return vendorService.changeVendorStatus(employeeNumber, code, req);
    }
}
