package org.allright.serverprocurement.vendor.repository;

import org.allright.serverprocurement.vendor.domain.Vendor;
import org.allright.serverprocurement.vendor.dto.VendorSearchCriteria;
import org.springframework.data.jpa.domain.Specification;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Stream;

public final class VendorSpecs {

    private VendorSpecs() {}

    // 조건마다 Specification을 만들고, 값이 없는 조건(null) 빼고 AND
    public static Specification<Vendor> search(VendorSearchCriteria criteria) {
        List<Specification<Vendor>> specs = Stream.of(
                keyword(criteria.keyword()),
                eq("active", criteria.active())
                )
                .filter(Objects::nonNull)
                .toList();

        return Specification.allOf(specs);
    }

    // code 또는 name 부분 일치. 검색어의 %, _는 문자 그대로 검색한다.
    private static Specification<Vendor> keyword(String keyword) {
        if (keyword == null || keyword.isBlank()) return null;

        String escaped = keyword.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");

        String like = "%" + escaped + "%";
        return (root, query, cb) -> cb.or(
                cb.like(cb.lower(root.get("code")), like, '\\'),
                cb.like(cb.lower(root.get("name")), like, '\\')
        );
    }

    private static Specification<Vendor> eq(String field, Object value) {
        if (value == null || (value instanceof String s && s.isBlank())) return null;

        return (root, query, cb) ->
                cb.equal(root.get(field), value);
    }
}
