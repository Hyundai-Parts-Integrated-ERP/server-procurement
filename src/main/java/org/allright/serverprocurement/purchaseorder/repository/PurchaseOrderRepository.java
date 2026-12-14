package org.allright.serverprocurement.purchaseorder.repository;

import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrder;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.LocalDate;
import java.util.Optional;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, Long>,
        JpaSpecificationExecutor<PurchaseOrder> {

    // EntityGraph(): 보통의 JPA에서 연관관계를 맺을 때 최적화를 위해 FetchType.LAZY를 사용한다.
    // 그러나 이는 N+1 문제를 야기하기 쉽다.
    // 이 어노테이션을 달아주면 조회할 때 연관된 정보도 한꺼번에 묶어서 가져오도록 한다.
    @EntityGraph(attributePaths = {"lines"})
    Optional<PurchaseOrder> findByPoNumber(String poNumber);
    boolean existsByPoNumber(String poNumber);

    Optional<PurchaseOrder> findByIdempotencyKey(String key);
    Optional<PurchaseOrder> findTopByPoNumberStartingWithOrderByPoNumberDesc(String prefix);

    long countByStatus(PurchaseOrderStatus status);
    long countByStatusNot(PurchaseOrderStatus status);
    long countByStatusAndExpectedDateBefore(PurchaseOrderStatus status, LocalDate date);
}
