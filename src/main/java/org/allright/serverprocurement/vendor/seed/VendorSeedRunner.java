package org.allright.serverprocurement.vendor.seed;

import com.opencsv.CSVReader;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.allright.serverprocurement.vendor.domain.Vendor;
import org.allright.serverprocurement.vendor.repository.VendorRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStreamReader;
import java.io.Reader;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import static java.nio.charset.StandardCharsets.UTF_8;

@Slf4j
@Component
@Order(1)
@RequiredArgsConstructor
public class VendorSeedRunner implements CommandLineRunner {

    private final VendorRepository vendorRepository;
    private final ResourceLoader resourceLoader;

    private final Clock clock;

    @Override
    @Transactional
    public void run(String... args) throws Exception {
        if (vendorRepository.count() > 0) return;

        OffsetDateTime now = OffsetDateTime.now(clock);

        List<Vendor> vendors = new ArrayList<>();

        Resource csv = resourceLoader.getResource("classpath:seed/master/vendors.csv");
        try (Reader reader = new InputStreamReader(csv.getInputStream(), UTF_8);
                CSVReader csvReader = new CSVReader(reader)) {

            List<String[]> rows = csvReader.readAll();
            for (int i = 1; i < rows.size(); i++) {     // i = 1 부터 시작 -> 헤더 행을 건너 뛴다.
                String[] row = rows.get(i);

                String code = row[0];
                String name = row[1];
                String contactPerson = row[2];
                String phone = row[3];
                String address = row[4];
                boolean active = Boolean.valueOf(row[5]);

                vendors.add(Vendor.builder()
                        .code(code)
                        .name(name)
                        .contactPerson(contactPerson)
                        .phone(phone)
                        .address(address)
                        .active(active)
                        .at(now)
                        .build()
                );
            }
        }

        vendorRepository.saveAll(vendors);
        log.info("마스터 공급사 시드 등록 완료: {}건", vendors.size());
    }
}
