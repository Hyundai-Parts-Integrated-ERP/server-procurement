package org.allright.serverprocurement.vendor.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

@Entity
@Table(name = "vendors")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Vendor {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 10)
    private String code;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(nullable = false)
    private String address;

    @Column(length = 50)
    private String contactPerson;

    @Column(nullable = false, length = 50)
    private String phone;

    private String paymentTerms;

    @Column(nullable = false)
    private boolean active;

    @Version
    private Long version;

    @Column(nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(nullable = false)
    private OffsetDateTime updatedAt;

    @Builder
    private Vendor(String code, String name, String phone, String address, String paymentTerms,
                   String contactPerson, boolean active, OffsetDateTime at) {
        this.code = code;
        this.name = name;
        this.phone = phone;
        this.address = address;
        this.paymentTerms = paymentTerms;
        this.contactPerson = contactPerson;
        this.active = active;
        this.createdAt = at;
        this.updatedAt = at;
    }

    public static Vendor create(String code, String name, String address, String contactPerson,
                                String phone, String paymentTerms, OffsetDateTime now) {
        return Vendor.builder()
                .code(code)
                .name(name)
                .address(address)
                .contactPerson(contactPerson)
                .phone(phone)
                .paymentTerms(paymentTerms)
                .active(true)
                .at(now)
                .build();
    }

    public void update(String name, String address, String contactPerson, String phone,
                         String paymentTerms, OffsetDateTime now) {
        this.name = name;
        this.address = address;
        this.contactPerson = contactPerson;
        this.phone = phone;
        this.paymentTerms = paymentTerms;
        this.updatedAt = now;
    }

    public void changeStatus(boolean active, OffsetDateTime now) {
        this.active = active;
        this.updatedAt = now;
    }
}
