package org.allright.serverprocurement.vendor.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.allright.serverprocurement.global.dto.PageResponse;
import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.global.exception.CommonErrorCode;
import org.allright.serverprocurement.global.exception.ErrorResponse;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderStatus;
import org.allright.serverprocurement.purchaseorder.repository.PurchaseOrderRepository;
import org.allright.serverprocurement.vendor.domain.Vendor;
import org.allright.serverprocurement.vendor.dto.*;
import org.allright.serverprocurement.vendor.dto.request.ChangeVendorStatusRequest;
import org.allright.serverprocurement.vendor.dto.request.CreateVendorRequest;
import org.allright.serverprocurement.vendor.dto.request.UpdateVendorRequest;
import org.allright.serverprocurement.vendor.dto.request.VendorSearchRequest;
import org.allright.serverprocurement.vendor.dto.response.VendorResponse;
import org.allright.serverprocurement.vendor.dto.response.VendorSummaryResponse;
import org.allright.serverprocurement.vendor.exception.VendorErrorCode;
import org.allright.serverprocurement.vendor.repository.VendorRepository;
import org.allright.serverprocurement.vendor.repository.VendorSpecs;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class VendorService {

    private static final Set<String> SORTABLE_FIELDS =
            Set.of("createdAt", "code", "name", "active");

    private final VendorRepository vendorRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;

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

    @Transactional(readOnly = true)
    public PageResponse<VendorSummaryResponse> getVendors(
            VendorSearchRequest searchRequest, Pageable pageable) {

        validateSort(pageable.getSort());

        // 정렬 값이 같은 행의 순서를 id로 고정한다.
        // id는 허용 필드가 아니므로 클라이언트 정렬과 겹치지 않는다.
        Pageable stablePageable = PageRequest.of(
                pageable.getPageNumber(),
                pageable.getPageSize(),
                pageable.getSort().and(Sort.by("id"))
        );

        Page<Vendor> vendors = vendorRepository
                .findAll(VendorSpecs.search(toCriteria(searchRequest)), stablePageable);

        Map<Long, Long> confirmedCounts = countConfirmed(vendors.getContent());

        return PageResponse.from(vendors.map( vendor ->
                VendorSummaryResponse.of(vendor, confirmedCounts.getOrDefault(vendor.getId(), 0L))));
    }

    @Transactional(readOnly = true)
    public VendorResponse getVendor(String code) {
        Vendor vendor = vendorRepository.findByCode(code)
                .orElseThrow(() -> new BusinessException(VendorErrorCode.VENDOR_NOT_FOUND));

        return VendorResponse.from(vendor);
    }

    @Transactional
    public VendorResponse modifyVendor(String employeeNumber, String code, UpdateVendorRequest req) {
        Vendor vendor = vendorRepository.findByCode(code)
                .orElseThrow(() -> new BusinessException(VendorErrorCode.VENDOR_NOT_FOUND));

        if (!Objects.equals(vendor.getVersion(), req.version())) {
            throw new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION);
        }

        OffsetDateTime now = OffsetDateTime.now(clock);
        vendor.update(req.name(), req.address(), req.contactPerson(), req.phone(), req.paymentTerms(),
                now);

        Vendor saved = vendorRepository.saveAndFlush(vendor);
        log.info("공급사 수정 성공 employeeNumber={} vendorCode={} version={}",
                employeeNumber, saved.getCode(), saved.getVersion());

        return VendorResponse.from(saved);
    }

    @Transactional
    public VendorResponse changeVendorStatus(String employeeNumber, String code,
                                             ChangeVendorStatusRequest req) {
        Vendor vendor = vendorRepository.findByCode(code)
                .orElseThrow(() -> new BusinessException(VendorErrorCode.VENDOR_NOT_FOUND));

        // 이미 같은 상태면 바로 반환
        if (vendor.isActive() == req.active()) {
            return VendorResponse.from(vendor);
        }

        if (!Objects.equals(vendor.getVersion(), req.version())) {
            throw new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION);
        }

        OffsetDateTime now = OffsetDateTime.now(clock);
        vendor.changeStatus(req.active(), now);

        Vendor saved = vendorRepository.saveAndFlush(vendor);
        log.info("공급사 상태 변경 성공 employeeNumber={} vendorCode={} status={} version={}",
                employeeNumber, saved.getCode(), saved.isActive(), saved.getVersion());

        return VendorResponse.from(saved);
    }

    private void validateSort(Sort sort) {
        for (Sort.Order order : sort) {
            if (!SORTABLE_FIELDS.contains(order.getProperty())) {
                throw validationError("sort", "정렬할 수 없는 항목입니다: " + order.getProperty());
            }
        }
    }

    private static BusinessException validationError(String field, String reason) {
        return new BusinessException(CommonErrorCode.VALIDATION_ERROR,
                List.of(new ErrorResponse.FieldViolation(field, reason)));
    }

    private VendorSearchCriteria toCriteria(VendorSearchRequest req) {
        return new VendorSearchCriteria(req.keyword(), req.active());
    }

    private Map<Long, Long> countConfirmed(List<Vendor> vendors) {
        if (vendors.isEmpty()) return Map.of();

        List<Long> ids = vendors.stream()
                .map(Vendor::getId)
                .toList();

        return purchaseOrderRepository
                .countByVendorIdsAndStatus(ids, PurchaseOrderStatus.CONFIRMED).stream()
                .collect(Collectors.toMap(
                        PurchaseOrderRepository.VendorPoCount::getVendorId,
                        PurchaseOrderRepository.VendorPoCount::getCount)
                );
    }
}
