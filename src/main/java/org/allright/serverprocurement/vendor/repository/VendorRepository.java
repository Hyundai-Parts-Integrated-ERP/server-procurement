package org.allright.serverprocurement.vendor.repository;

import org.allright.serverprocurement.vendor.domain.Vendor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface VendorRepository extends JpaRepository<Vendor, Long>,
        JpaSpecificationExecutor<Vendor> {
    Optional<Vendor> findByCode(String code);
    boolean existsByCode(String code);
}
