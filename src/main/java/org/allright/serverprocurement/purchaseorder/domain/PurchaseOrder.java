package org.allright.serverprocurement.purchaseorder.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.allright.serverprocurement.vendor.domain.Vendor;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

@Entity
@Table(name = "purchase_orders")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PurchaseOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false, length = 20)
    private String poNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vendor_id")
    private Vendor vendor;

    @Column(nullable = false, length = 10)
    private String vendorCode;

    @Column(nullable = false, length = 50)
    private String vendorName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PurchaseOrderStatus status = PurchaseOrderStatus.DRAFT;

    @Column(nullable = false, length = 30)
    private String warehouseCode;

    @Column(nullable = false, length = 100)
    private String warehouseName;

    private LocalDate expectedDate;

    @OneToMany(mappedBy = "purchaseOrder", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNo ASC")
    private List<PurchaseOrderLine> lines = new ArrayList<>();

    @Column(nullable = false)
    private int lineCount;

    @Column(nullable = false)
    private int totalQuantity;

    @Column(nullable = false)
    private int totalAmount;

    @Column(nullable = false, length = 20)
    private String createdBy;

    @Column(nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(length = 20)
    private String confirmedBy;

    private OffsetDateTime confirmedAt;

    @Column(length = 20)
    private String receivedBy;

    private OffsetDateTime receivedAt;

    @Column(length = 20)
    private String canceledBy;

    private OffsetDateTime canceledAt;

    private String cancelReason;

    @Column(length = 500)
    private String note;

    @Version
    private Long version;

    @Column(nullable = false)
    private OffsetDateTime updatedAt;

    @Builder
    private PurchaseOrder(String poNumber, Vendor vendor, String warehouseCode,
                          String warehouseName, PurchaseOrderStatus status, LocalDate expectedDate,
                          String note, String createdBy, OffsetDateTime createdAt, String confirmedBy,
                          OffsetDateTime confirmedAt, String receivedBy, OffsetDateTime receivedAt,
                          String canceledBy, OffsetDateTime canceledAt, String cancelReason,
                          List<PurchaseOrderLine> lines) {
        this.poNumber = poNumber;
        this.vendor = vendor;
        this.vendorCode = vendor.getCode();
        this.vendorName = vendor.getName();
        this.warehouseCode = warehouseCode;
        this.warehouseName = warehouseName;
        this.status = status;
        this.expectedDate = expectedDate;
        this.note = note;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
        this.confirmedBy = confirmedBy;
        this.confirmedAt = confirmedAt;
        this.receivedBy = receivedBy;
        this.receivedAt = receivedAt;
        this.canceledBy = canceledBy;
        this.canceledAt = canceledAt;
        this.cancelReason = cancelReason;
        this.updatedAt = Stream.of(createdAt, confirmedAt, receivedAt, canceledAt)
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElse(createdAt);

        lines.forEach(this::attach);
    }

    private void attach(PurchaseOrderLine line) {
        line.assignTo(this);
        this.lines.add(line);
        this.lineCount = this.lines.size();
        this.totalQuantity += line.getQuantity();
        this.totalAmount += line.getLineAmount();
    }
}
