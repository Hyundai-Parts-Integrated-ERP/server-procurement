package org.allright.serverprocurement.vendor.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.vendor.domain.Vendor;
import org.allright.serverprocurement.vendor.dto.CreateVendorRequest;
import org.allright.serverprocurement.vendor.dto.VendorResponse;
import org.allright.serverprocurement.vendor.exception.VendorErrorCode;
import org.allright.serverprocurement.vendor.repository.VendorRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class VendorService {

    private final VendorRepository vendorRepository;

    private final Clock clock;

    @Transactional
    public VendorResponse createVendor(
            String employeeNumber, CreateVendorRequest req) {
        if (vendorRepository.existsByCode(req.code())) {
            throw new BusinessException(VendorErrorCode.DUPLICATE_VENDOR_CODE);
        }

        OffsetDateTime now = OffsetDateTime.now(clock);
        Vendor vendor = Vendor.create(req.code(), req.name(), req.address(),
                req.contactPerson(), req.phone(), req.paymentTerms(), now);

        Vendor saved;
        try {
            saved = vendorRepository.saveAndFlush(vendor);
        } catch(DataIntegrityViolationException e) {
            throw new BusinessException(VendorErrorCode.DUPLICATE_VENDOR_CODE, e);
        }

        log.info("공급사 등록 성공 employeeNumber={} vendorCode={} version={}",
                employeeNumber, saved.getCode(), saved.getVersion());
        return VendorResponse.from(saved);
    }
}
