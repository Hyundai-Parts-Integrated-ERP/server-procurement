package org.allright.serverprocurement.purchaseorder.seed;

import com.opencsv.CSVReader;
import com.opencsv.exceptions.CsvException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.allright.serverprocurement.global.util.Hashes;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrder;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderLine;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderStatus;
import org.allright.serverprocurement.purchaseorder.repository.PurchaseOrderRepository;
import org.allright.serverprocurement.vendor.domain.Vendor;
import org.allright.serverprocurement.vendor.repository.VendorRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static java.nio.charset.StandardCharsets.UTF_8;

@Slf4j
@Component
@Profile({"local", "dev"})
@Order(2)
@RequiredArgsConstructor
public class PurchaseOrderDemoSeedRunner implements CommandLineRunner {

    private static final Map<String, String> WAREHOUSE_NAMES = Map.of(
            "WH-HQ-001", "서울 창고",
            "WH-HQ-002", "부산 창고",
            "WH-HQ-003", "광주 창고",
            "WH-HQ-004", "대전 창고",
            "WH-HQ-005", "대구 창고"
    );

    private static final Map<String, String> UNITS = Map.ofEntries(
            Map.entry("ENG-OIL-5W30-1L", "EA"), Map.entry("OIL-FLT-001", "EA"),
            Map.entry("BRK-PAD-RR-001", "SET"), Map.entry("BRK-PAD-FR-001", "SET"),
            Map.entry("BRK-DSC-FR-001", "EA"), Map.entry("AIR-FLT-002", "EA"),
            Map.entry("CAB-FLT-003", "EA"), Map.entry("FUEL-FLT-004", "EA"),
            Map.entry("RLY-12V-30A-01", "EA"), Map.entry("IGN-COIL-V6-01", "EA"),
            Map.entry("TIR-205-55-16", "EA"), Map.entry("TIR-225-45-17", "EA"),
            Map.entry("BAT-12V-60", "EA"), Map.entry("O2-SNS-UP-01", "EA")
    );

    private static final String ORDERS_CSV = "classpath:seed/demo/sample_purchase_orders.csv";
    private static final String LINES_CSV = "classpath:seed/demo/sample_purchase_order_lines.csv";

    private static final LocalTime SEED_TIME = LocalTime.of(9, 0);

    private final PurchaseOrderRepository purchaseOrderRepository;
    private final VendorRepository vendorRepository;
    private final ResourceLoader resourceLoader;
    private final Clock clock;

    @Override
    @Transactional
    public void run(String... args) throws Exception {
        Map<String, List<String[]>> linesByPoNumber = readRows(LINES_CSV).stream()
                .collect(Collectors.groupingBy(row ->
                        row[0], HashMap::new, Collectors.toList()));

        List<PurchaseOrder> orders = new ArrayList<>();

        for (String[] row : readRows(ORDERS_CSV)) {
            String poNumber = row[0];
            if (purchaseOrderRepository.existsByPoNumber(poNumber)) continue;

            Vendor vendor = vendorRepository.findByCode(row[1])
                    .orElseThrow(() -> new IllegalStateException(
                            "데모 PO(" + poNumber + ")의 공급사가 없습니다: " + row[1]));

            String warehouseCode = row[2];
            PurchaseOrderStatus status = PurchaseOrderStatus.valueOf(row[3]);
            OffsetDateTime orderedAt = toDateTime(row[4]);
            LocalDate expectedDate = toDate(row[5]);
            OffsetDateTime receivedAt = toDateTime(row[6]);
            String createdBy = row[7];
            String confirmedBy = row[8];
            int totalAmount = Integer.parseInt(row[9]);
            String note = row[10];

            String warehouseName = WAREHOUSE_NAMES.get(warehouseCode);
            if (warehouseName == null)  {
                warehouseName = "창고 정보 없음";
            }

            OffsetDateTime createdAt = orderedAt != null ? orderedAt : OffsetDateTime.now(clock);

            // PO line 생성
            List<PurchaseOrderLine> lines = linesByPoNumber.getOrDefault(poNumber, List.of()).stream()
                    .map(line -> PurchaseOrderLine.builder()
                            .lineNo(Integer.parseInt(line[1]))
                            .sku(line[2])
                            .itemName(line[3])
                            .unit(unitOf(poNumber, line[2]))
                            .unitPrice(Integer.parseInt(line[4]))
                            .quantity(Integer.parseInt(line[5]))
                            .receivedQuantity(Integer.parseInt(line[6]))
                            .at(createdAt)
                            .build())
                    .toList();

            // PO 생성
            PurchaseOrder order = PurchaseOrder.builder()
                    .poNumber(poNumber)
                    .vendor(vendor)
                    .warehouseCode(warehouseCode)
                    .warehouseName(warehouseName)
                    .status(status)
                    .expectedDate(expectedDate)
                    .note(note.isEmpty() ? null : note)
                    .createdBy(createdBy)
                    .createdAt(createdAt)
                    .confirmedBy(confirmedBy.isEmpty() ? null: confirmedBy)
                    .confirmedAt(orderedAt)
                    .receivedBy(receivedAt != null ? createdBy : null)
                    .receivedDate(receivedAt != null ? receivedAt.toLocalDate() : null)
                    .receivedAt(receivedAt)
                    .idempotencyKey("seed:" + poNumber)
                    .requestHash(Hashes.sha256("seed:" + poNumber))
                    .lines(lines)
                    .build();

            order.recordSeedHistories();

            if (order.getTotalAmount() != totalAmount) {
                log.warn("demo PO 총액 불일치: {} (CSV {}, 라인 합계 {})",
                        poNumber, totalAmount, order.getTotalAmount());
            }

            orders.add(order);
        }

        purchaseOrderRepository.saveAll(orders);
        log.info("데모 구매 주문 시드 등록 완료: {}건", orders.size());
    }

    // CSV 객체 생성
    private List<String[]> readRows(String location) throws IOException, CsvException {
        Resource csv = resourceLoader.getResource(location);
        try (Reader reader = new InputStreamReader(csv.getInputStream(), UTF_8);
             CSVReader csvReader = new CSVReader(reader)) {
            List<String[]> rows = csvReader.readAll();
            return rows.subList(1, rows.size());    // 헤더 행 제외
        }
    }

    private OffsetDateTime toDateTime(String value) {
        LocalDate date = toDate(value);
        return date == null
                ? null
                : date.atTime(SEED_TIME).atZone(clock.getZone()).toOffsetDateTime();
    }

    private LocalDate toDate(String value) {
        return value == null || value.isBlank() ? null : LocalDate.parse(value);
    }

    private String unitOf(String poNumber, String sku) {
        String unit = UNITS.get(sku);
        if (unit == null) {
            throw new IllegalStateException("데모 PO(" + poNumber + ")의 부품 단위를 알 수 없습니다: " + sku);
        }

        return unit;
    }
}
