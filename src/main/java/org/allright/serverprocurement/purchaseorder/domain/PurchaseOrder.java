package org.allright.serverprocurement.purchaseorder.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.purchaseorder.exception.PurchaseOrderErrorCode;
import org.allright.serverprocurement.vendor.domain.Vendor;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;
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

    private LocalDate receivedDate;

    private OffsetDateTime receivedAt;

    @Column(length = 500)
    private String receiveNote;

    @Column(length = 20)
    private String canceledBy;

    private OffsetDateTime canceledAt;

    private String cancelReason;

    @Column(length = 500)
    private String note;

    @OneToMany(mappedBy = "purchaseOrder", cascade = CascadeType.ALL)
    @OrderBy("performedAt ASC, id ASC")
    private List<PurchaseOrderHistory> histories = new ArrayList<>();

    @Column(unique = true, nullable = false, length = 100)
    private String idempotencyKey;

    @Column(nullable = false, length = 64)
    private String requestHash;

    @Version
    private Long version;

    @Column(nullable = false)
    private OffsetDateTime updatedAt;

    @Builder
    private PurchaseOrder(String poNumber, Vendor vendor, String warehouseCode,
                          String warehouseName, PurchaseOrderStatus status, LocalDate expectedDate,
                          String note, String createdBy, OffsetDateTime createdAt, String confirmedBy,
                          OffsetDateTime confirmedAt, String receivedBy, LocalDate receivedDate,
                          OffsetDateTime receivedAt, String canceledBy, OffsetDateTime canceledAt,
                          String cancelReason, String idempotencyKey, String requestHash,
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
        this.receivedDate = receivedDate;
        this.receivedAt = receivedAt;
        this.canceledBy = canceledBy;
        this.canceledAt = canceledAt;
        this.cancelReason = cancelReason;
        this.idempotencyKey = idempotencyKey;
        this.requestHash = requestHash;
        this.updatedAt = Stream.of(createdAt, confirmedAt, receivedAt, canceledAt)
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElse(createdAt);

        lines.forEach(this::attach);
    }

    // 생성은 항상 DRAFT로 시작한다.
    public static PurchaseOrder draft(String poNumber, Vendor vendor, String warehouseCode,
                                      String warehouseName, LocalDate expectedDate, String note,
                                      String createdBy, String idempotencyKey, String requestHash,
                                      OffsetDateTime at) {
        PurchaseOrder purchaseOrder = PurchaseOrder.builder()
                .poNumber(poNumber)
                .vendor(vendor)
                .warehouseCode(warehouseCode)
                .warehouseName(warehouseName)
                .status(PurchaseOrderStatus.DRAFT)
                .expectedDate(expectedDate)
                .note(note)
                .createdBy(createdBy)
                .createdAt(at)
                .idempotencyKey(idempotencyKey)
                .requestHash(requestHash)
                .lines(List.of())
                .build();

        purchaseOrder.record(PurchaseOrderAction.CREATED, null, createdBy, at, note);
        return purchaseOrder;
    }

    // line 번호는 PO 쪽에 책임을 둔다.
    public void addLine(String sku, String itemName, String unit,
                        int unitPrice, int quantity, OffsetDateTime now) {
        if (status != PurchaseOrderStatus.DRAFT) {
            throw new BusinessException(PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION);
        }

        attach(PurchaseOrderLine.builder()
                .lineNo(lines.size() + 1)
                .sku(sku)
                .itemName(itemName)
                .unit(unit)
                .unitPrice(unitPrice)
                .quantity(quantity)
                .receivedQuantity(0)
                .at(now)
                .build());
        this.updatedAt = now;
    }

    // DRAFT -> CONFIRMED
    public void confirm(String confirmedBy, OffsetDateTime now) {
        if (status != PurchaseOrderStatus.DRAFT) {
            throw new BusinessException(PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION);
        }
        if (lines.isEmpty()) {
            throw new BusinessException(PurchaseOrderErrorCode.EMPTY_LINE);
        }

        this.status = PurchaseOrderStatus.CONFIRMED;
        this.confirmedBy = confirmedBy;
        this.confirmedAt = now;
        this.updatedAt = now;

        record(PurchaseOrderAction.CONFIRMED, PurchaseOrderStatus.DRAFT, confirmedBy, now, null);
    }

    private void attach(PurchaseOrderLine line) {
        line.assignTo(this);
        this.lines.add(line);
        this.lineCount = this.lines.size();
        this.totalQuantity += line.getQuantity();
        this.totalAmount += line.getLineAmount();
    }

    public boolean hasSameRequest(String requestHash) {
        return this.requestHash.equals(requestHash);
    }

    public void update(Vendor vendor, String warehouseCode, String warehouseName,
                       LocalDate expectedDate, String note, String modifiedBy, OffsetDateTime now) {
        requireDraft();

        this.vendor = vendor;
        this.vendorCode = vendor.getCode();
        this.vendorName = vendor.getName();
        this.warehouseCode = warehouseCode;
        this.warehouseName = warehouseName;
        this.expectedDate = expectedDate;
        this.note = note;
        this.updatedAt = now;

        record(PurchaseOrderAction.MODIFIED, PurchaseOrderStatus.DRAFT, modifiedBy, now, null);
    }

    public void clearLines(OffsetDateTime now) {
        requireDraft();

        this.lines.clear();     // orphanRemoval = true
        this.lineCount = 0;
        this.totalQuantity = 0;
        this.totalAmount = 0;
        this.updatedAt = now;
    }

    // 수정, 라인 변경, 확정은 DRAFT 에서만 가능하다.
    public void requireDraft() {
        if (status != PurchaseOrderStatus.DRAFT) {
            throw new BusinessException(PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION);
        }
    }

    public void requireCancelable() {
        if (status == PurchaseOrderStatus.RECEIVED || status == PurchaseOrderStatus.CANCELED) {
            throw new BusinessException(PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION);
        }
    }

    public void requireReceivable() {
        if (status != PurchaseOrderStatus.CONFIRMED) {
            throw new BusinessException(PurchaseOrderErrorCode.INVALID_STATUS_TRANSITION);
        }
    }

    public void cancel(String canceledBy, String reason, OffsetDateTime now) {
        requireCancelable();
        PurchaseOrderStatus fromStatus = this.status;

        this.status = PurchaseOrderStatus.CANCELED;
        this.canceledBy = canceledBy;
        this.canceledAt = now;
        this.cancelReason = reason;
        this.updatedAt = now;

        record(PurchaseOrderAction.CANCELED, fromStatus, canceledBy, now, reason);
    }

    public PurchaseOrderHistory receive(String receivedBy, LocalDate receivedDate, String note,
                        Map<Integer, Integer> quantitiesByLineNo, OffsetDateTime now) {
        requireReceivable();
        requireFullReceipt(quantitiesByLineNo);

        List<PurchaseOrderHistoryLine> receiptLines = lines.stream()
                        .map(line -> new PurchaseOrderHistoryLine(
                                line.getLineNo(), line.getSku(), line.getItemName(), line.getRemainingQuantity()))
                        .toList();

        lines.forEach(line -> line.receiveAll(now));
        this.status = PurchaseOrderStatus.RECEIVED;
        this.receivedBy = receivedBy;
        this.receivedAt = now;
        this.receivedDate = receivedDate;
        this.receiveNote = note;
        this.updatedAt = now;

        PurchaseOrderHistory history = PurchaseOrderHistory.receipt(
                this, PurchaseOrderStatus.CONFIRMED, status, 1, receivedDate,
                receivedBy, now, note, receiptLines);
        histories.add(history);
        return history;
    }

    // 모든 라인이 빠짐 없이 남은 수량 그대로 들어왔는지 확인
    // 현재 명세에선 부분 입고는 추가하지 않는다.
    private void requireFullReceipt(Map<Integer, Integer> quantitiesByLineNo) {
        boolean full = quantitiesByLineNo.size() == lines.size()
                && lines.stream().allMatch(line ->
                Objects.equals(quantitiesByLineNo.get(
                        line.getLineNo()), line.getRemainingQuantity()));

        if (!full) {
            throw new BusinessException(PurchaseOrderErrorCode.PARTIAL_RECEIPT_NOT_SUPPORTED);
        }
    }

    private void record(PurchaseOrderAction action, PurchaseOrderStatus fromStatus,
                        String performedBy, OffsetDateTime now, String note) {
        histories.add(PurchaseOrderHistory.of(
                this, action, fromStatus, status, performedBy, now, note));
    }

    // 시드 전용: 이미 채워진 처리 정보를 history에 넣기 위함
    // 지금 시점의 시간이 아닌, 필드에 들어 있는 원래 시간을 그대로 쓴다.
    public void recordSeedHistories() {
        // 처음엔 어느 기록이든 CREATED를 통과
        histories.add(PurchaseOrderHistory.of(this, PurchaseOrderAction.CREATED,
                null, PurchaseOrderStatus.DRAFT, createdBy, createdAt, null));

        // 확정 시각이 있을 때는 CONFIRMED 기록
        if (confirmedAt != null) {
            histories.add(PurchaseOrderHistory.of(this, PurchaseOrderAction.CONFIRMED,
                    PurchaseOrderStatus.DRAFT, PurchaseOrderStatus.CONFIRMED, confirmedBy,
                    confirmedAt, null));
        }

        // 입고 시각이 있을 때는 RECEIVED 기록
        if (receivedAt != null) {
            List<PurchaseOrderHistoryLine> receiptLines = lines.stream()
                    .filter(line -> line.getReceivedQuantity() > 0)
                    .map(line -> new PurchaseOrderHistoryLine(
                            line.getLineNo(), line.getSku(), line.getItemName(), line.getReceivedQuantity()))
                    .toList();

            histories.add(PurchaseOrderHistory.receipt(this, PurchaseOrderStatus.CONFIRMED,
                    PurchaseOrderStatus.RECEIVED, 1, receivedDate, receivedBy, receivedAt,
                    receiveNote, receiptLines));
        }

        // 취소 시각이 있을 때는 CANCELED 기록
        if (canceledAt != null) {
            PurchaseOrderStatus fromStatus = confirmedAt != null
                    ? PurchaseOrderStatus.CONFIRMED
                    : PurchaseOrderStatus.DRAFT;

            histories.add(PurchaseOrderHistory.of(this, PurchaseOrderAction.CANCELED,
                    fromStatus, PurchaseOrderStatus.CANCELED, canceledBy, canceledAt, cancelReason));
        }
    }
}
