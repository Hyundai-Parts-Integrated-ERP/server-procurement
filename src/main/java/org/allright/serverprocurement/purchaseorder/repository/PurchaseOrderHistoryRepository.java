package org.allright.serverprocurement.purchaseorder.repository;

import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderHistory;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PurchaseOrderHistoryRepository extends JpaRepository<PurchaseOrderHistory, Long> {
}
