package org.allright.serverprocurement.vendor.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;

class VendorTest {

    static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-14T10:00:00+09:00");

    @Nested
    @DisplayName("등록 (create)")
    class Create {

        @Test
        @DisplayName("입력값을 담고 활성 상태로 만든다")
        void create() {
            Vendor vendor = Vendor.create("VD-002", "만도오토", "경기도 평택시", "김대리",
                    "02-000-0000", "월말 마감 익월 30일", NOW);

            assertThat(vendor.getCode()).isEqualTo("VD-002");
            assertThat(vendor.getName()).isEqualTo("만도오토");
            assertThat(vendor.getAddress()).isEqualTo("경기도 평택시");
            assertThat(vendor.getContactPerson()).isEqualTo("김대리");
            assertThat(vendor.getPhone()).isEqualTo("02-000-0000");
            assertThat(vendor.getPaymentTerms()).isEqualTo("월말 마감 익월 30일");
            assertThat(vendor.isActive()).isTrue();
            assertThat(vendor.getCreatedAt()).isEqualTo(NOW);
            assertThat(vendor.getUpdatedAt()).isEqualTo(NOW);
        }

        @Test
        @DisplayName("담당자와 결제 조건은 비워도 된다")
        void optionalFields() {
            Vendor vendor = Vendor.create("VD-003", "한빛부품", "서울", null, "02-111-1111", null, NOW);

            assertThat(vendor.getContactPerson()).isNull();
            assertThat(vendor.getPaymentTerms()).isNull();
            assertThat(vendor.isActive()).isTrue();
        }
    }
}