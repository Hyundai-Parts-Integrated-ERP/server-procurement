package org.allright.serverprocurement.purchaseorder.repository;

import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrder;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderStatus;
import org.allright.serverprocurement.purchaseorder.dto.PurchaseOrderSearchCriteria;
import org.springframework.data.jpa.domain.Specification;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Stream;

public final class PurchaseOrderSpecs {

    private PurchaseOrderSpecs() {}

    // 조건마다 Specification을 만들고, 값이 없는 조건(null) 빼고 AND
    public static Specification<PurchaseOrder> search(PurchaseOrderSearchCriteria criteria) {
        List<Specification<PurchaseOrder>> specs = Stream.of(
                createdBetween(criteria.start(), criteria.end()),
                keyword(criteria.keyword()),
                statusIn(criteria.statuses()),
                eq("vendorCode", criteria.vendorCode())
                )
                .filter(Objects::nonNull)
                .toList();

        return Specification.allOf(specs);
    }

    // 작성일이 [start, end) 안에 있는 PO. 기간은 서비스가 항상 채워서 넘긴다.
    private static Specification<PurchaseOrder> createdBetween(OffsetDateTime start, OffsetDateTime end) {
        return (root, query, cb) ->
                cb.and(
                        cb.greaterThanOrEqualTo(root.<OffsetDateTime>get("createdAt"), start),
                        cb.lessThan(root.<OffsetDateTime>get("createdAt"), end)
        );
    }

    // PO 번호 부분 일치. 검색어의 %, _는 문자 그대로 검색한다.
    private static Specification<PurchaseOrder> keyword(String keyword) {
        if (keyword == null || keyword.isBlank()) return null;

        String escaped = keyword.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");

        String like = "%" + escaped + "%";
        return (root, query, cb) ->
                cb.like(cb.lower(root.get("poNumber")), like, '\\');
    }

    private static Specification<PurchaseOrder> statusIn(List<PurchaseOrderStatus> statuses) {
        if (statuses == null || statuses.isEmpty()) return null;

        return (root, query, cb) ->
                root.get("status").in(statuses);
    }

    private static Specification<PurchaseOrder> eq(String field, Object value) {
        if (value == null || (value instanceof String s && s.isBlank())) return null;

        return (root, query, cb) ->
                cb.equal(root.get(field), value);
    }
}
