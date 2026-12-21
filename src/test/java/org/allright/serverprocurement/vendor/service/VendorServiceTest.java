package org.allright.serverprocurement.vendor.service;

import org.allright.serverprocurement.global.dto.PageResponse;
import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.global.exception.CommonErrorCode;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderStatus;
import org.allright.serverprocurement.purchaseorder.repository.PurchaseOrderRepository;
import org.allright.serverprocurement.vendor.domain.Vendor;
import org.allright.serverprocurement.vendor.dto.request.ChangeVendorStatusRequest;
import org.allright.serverprocurement.vendor.dto.request.CreateVendorRequest;
import org.allright.serverprocurement.vendor.dto.request.UpdateVendorRequest;
import org.allright.serverprocurement.vendor.dto.request.VendorSearchRequest;
import org.allright.serverprocurement.vendor.dto.response.VendorResponse;
import org.allright.serverprocurement.vendor.dto.response.VendorSummaryResponse;
import org.allright.serverprocurement.vendor.exception.VendorErrorCode;
import org.allright.serverprocurement.vendor.repository.VendorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.assertj.core.api.BDDAssertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VendorServiceTest {

    static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-14T10:00:00+09:00");

    @Mock
    VendorRepository vendorRepository;

    @Mock
    PurchaseOrderRepository purchaseOrderRepository;

    VendorService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.toInstant(), ZoneId.of("Asia/Seoul"));
        service = new VendorService(vendorRepository, purchaseOrderRepository, clock);
    }

    static CreateVendorRequest request() {
        return new CreateVendorRequest("VD-002", "만도오토", "경기도 평택시", "김대리",
                "02-000-0000", "월말 마감 익월 30일");
    }

    @Nested
    @DisplayName("등록")
    class Create {

        @Test
        @DisplayName("활성 공급사로 저장하고 결과를 반환한다")
        void create() {
            when(vendorRepository.existsByCode("VD-002")).thenReturn(false);
            when(vendorRepository.saveAndFlush(any(Vendor.class))).thenAnswer(inv -> inv.getArgument(0));

            VendorResponse res = service.createVendor("HQ001", request());

            ArgumentCaptor<Vendor> captor = ArgumentCaptor.forClass(Vendor.class);
            verify(vendorRepository).saveAndFlush(captor.capture());
            Vendor saved = captor.getValue();

            assertThat(saved.getCode()).isEqualTo("VD-002");
            assertThat(saved.getAddress()).isEqualTo("경기도 평택시");
            assertThat(saved.isActive()).isTrue();
            assertThat(saved.getCreatedAt()).isEqualTo(NOW);

            assertThat(res.code()).isEqualTo("VD-002");
            assertThat(res.name()).isEqualTo("만도오토");
            assertThat(res.active()).isTrue();
        }

        @Test
        @DisplayName("이미 있는 코드면 DUPLICATE_VENDOR_CODE이고 저장하지 않는다")
        void duplicate() {
            when(vendorRepository.existsByCode("VD-002")).thenReturn(true);

            assertThatThrownBy(() -> service.createVendor("HQ001", request()))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(VendorErrorCode.DUPLICATE_VENDOR_CODE));
            verify(vendorRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("동시에 같은 코드로 저장되어 unique 위반이 나도 DUPLICATE_VENDOR_CODE")
        void concurrentDuplicate() {
            when(vendorRepository.existsByCode("VD-002")).thenReturn(false);
            DataIntegrityViolationException cause = new DataIntegrityViolationException("uk_vendors_code");
            when(vendorRepository.saveAndFlush(any(Vendor.class))).thenThrow(cause);

            assertThatThrownBy(() -> service.createVendor("HQ001", request()))
                    .isInstanceOfSatisfying(BusinessException.class, e -> {
                        assertThat(e.getErrorCode()).isEqualTo(VendorErrorCode.DUPLICATE_VENDOR_CODE);
                        assertThat(e.getCause()).isSameAs(cause);
                    });
        }
    }

    @Nested
    @DisplayName("목록 조회")
    class Search {

        static final VendorSearchRequest EMPTY = new VendorSearchRequest(null, null);
        static final Pageable LATEST = PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt"));

        static Vendor vendor(long id, String code, String name) {
            Vendor vendor = Vendor.builder()
                    .code(code).name(name).phone("02-000-0000").address("서울")
                    .active(true).at(NOW).build();
            ReflectionTestUtils.setField(vendor, "id", id);
            return vendor;
        }

        static PurchaseOrderRepository.VendorPoCount count(long vendorId, long count) {
            return new PurchaseOrderRepository.VendorPoCount() {
                public long getVendorId() { return vendorId; }
                public long getCount() { return count; }
            };
        }

        @SuppressWarnings("unchecked")
        void stubFindAll(List<Vendor> content) {
            when(vendorRepository.findAll(any(Specification.class), any(Pageable.class)))
                    .thenAnswer(inv -> new PageImpl<>(content, inv.getArgument(1), content.size()));
        }

        @Test
        @DisplayName("공급사별 확정 PO 건수를 담고, 확정 PO가 없으면 0이다")
        void mapsConfirmedCount() {
            stubFindAll(List.of(vendor(1L, "VD-001", "현대부품"), vendor(2L, "VD-002", "만도오토")));
            when(purchaseOrderRepository.countByVendorIdsAndStatus(List.of(1L, 2L), PurchaseOrderStatus.CONFIRMED))
                    .thenReturn(List.of(count(1L, 3L)));   // 2번 공급사는 결과에 없음

            PageResponse<VendorSummaryResponse> res = service.getVendors(EMPTY, LATEST);

            assertThat(res.content())
                    .extracting(VendorSummaryResponse::code, VendorSummaryResponse::statusConfirmedCount)
                    .containsExactly(tuple("VD-001", 3L), tuple("VD-002", 0L));
            assertThat(res.totalElements()).isEqualTo(2);
        }

        @Test
        @DisplayName("건수는 페이지 공급사 전체를 한 번의 쿼리로 센다")
        void countsInOneQuery() {
            stubFindAll(List.of(vendor(1L, "VD-001", "현대부품"), vendor(2L, "VD-002", "만도오토")));
            when(purchaseOrderRepository.countByVendorIdsAndStatus(any(), any())).thenReturn(List.of());

            service.getVendors(EMPTY, LATEST);

            verify(purchaseOrderRepository, times(1)).countByVendorIdsAndStatus(any(), any());
        }

        @Test
        @DisplayName("결과가 비면 건수 쿼리를 날리지 않는다")
        void emptyPageSkipsCount() {
            stubFindAll(List.of());

            PageResponse<VendorSummaryResponse> res = service.getVendors(EMPTY, LATEST);

            assertThat(res.content()).isEmpty();
            verifyNoInteractions(purchaseOrderRepository);
        }

        @Test
        @DisplayName("요청 정렬 뒤에 id를 덧붙여 순서를 고정한다")
        @SuppressWarnings("unchecked")
        void appendsIdToSort() {
            stubFindAll(List.of());

            service.getVendors(EMPTY, PageRequest.of(1, 50, Sort.by("name")));

            ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
            verify(vendorRepository).findAll(any(Specification.class), captor.capture());
            assertThat(captor.getValue())
                    .isEqualTo(PageRequest.of(1, 50, Sort.by("name").and(Sort.by("id"))));
        }

        @Test
        @DisplayName("정렬할 수 없는 항목이면 VALIDATION_ERROR이고 조회하지 않는다")
        @SuppressWarnings("unchecked")
        void invalidSort() {
            assertThatThrownBy(() -> service.getVendors(EMPTY, PageRequest.of(0, 20, Sort.by("phone"))))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.VALIDATION_ERROR));

            verify(vendorRepository, never()).findAll(any(Specification.class), any(Pageable.class));
            verifyNoInteractions(purchaseOrderRepository);
        }
    }

    @Nested
    @DisplayName("상세 조회")
    class Detail {

        @Test
        @DisplayName("코드로 찾아 응답으로 바꾼다")
        void found() {
            Vendor vendor = Search.vendor(1L, "VD-002", "만도오토");
            when(vendorRepository.findByCode("VD-002")).thenReturn(Optional.of(vendor));

            VendorResponse res = service.getVendor("VD-002");

            assertThat(res.code()).isEqualTo("VD-002");
            assertThat(res.name()).isEqualTo("만도오토");
            assertThat(res.address()).isEqualTo("서울");
            assertThat(res.active()).isTrue();
        }

        @Test
        @DisplayName("없는 코드면 VENDOR_NOT_FOUND")
        void notFound() {
            when(vendorRepository.findByCode("VD-999")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getVendor("VD-999"))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(VendorErrorCode.VENDOR_NOT_FOUND));
        }
    }

    @Nested
    @DisplayName("수정")
    class Modify {

        static final OffsetDateTime CREATED = NOW.minusDays(7);

        Vendor vendor;

        @BeforeEach
        void setUp() {
            vendor = Vendor.builder()
                    .code("VD-002").name("만도오토").address("경기도 평택시").phone("02-000-0000")
                    .contactPerson("김대리").paymentTerms("월말 마감 익월 30일")
                    .active(true).at(CREATED).build();
            ReflectionTestUtils.setField(vendor, "version", 1L);
        }

        static UpdateVendorRequest request(Long version) {
            return new UpdateVendorRequest("만도오토(주)", "경기도 평택시 포승읍", null,
                    "031-000-0000", "익월 말일 지급", version);
        }

        @Test
        @DisplayName("요청 값으로 통째로 바꾸고, 코드 · 활성 여부 · 등록일은 유지한다")
        void modify() {
            when(vendorRepository.findByCode("VD-002")).thenReturn(Optional.of(vendor));
            when(vendorRepository.saveAndFlush(vendor)).thenReturn(vendor);

            VendorResponse res = service.modifyVendor("HQ001", "VD-002", request(1L));

            assertThat(vendor.getName()).isEqualTo("만도오토(주)");
            assertThat(vendor.getAddress()).isEqualTo("경기도 평택시 포승읍");
            assertThat(vendor.getContactPerson()).isNull();          // 보내지 않은 선택 항목은 비워짐
            assertThat(vendor.getPhone()).isEqualTo("031-000-0000");
            assertThat(vendor.getPaymentTerms()).isEqualTo("익월 말일 지급");

            assertThat(vendor.getCode()).isEqualTo("VD-002");
            assertThat(vendor.isActive()).isTrue();
            assertThat(vendor.getCreatedAt()).isEqualTo(CREATED);
            assertThat(vendor.getUpdatedAt()).isEqualTo(NOW);

            assertThat(res.name()).isEqualTo("만도오토(주)");
            verify(vendorRepository).saveAndFlush(vendor);
        }

        @Test
        @DisplayName("없는 코드면 VENDOR_NOT_FOUND이고 저장하지 않는다")
        void notFound() {
            when(vendorRepository.findByCode("VD-999")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.modifyVendor("HQ001", "VD-999", request(1L)))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(VendorErrorCode.VENDOR_NOT_FOUND));
            verify(vendorRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("version이 다르면 CONCURRENT_MODIFICATION이고 값을 바꾸지 않는다")
        void staleVersion() {
            when(vendorRepository.findByCode("VD-002")).thenReturn(Optional.of(vendor));

            assertThatThrownBy(() -> service.modifyVendor("HQ001", "VD-002", request(0L)))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.CONCURRENT_MODIFICATION));

            assertThat(vendor.getName()).isEqualTo("만도오토");
            assertThat(vendor.getUpdatedAt()).isEqualTo(CREATED);
            verify(vendorRepository, never()).saveAndFlush(any());
        }
    }

    @Nested
    @DisplayName("활성 상태 변경")
    class ChangeStatus {

        static final OffsetDateTime CREATED = NOW.minusDays(7);

        Vendor vendor;

        @BeforeEach
        void setUp() {
            vendor = Vendor.builder()
                    .code("VD-002").name("만도오토").address("경기도 평택시").phone("02-000-0000")
                    .active(true).at(CREATED).build();
            ReflectionTestUtils.setField(vendor, "version", 1L);
        }

        @Test
        @DisplayName("비활성으로 바꾸고 수정일을 갱신한다")
        void deactivate() {
            when(vendorRepository.findByCode("VD-002")).thenReturn(Optional.of(vendor));
            when(vendorRepository.saveAndFlush(vendor)).thenReturn(vendor);

            VendorResponse res = service.changeVendorStatus("HQ001", "VD-002",
                    new ChangeVendorStatusRequest(false, 1L));

            assertThat(vendor.isActive()).isFalse();
            assertThat(vendor.getUpdatedAt()).isEqualTo(NOW);
            assertThat(vendor.getCreatedAt()).isEqualTo(CREATED);
            assertThat(vendor.getName()).isEqualTo("만도오토");   // 다른 값은 그대로
            assertThat(res.active()).isFalse();
            verify(vendorRepository).saveAndFlush(vendor);
        }

        @Test
        @DisplayName("비활성 공급사를 다시 활성으로 바꾼다")
        void activate() {
            vendor.changeStatus(false, CREATED);
            when(vendorRepository.findByCode("VD-002")).thenReturn(Optional.of(vendor));
            when(vendorRepository.saveAndFlush(vendor)).thenReturn(vendor);

            VendorResponse res = service.changeVendorStatus("HQ001", "VD-002",
                    new ChangeVendorStatusRequest(true, 1L));

            assertThat(vendor.isActive()).isTrue();
            assertThat(res.active()).isTrue();
        }

        @Test
        @DisplayName("이미 같은 상태면 저장하지 않고 그대로 돌려주며, version이 달라도 409가 아니다")
        void sameStatus() {
            when(vendorRepository.findByCode("VD-002")).thenReturn(Optional.of(vendor));

            VendorResponse res = service.changeVendorStatus("HQ001", "VD-002",
                    new ChangeVendorStatusRequest(true, 0L));   // 예전 version으로 재시도한 상황

            assertThat(res.active()).isTrue();
            assertThat(res.version()).isEqualTo(1L);
            assertThat(vendor.getUpdatedAt()).isEqualTo(CREATED);
            verify(vendorRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("없는 코드면 VENDOR_NOT_FOUND이고 저장하지 않는다")
        void notFound() {
            when(vendorRepository.findByCode("VD-999")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.changeVendorStatus("HQ001", "VD-999",
                    new ChangeVendorStatusRequest(false, 1L)))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(VendorErrorCode.VENDOR_NOT_FOUND));
            verify(vendorRepository, never()).saveAndFlush(any());
        }

        @Test
        @DisplayName("상태를 바꿔야 하는데 version이 다르면 CONCURRENT_MODIFICATION이고 바꾸지 않는다")
        void staleVersion() {
            when(vendorRepository.findByCode("VD-002")).thenReturn(Optional.of(vendor));

            assertThatThrownBy(() -> service.changeVendorStatus("HQ001", "VD-002",
                    new ChangeVendorStatusRequest(false, 0L)))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(CommonErrorCode.CONCURRENT_MODIFICATION));

            assertThat(vendor.isActive()).isTrue();
            verify(vendorRepository, never()).saveAndFlush(any());
        }
    }
}