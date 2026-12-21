package org.allright.serverprocurement.purchaseorder.repository;

import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrder;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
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

    // 상태별 건수
    // 메서드 이름으로는 GROUP BY를 만들 수 없으므로 JPQL 사용
    @Query("select p.status as status, count(p) as total from PurchaseOrder p group by p.status")
    List<StatusCount> countGroupByStatus();

    // 7일 이내 도착 예정, 양 끝값 포함
    long countByStatusAndExpectedDateBetween(PurchaseOrderStatus status,
                                             LocalDate from, LocalDate to);

    // 지연 목록
    // 개수와 정렬은 Pageable로 넘긴다.
    List<PurchaseOrder> findByStatusAndExpectedDateBefore(
            PurchaseOrderStatus status, LocalDate date, Pageable pageable);

    interface StatusCount {
        PurchaseOrderStatus getStatus();
        long getTotal();
    }

    // getVendors()에 사용: 공급사 별 status == confirmed 인 PO COUNT를 센다.
    // JPQL은 무엇을 조회할지 적는 쿼리 언어이고, EntityGraph는 연관된 엔티티를 함께 가져오라는 표시이다.
    @Query("""
            select po.vendor.id as vendorId, count(po) as count
            from PurchaseOrder po
            where po.vendor.id in :vendorIds and po.status = :status
            group by po.vendor.id
            """)
    List<VendorPoCount> countByVendorIdsAndStatus(
            @Param("vendorIds") Collection<Long> vendorIds,
            @Param("status") PurchaseOrderStatus status
    );

    interface VendorPoCount {
        long getVendorId();
        long getCount();
    }
}
