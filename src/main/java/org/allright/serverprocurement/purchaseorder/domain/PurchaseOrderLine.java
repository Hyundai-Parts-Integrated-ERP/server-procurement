package org.allright.serverprocurement.purchaseorder.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

@Entity
@Table(name = "purchase_order_lines")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PurchaseOrderLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_order_id")
    private PurchaseOrder purchaseOrder;

    @Column(nullable = false)
    private int lineNo;

    @Column(nullable = false, length = 50)
    private String sku;

    @Column(nullable = false, length = 100)
    private String itemName;

    @Column(nullable = false, length = 10)
    private String unit;

    @Column(nullable = false)
    private int quantity;

    @Column(nullable = false)
    private int receivedQuantity;

    @Column(nullable = false)
    private int unitPrice;

    @Column(nullable = false)
    private int lineAmount;

    @Column(nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(nullable = false)
    private OffsetDateTime updatedAt;


    @Builder
    private PurchaseOrderLine(int lineNo, String sku, String itemName, String unit, int quantity,
                              int receivedQuantity, int unitPrice, OffsetDateTime at) {
        this.lineNo = lineNo;
        this.sku = sku;
        this.itemName = itemName;
        this.unit = unit;
        this.quantity = quantity;
        this.receivedQuantity = receivedQuantity;
        this.unitPrice = unitPrice;
        this.lineAmount = unitPrice * quantity;
        this.createdAt = at;
        this.updatedAt = at;
    }

    void assignTo(PurchaseOrder purchaseOrder) {
        this.purchaseOrder = purchaseOrder;
    }

    public int getRemainingQuantity() {
        return quantity - receivedQuantity;
    }

    void receiveAll(OffsetDateTime now) {
        this.receivedQuantity = this.quantity;
        this.updatedAt = now;
    }
}
