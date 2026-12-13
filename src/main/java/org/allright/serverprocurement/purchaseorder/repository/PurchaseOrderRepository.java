package org.allright.serverprocurement.purchaseorder.repository;

import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long> {
    boolean existsByPoNumber(String poNumber);
    Optional<PurchaseOrder> findByIdempotencyKey(String key);
    Optional<PurchaseOrder> findTopByPoNumberStartingWithOrderByPoNumberDesc(String prefix);
}
