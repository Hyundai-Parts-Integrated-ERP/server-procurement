package org.allright.serverprocurement.vendor.controller.docs;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.allright.serverprocurement.global.dto.PageResponse;
import org.allright.serverprocurement.global.exception.ErrorResponse;
import org.allright.serverprocurement.vendor.dto.request.ChangeVendorStatusRequest;
import org.allright.serverprocurement.vendor.dto.request.CreateVendorRequest;
import org.allright.serverprocurement.vendor.dto.request.UpdateVendorRequest;
import org.allright.serverprocurement.vendor.dto.request.VendorSearchRequest;
import org.allright.serverprocurement.vendor.dto.response.VendorResponse;
import org.allright.serverprocurement.vendor.dto.response.VendorSummaryResponse;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;

@Tag(name = "Vendor", description = "공급사 등록 · 수정 · 활성화 · 목록 · 상세 조회")
public interface VendorControllerDocs {

    String JSON = MediaType.APPLICATION_JSON_VALUE;

    @Operation(summary = "공급사 등록",
            description = """
            구매 주문을 보낼 공급사를 등록함
            - `ADMIN`, `HQ_MANAGER`만 등록 가능함
            - 공급사 코드(`code`)는 요청에서 받으며, 시스템에서 유일해야 함. 등록 후에는 바꿀 수 없음
            - 등록된 공급사는 활성(`active = true`) 상태로 시작하며, 바로 PO 대상으로 사용할 수 있음
            - 같은 코드로 거의 동시에 등록해도 하나만 등록되고 나머지는 409 `DUPLICATE_VENDOR_CODE`
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "201",
                    description = "등록 성공",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = VendorResponse.class),
                            examples = @ExampleObject(value = """
                                    {
                                        "code": "VD-002",
                                        "name": "만도오토",
                                        "address": "경기도 평택시 포승읍",
                                        "contactPerson": "김대리",
                                        "phone": "02-000-0000",
                                        "paymentTerms": "월말 마감 익월 30일",
                                        "active": true,
                                        "version": 0
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                            - `VALIDATION_ERROR`: 코드 · 이름 · 주소 · 연락처가 없거나 비었거나, 길이 제한(코드 10자, 이름 · 담당자 · 연락처 50자, 주소 · 결제 조건 255자)을 넘는 경우
                            - `VALIDATION_ERROR`: `X-User-Role`, `X-Employee-Number` 헤더가 없거나 빈 값인 경우. `X-Employee-Number`는 20자를 넘어도 해당함
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "VALIDATION_ERROR", value = """
                                    {
                                        "code": "VALIDATION_ERROR",
                                        "message": "입력값을 확인해 주세요.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                        "errors": [
                                            { "field": "address", "reason": "공백일 수 없습니다" }
                                        ]
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "403",
                    description = "- `FORBIDDEN`: 역할이 `ADMIN`, `HQ_MANAGER`가 아닌 경우 (`HQ_STAFF`, 지점 역할)",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "FORBIDDEN", value = """
                                    {
                                        "code": "FORBIDDEN",
                                        "message": "접근 권한이 없습니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "409",
                    description = "- `DUPLICATE_VENDOR_CODE`: 이미 같은 코드의 공급사가 있는 경우 (비활성 공급사 포함)",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "DUPLICATE_VENDOR_CODE", value = """
                                    {
                                        "code": "DUPLICATE_VENDOR_CODE",
                                        "message": "이미 존재하는 공급사입니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """)))
    })
    VendorResponse createVendor(
            @Parameter(description = "요청자 역할. `ADMIN`, `HQ_MANAGER`만 등록 가능함. Gateway가 채움",
                    example = "HQ_MANAGER")
            String role,

            @Parameter(description = "등록자 사원번호. 필수이고 20자 이하임. Gateway가 채움",
                    example = "HQ001")
            @NotBlank @Size(max = 20)
            String employeeNumber,

            @Valid
            CreateVendorRequest req);

    @Operation(summary = "공급사 목록",
            description = """
        공급사를 조건으로 찾아 페이지로 조회함
        - `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`만 조회 가능함
        - 검색 조건은 모두 선택이며, 값이 있는 조건만 AND로 적용함
          - `keyword`: 공급사 코드 또는 이름 부분 일치 (대소문자 무시, 20자 이하)
          - `active`: 활성 여부. `true`면 활성, `false`면 거래 중단 공급사만. 생략하면 전체
        - 페이지: `page`는 0부터 시작, `size` 기본 20, 최대 100 (100을 넘으면 100으로 조정됨)
        - 정렬: 기본 `createdAt,desc`
          - 정렬할 수 있는 항목: `createdAt`, `code`, `name`, `active`
          - 여러 항목 지정 가능. 예: `sort=active,desc&sort=name`
        - `statusConfirmedCount`: 확정(`CONFIRMED`)되어 입고를 기다리는 PO 건수. 입고 완료 · 작성 중 · 취소 PO는 세지 않음
        """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "조회 성공",
                    content = @Content(
                            mediaType = JSON,
                            examples = @ExampleObject(value = """
                                    {
                                        "content": [
                                            {
                                                "code": "VD-002",
                                                "name": "만도오토",
                                                "address": "경기도 평택시 포승읍",
                                                "phone": "02-000-0000",
                                                "contactPerson": "김대리",
                                                "active": true,
                                                "version": 0,
                                                "statusConfirmedCount": 2
                                            }
                                        ],
                                        "page": 0,
                                        "size": 20,
                                        "totalElements": 1,
                                        "totalPages": 1
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                        - `VALIDATION_ERROR`: 정렬할 수 없는 항목으로 정렬을 요청한 경우
                        - `VALIDATION_ERROR`: `keyword`가 20자를 넘거나, `active`가 불리언으로 해석할 수 없는 값인 경우
                        - `VALIDATION_ERROR`: `X-User-Role` 헤더가 없는 경우
                        """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "VALIDATION_ERROR (정렬)", value = """
                                {
                                    "code": "VALIDATION_ERROR",
                                    "message": "입력값을 확인해 주세요.",
                                    "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                    "errors": [
                                        { "field": "sort", "reason": "정렬할 수 없는 항목입니다: phone" }
                                    ]
                                }
                                """))),

            @ApiResponse(
                    responseCode = "403",
                    description = "- `FORBIDDEN`: 역할이 `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`가 아닌 경우 (지점 역할)",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "FORBIDDEN", value = """
                                {
                                    "code": "FORBIDDEN",
                                    "message": "접근 권한이 없습니다.",
                                    "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                }
                                """)))
    })
    PageResponse<VendorSummaryResponse> getVendors(
            @Parameter(description = "요청자 역할. `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`만 조회 가능함. Gateway가 채움",
                    example = "HQ_STAFF")
            String role,

            @Valid @ParameterObject
            VendorSearchRequest searchRequest,

            @ParameterObject
            Pageable pageable);

    @Operation(summary = "공급사 상세",
            description = """
        공급사 코드로 공급사 한 곳을 조회함
        - `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`만 조회 가능함
        - 거래 중단(`active = false`) 공급사도 조회할 수 있음
        - 코드는 정확히 일치해야 함 (대소문자 구분)
        - `version`은 이후 수정 · 활성 상태 변경 요청 시 동시 수정 확인에 사용함
        """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "조회 성공",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = VendorResponse.class),
                            examples = @ExampleObject(value = """
                                    {
                                        "code": "VD-002",
                                        "name": "만도오토",
                                        "address": "경기도 평택시 포승읍",
                                        "contactPerson": "김대리",
                                        "phone": "02-000-0000",
                                        "paymentTerms": "월말 마감 익월 30일",
                                        "active": true,
                                        "version": 0
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "400",
                    description = "- `VALIDATION_ERROR`: `X-User-Role` 헤더가 없는 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "VALIDATION_ERROR", value = """
                                {
                                    "code": "VALIDATION_ERROR",
                                    "message": "입력값을 확인해 주세요.",
                                    "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                }
                                """))),

            @ApiResponse(
                    responseCode = "403",
                    description = "- `FORBIDDEN`: 역할이 `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`가 아닌 경우 (지점 역할)",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "FORBIDDEN", value = """
                                {
                                    "code": "FORBIDDEN",
                                    "message": "접근 권한이 없습니다.",
                                    "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                }
                                """))),

            @ApiResponse(
                    responseCode = "404",
                    description = "- `VENDOR_NOT_FOUND`: 공급사 코드가 없는 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "VENDOR_NOT_FOUND", value = """
                                {
                                    "code": "VENDOR_NOT_FOUND",
                                    "message": "공급사를 찾을 수 없습니다.",
                                    "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                }
                                """)))
    })
    VendorResponse getVendor(
            @Parameter(description = "요청자 역할. `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`만 조회 가능함. Gateway가 채움",
                    example = "HQ_STAFF")
            String role,

            @Parameter(description = "공급사 코드", example = "VD-002")
            String code);

    @Operation(summary = "공급사 수정",
            description = """
        공급사 정보를 요청 본문 내용으로 통째로 바꿈
        - `ADMIN`, `HQ_MANAGER`만 수정 가능함
        - 공급사 코드(`code`)와 활성 여부(`active`)는 이 API로 바꿀 수 없음
        - 이름 · 주소 · 담당자 · 연락처 · 결제 조건을 모두 요청 값으로 교체함. 보내지 않은 선택 항목(담당자 · 결제 조건)은 비워짐
        - 거래 중단(`active = false`) 공급사도 수정할 수 있음
        - `version`에는 상세 조회로 받은 값을 그대로 보냄. 그 사이 다른 사람이 수정했으면 409 `CONCURRENT_MODIFICATION`이고, 상세를 다시 조회한 뒤 재시도함
        - 이미 반영된 PO의 공급사명은 PO 작성 시점 값이라 바뀌지 않음
        """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "수정 성공. `version`은 1 증가한 값",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = VendorResponse.class),
                            examples = @ExampleObject(value = """
                                    {
                                        "code": "VD-002",
                                        "name": "만도오토(주)",
                                        "address": "경기도 평택시 포승읍",
                                        "contactPerson": "이과장",
                                        "phone": "031-000-0000",
                                        "paymentTerms": "익월 말일 지급",
                                        "active": true,
                                        "version": 2
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                            - `VALIDATION_ERROR`: 이름 · 주소 · 연락처가 없거나 비었거나, 길이 제한(이름 · 담당자 · 연락처 50자, 주소 · 결제 조건 255자)을 넘는 경우
                            - `VALIDATION_ERROR`: `version`이 없는 경우
                            - `VALIDATION_ERROR`: `X-User-Role`, `X-Employee-Number` 헤더가 없거나 빈 값인 경우. `X-Employee-Number`는 20자를 넘어도 해당함
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "VALIDATION_ERROR", value = """
                                    {
                                        "code": "VALIDATION_ERROR",
                                        "message": "입력값을 확인해 주세요.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                        "errors": [
                                            { "field": "version", "reason": "널이어서는 안됩니다" }
                                        ]
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "403",
                    description = "- `FORBIDDEN`: 역할이 `ADMIN`, `HQ_MANAGER`가 아닌 경우 (`HQ_STAFF`, 지점 역할)",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "FORBIDDEN", value = """
                                    {
                                        "code": "FORBIDDEN",
                                        "message": "접근 권한이 없습니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "404",
                    description = "- `VENDOR_NOT_FOUND`: 공급사 코드가 없는 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "VENDOR_NOT_FOUND", value = """
                                    {
                                        "code": "VENDOR_NOT_FOUND",
                                        "message": "공급사를 찾을 수 없습니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "409",
                    description = "- `CONCURRENT_MODIFICATION`: `version`이 현재 값과 다르거나, 다른 수정 요청과 동시에 저장된 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "CONCURRENT_MODIFICATION", value = """
                                    {
                                        "code": "CONCURRENT_MODIFICATION",
                                        "message": "다른 요청이 처리 중입니다. 잠시 후 다시 시도해 주세요.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """)))
    })
    VendorResponse modifyVendor(
            @Parameter(description = "요청자 역할. `ADMIN`, `HQ_MANAGER`만 수정 가능함. Gateway가 채움",
                    example = "HQ_MANAGER")
            String role,

            @Parameter(description = "수정자 사원번호. 필수이고 20자 이하임. Gateway가 채움",
                    example = "HQ001")
            @NotBlank @Size(max = 20)
            String employeeNumber,

            @Parameter(description = "공급사 코드", example = "VD-002")
            String code,

            @Valid
            UpdateVendorRequest req);

    @Operation(summary = "공급사 활성 상태 변경",
            description = """
        공급사를 활성(거래 재개) 또는 비활성(거래 중단)으로 바꿈
        - `ADMIN`, `HQ_MANAGER`만 변경 가능함
        - 공급사는 삭제하지 않고 비활성으로만 관리함 (거래 이력 보존)
        - 비활성 공급사는 PO 작성 · DRAFT 수정 · 확정 대상에서 제외됨 (400 `INACTIVE_VENDOR`)
        - 이미 확정(`CONFIRMED`)된 PO의 입고 · 취소는 공급사 상태와 관계없이 가능함
        - 이미 요청한 상태와 같으면 아무것도 바꾸지 않고 현재 값을 그대로 돌려줌. 이때는 `version`을 확인하지 않음
        - `version`에는 상세 조회로 받은 값을 그대로 보냄. 그 사이 다른 사람이 수정했으면 409 `CONCURRENT_MODIFICATION`이고, 상세를 다시 조회한 뒤 재시도함
        """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "변경 성공. 상태가 바뀌었으면 `version`은 1 증가한 값, 이미 같은 상태였으면 그대로",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = VendorResponse.class),
                            examples = @ExampleObject(value = """
                                    {
                                        "code": "VD-002",
                                        "name": "만도오토",
                                        "address": "경기도 평택시 포승읍",
                                        "contactPerson": "김대리",
                                        "phone": "02-000-0000",
                                        "paymentTerms": "월말 마감 익월 30일",
                                        "active": false,
                                        "version": 2
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                            - `VALIDATION_ERROR`: `active` 또는 `version`이 없는 경우
                            - `VALIDATION_ERROR`: `X-User-Role`, `X-Employee-Number` 헤더가 없거나 빈 값인 경우. `X-Employee-Number`는 20자를 넘어도 해당함
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "VALIDATION_ERROR", value = """
                                    {
                                        "code": "VALIDATION_ERROR",
                                        "message": "입력값을 확인해 주세요.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                        "errors": [
                                            { "field": "active", "reason": "널이어서는 안됩니다" }
                                        ]
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "403",
                    description = "- `FORBIDDEN`: 역할이 `ADMIN`, `HQ_MANAGER`가 아닌 경우 (`HQ_STAFF`, 지점 역할)",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "FORBIDDEN", value = """
                                    {
                                        "code": "FORBIDDEN",
                                        "message": "접근 권한이 없습니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "404",
                    description = "- `VENDOR_NOT_FOUND`: 공급사 코드가 없는 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "VENDOR_NOT_FOUND", value = """
                                    {
                                        "code": "VENDOR_NOT_FOUND",
                                        "message": "공급사를 찾을 수 없습니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "409",
                    description = "- `CONCURRENT_MODIFICATION`: 상태를 바꿔야 하는데 `version`이 현재 값과 다르거나, 다른 요청과 동시에 저장된 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "CONCURRENT_MODIFICATION", value = """
                                    {
                                        "code": "CONCURRENT_MODIFICATION",
                                        "message": "다른 요청이 처리 중입니다. 잠시 후 다시 시도해 주세요.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """)))
    })
    VendorResponse changeVendorStatus(
            @Parameter(description = "요청자 역할. `ADMIN`, `HQ_MANAGER`만 변경 가능함. Gateway가 채움",
                    example = "HQ_MANAGER")
            String role,

            @Parameter(description = "변경자 사원번호. 필수이고 20자 이하임. Gateway가 채움",
                    example = "HQ001")
            @NotBlank @Size(max = 20)
            String employeeNumber,

            @Parameter(description = "공급사 코드", example = "VD-002")
            String code,

            @Valid
            ChangeVendorStatusRequest req);
}
