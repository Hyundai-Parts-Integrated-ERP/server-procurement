package org.allright.serverprocurement.global.dto;

import org.springframework.data.domain.Page;

import java.util.List;

// 페이지네이션
//      content: 이번 페이지의 데이터 목록
//      page: 몇 번째 페이지인지 표시. 0부터 시작한다.
//      size: 한 페이지에 표시 할 개수. 기본값 20이다.
//      totalElements: 전체 데이터 개수. 전체 페이지를 계산하기 위해 사용한다.
//      totalPages: 전체 페이지 수. 페이지 버튼을 몇 개 그릴지를 위해 알 수 있다.
//      sort: 정렬 기준과 방향이다. 기본값은 정렬 없음이며, ORDER BY처럼 다중 정렬, 오름내림차순 지정도 가능하다.

public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {
    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }
}
