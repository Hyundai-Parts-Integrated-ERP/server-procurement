package org.allright.serverprocurement.purchaseorder.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "purchase_order_histories")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PurchaseOrderHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_order_id", updatable = false)
    private PurchaseOrder purchaseOrder;

    @Column(nullable = false, length = 20, updatable = false)
    private String poNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private PurchaseOrderAction action;

    @Enumerated(EnumType.STRING)
    @Column(length = 20, updatable = false)
    private PurchaseOrderStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private PurchaseOrderStatus toStatus;

    @Column(updatable = false)
    private Integer receiptNo;      // 멱등 키 - PO_RECEIPT:{poNumber}:{receiptNo}

    @Column(updatable = false)
    private LocalDate receivedDate;

    @Column(nullable = false, length = 20, updatable = false)
    private String performedBy;

    @Column(nullable = false, updatable = false)
    private OffsetDateTime performedAt;

    @Column(length = 500, updatable = false)
    private String note;

    // ElementCollection: 해당 필드가 엔티티 목록이 아닌 값 타입(@Embeddable)이라고 명시
    //      컬렉션에 원소 하나만 추가하거나 바꿔도 그 부모의 원소를 전부 지우고 다시 넣는 방식을 사용한다.
    //      자주 바뀌는 컬렉션에는 사용하지 않지만, 이런 histories 같은 append-only 구조에서는 사용할 수 있다.
    //      해당 테이블의 이력에 따라 저장/삭제되며 따로 cascade를 작성하지 않아도 주기를 함께한다.
    // CollectionTable: 원소들을 저장할 테이블 이름과 그 테이블에서 부모를 가리키는 컬럼을 정한다.
    // OrderBy: 해당 필드를 불러올 때, SQL에 ORDER BY [지정된 쿼리]를 붙인다.
    @ElementCollection
    @CollectionTable(name = "purchase_order_history_lines",
            joinColumns = @JoinColumn(name = "history_id"))
    @OrderBy("lineNo ASC")
    private List<PurchaseOrderHistoryLine> lines = new ArrayList<>();

    static PurchaseOrderHistory of(PurchaseOrder purchaseOrder, PurchaseOrderAction action,
                                   PurchaseOrderStatus fromStatus, PurchaseOrderStatus toStatus,
                                   String performedBy, OffsetDateTime performedAt, String note) {
        PurchaseOrderHistory history = new PurchaseOrderHistory();
        history.purchaseOrder = purchaseOrder;
        history.poNumber = purchaseOrder.getPoNumber();
        history.action = action;
        history.fromStatus = fromStatus;
        history.toStatus = toStatus;
        history.performedBy = performedBy;
        history.performedAt = performedAt;
        history.note = note;
        return history;
    }

    static PurchaseOrderHistory receipt(PurchaseOrder purchaseOrder, PurchaseOrderStatus fromStatus,
                                        PurchaseOrderStatus toStatus, int receiptNo, LocalDate receivedDate,
                                        String performedBy, OffsetDateTime performedAt, String note,
                                        List<PurchaseOrderHistoryLine> lines) {
        PurchaseOrderHistory history = of(purchaseOrder, PurchaseOrderAction.RECEIVED, fromStatus, toStatus,
                performedBy, performedAt, note);

        history.receiptNo = receiptNo;
        history.receivedDate = receivedDate;
        history.lines.addAll(lines);
        return history;
    }
}
