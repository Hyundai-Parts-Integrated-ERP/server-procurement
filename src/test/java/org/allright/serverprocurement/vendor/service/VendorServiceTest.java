package org.allright.serverprocurement.vendor.service;

import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.vendor.domain.Vendor;
import org.allright.serverprocurement.vendor.dto.CreateVendorRequest;
import org.allright.serverprocurement.vendor.dto.VendorResponse;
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

import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VendorServiceTest {

    static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-14T10:00:00+09:00");

    @Mock
    VendorRepository vendorRepository;

    VendorService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW.toInstant(), ZoneId.of("Asia/Seoul"));
        service = new VendorService(vendorRepository, clock);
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
}