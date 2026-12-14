package org.allright.serverprocurement.vendor.repository;

import org.allright.serverprocurement.vendor.domain.Vendor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface VendorRepository extends JpaRepository<Vendor, Long> {
    Optional<Vendor> findByCode(String code);
    boolean existsByCode(String code);
}
