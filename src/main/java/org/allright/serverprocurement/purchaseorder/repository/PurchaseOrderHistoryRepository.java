package org.allright.serverprocurement.purchaseorder.repository;

import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PurchaseOrderHistoryRepository extends JpaRepository<PurchaseOrderHistory, Long> {
    List<PurchaseOrderHistory> findTop5ByPerformedByOrderByPerformedAtDescIdDesc(String performedBy);
}
