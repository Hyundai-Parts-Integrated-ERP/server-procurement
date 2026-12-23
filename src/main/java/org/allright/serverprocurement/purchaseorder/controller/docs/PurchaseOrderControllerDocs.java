package org.allright.serverprocurement.purchaseorder.controller.docs;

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
import org.allright.serverprocurement.purchaseorder.dto.request.*;
import org.allright.serverprocurement.purchaseorder.dto.response.PurchaseOrderKpiResponse;
import org.allright.serverprocurement.purchaseorder.dto.response.PurchaseOrderResponse;
import org.allright.serverprocurement.purchaseorder.dto.response.PurchaseOrderSummaryResponse;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

@Tag(name = "PurchaseOrder", description = "구매 주문(PO) 작성 · 수정 · 확정 · 입고 · 취소 · 목록 · 상세 조회")
public interface PurchaseOrderControllerDocs {

    String JSON = MediaType.APPLICATION_JSON_VALUE;

    @Operation(summary = "구매 주문 작성",
            description = """
            본사가 공급사에 보낼 구매 주문(PO)을 작성함
            - `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`만 작성 가능함
            - 기본은 `DRAFT`로 저장되고, `confirm`이 `true`면 바로 `CONFIRMED`로 저장됨. 이때 확정자는 작성자와 같음
            - 바로 `CONFIRMED`로 저장되면 확정 API와 같은 확정 알림(`PO_APPROVED`)을 보냄. `DRAFT`로 저장되거나 같은 키로 재요청한 경우에는 보내지 않음
            - PO 번호는 `PO-{연도}-{4자리 순번}` 형식이고, 순번은 해마다 0001부터 시작함
            - 입고 창고는 활성 상태의 본사 창고(`HQ`)만 지정 가능함
            - 공급사는 활성 상태여야 함
            - 라인의 품목명·단위·단가는 요청 본문이 아니라 작성 시점의 Item 마스터 값으로 저장됨 (단가 스냅샷)
            - 라인 번호는 요청 순서대로 1부터 매겨짐
            - 같은 SKU를 두 라인에 넣을 수 없음
            - 작성자(`createdBy`)는 본문이 아니라 `X-Employee-Number` 헤더 값으로 저장됨
            - 같은 `Idempotency-Key`와 같은 본문으로 다시 요청하면 새로 만들지 않고 이전 결과를 돌려줌. 거의 동시에 들어온 경우도 같음
            - 같은 `Idempotency-Key`에 다른 본문을 보내면 409 `IDEMPOTENCY_KEY_REUSED`임
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "201",
                    description = "작성 성공. 같은 키로 재요청한 경우에도 이전 결과를 201로 돌려줌",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = PurchaseOrderResponse.class))),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                            - `VALIDATION_ERROR`: 본문 검증에 실패한 경우 (공급사·창고 코드가 비었거나, 라인이 비었거나, 수량이 1 미만이거나, 메모가 500자를 넘는 경우)
                            - `VALIDATION_ERROR`: `X-User-Role`, `X-Employee-Number`, `Idempotency-Key` 헤더가 없거나 빈 값인 경우. `X-Employee-Number`는 20자, `Idempotency-Key`는 100자를 넘어도 해당함
                            - `INACTIVE_VENDOR`: 공급사가 비활성 상태인 경우
                            - `INACTIVE_WAREHOUSE`: 입고 창고가 비활성 상태인 경우
                            - `NOT_HQ_WAREHOUSE`: 입고 창고가 본사 창고가 아닌 경우
                            - `DUPLICATE_SKU`: 같은 SKU가 두 라인 이상에 있는 경우
                            - `INACTIVE_ITEM`: 비활성 부품이 있는 경우
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "VALIDATION_ERROR", value = """
                                            {
                                                "code": "VALIDATION_ERROR",
                                                "message": "입력값을 확인해 주세요.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                                "errors": [
                                                    { "field": "lines[0].quantity", "reason": "0보다 커야 합니다" }
                                                ]
                                            }
                                            """),
                                    @ExampleObject(name = "NOT_HQ_WAREHOUSE", value = """
                                            {
                                                "code": "NOT_HQ_WAREHOUSE",
                                                "message": "본사 창고가 아닙니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """),
                                    @ExampleObject(name = "DUPLICATE_SKU", value = """
                                            {
                                                "code": "DUPLICATE_SKU",
                                                "message": "같은 SKU는 한 번만 입력할 수 있습니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """),
                                    @ExampleObject(name = "INACTIVE_ITEM", value = """
                                            {
                                                "code": "INACTIVE_ITEM",
                                                "message": "비활성 부품입니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            })),

            @ApiResponse(
                    responseCode = "403",
                    description = "- `FORBIDDEN`: 역할이 `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`가 아닌 경우",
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
                    description = """
                            - `VENDOR_NOT_FOUND`: 공급사 코드가 없는 경우
                            - `WAREHOUSE_NOT_FOUND`: 창고 코드가 없는 경우
                            - `ITEM_NOT_FOUND`: Item에 없는 SKU가 있는 경우
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "VENDOR_NOT_FOUND", value = """
                                            {
                                                "code": "VENDOR_NOT_FOUND",
                                                "message": "공급사를 찾을 수 없습니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """),
                                    @ExampleObject(name = "WAREHOUSE_NOT_FOUND", value = """
                                            {
                                                "code": "WAREHOUSE_NOT_FOUND",
                                                "message": "창고를 찾을 수 없습니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            })),

            @ApiResponse(
                    responseCode = "409",
                    description = """
                            - `IDEMPOTENCY_KEY_REUSED`: 같은 `Idempotency-Key`로 다른 본문이 들어온 경우
                            - `CONCURRENT_MODIFICATION`: 다른 작성 요청과 PO 번호가 겹친 경우. 잠시 후 같은 키로 다시 요청하면 됨
                            """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "IDEMPOTENCY_KEY_REUSED", value = """
                                            {
                                                "code": "IDEMPOTENCY_KEY_REUSED",
                                                "message": "같은 요청 키로 다른 요청이 들어왔습니다.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """),
                                    @ExampleObject(name = "CONCURRENT_MODIFICATION", value = """
                                            {
                                                "code": "CONCURRENT_MODIFICATION",
                                                "message": "다른 요청이 처리 중입니다. 잠시 후 다시 시도해 주세요.",
                                                "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                            }
                                            """)
                            })),

            @ApiResponse(
                    responseCode = "503",
                    description = "- `UPSTREAM_UNAVAILABLE`: Item 또는 Inventory 서비스에 연결할 수 없는 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "UPSTREAM_UNAVAILABLE", value = """
                                    {
                                        "code": "UPSTREAM_UNAVAILABLE",
                                        "message": "연동 서비스에 일시적으로 연결할 수 없습니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                    }
                                    """)))
    })
    ResponseEntity<PurchaseOrderResponse> createPurchaseOrder(
            @Parameter(description = "요청자 역할. `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`만 작성 가능함. Gateway가 채움",
                    example = "HQ_STAFF")
            String role,

            @Parameter(description = "요청자 사원번호. 필수이고 20자 이하이며 PO의 작성자(`createdBy`)로 저장됨. Gateway가 채움",
                    example = "HQ002")
            @NotBlank @Size(max = 20)
            String employeeNumber,

            @Parameter(description = "중복 요청 방지용 키. 필수이고 100자 이하임. 같은 키와 같은 본문이면 이전 결과를 돌려줌",
                    example = "7c1d2c1e-5b8a-4f0e-9a3d-2f6b1c9e4d10")
            @NotBlank @Size(max = 100)
            String idempotencyKey,

            @Valid
            CreatePurchaseOrderRequest req);

    @Operation(summary = "구매 주문 상세",
            description = """
        PO 번호로 구매 주문 한 건과 라인을 조회함
        - `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`만 조회 가능함
        - 본사는 모든 PO를 조회할 수 있음 (지점은 구매 권한이 없음)
        - 라인은 라인 번호 오름차순이고, 품목명 · 단위 · 단가는 작성 시점 값임
        - `version`은 이후 확정 · 입고 · 취소 요청 시 동시 수정 확인에 사용함
        """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "조회 성공",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = PurchaseOrderResponse.class))),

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
                    description = "- `FORBIDDEN`: 역할이 `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`가 아닌 경우",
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
                    description = "- `PURCHASE_ORDER_NOT_FOUND`: PO 번호가 없는 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "PURCHASE_ORDER_NOT_FOUND", value = """
                                {
                                    "code": "PURCHASE_ORDER_NOT_FOUND",
                                    "message": "구매 주문을 찾을 수 없습니다.",
                                    "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                }
                                """)))
    })
    PurchaseOrderResponse getPurchaseOrder(
            @Parameter(description = "요청자 역할. `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`만 조회 가능함. Gateway가 채움",
                    example = "HQ_STAFF")
            String role,

            @Parameter(description = "PO 번호", example = "PO-2026-0001")
            String poNumber);

    @Operation(summary = "구매 주문 목록",
            description = """
        구매 주문(PO)을 조건으로 찾아 페이지로 조회함
        - `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`만 조회 가능함
        - 검색 조건은 모두 선택이며, 값이 있는 조건만 AND로 적용함
          - `keyword`: PO 번호 부분 일치 (대소문자 무시, 20자 이하)
          - `statuses`: 상태. 여러 개 지정 가능 (`statuses=DRAFT&statuses=CONFIRMED` 또는 `statuses=DRAFT,CONFIRMED`). 생략하면 취소(`CANCELED`)를 제외한 `DRAFT`, `CONFIRMED`, `RECEIVED`
          - `vendorCode`: 공급사 코드 정확히 일치 (10자 이하)
          - `from`, `to`: 작성일 기간 (`yyyy-MM-dd`, 양 끝 날짜 포함). 생략하면 `to`는 오늘, `from`은 `to`의 90일 전. 최대 365일
        - 페이지: `page`는 0부터 시작, `size` 기본 20, 최대 100 (100을 넘으면 100으로 조정됨)
        - 정렬: 기본 `createdAt,desc`
          - 정렬할 수 있는 항목: `createdAt`, `expectedDate`, `totalAmount`, `poNumber`
          - 여러 항목 지정 가능. 예: `sort=totalAmount,desc&sort=poNumber`
        - 목록에는 라인을 담지 않음 (라인 수 · 총수량 · 총액만). 라인은 상세 조회로 확인
        """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                        - `VALIDATION_ERROR`: `from`이 `to`보다 늦거나, 조회 기간이 365일을 넘는 경우
                        - `VALIDATION_ERROR`: 정렬할 수 없는 항목으로 정렬을 요청한 경우
                        - `VALIDATION_ERROR`: `keyword` · `vendorCode` 길이를 넘었거나, `statuses`에 없는 상태가 있거나, 날짜 형식이 `yyyy-MM-dd`가 아닌 경우
                        - `VALIDATION_ERROR`: `X-User-Role` 헤더가 없는 경우
                        """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "VALIDATION_ERROR (기간)", value = """
                                        {
                                            "code": "VALIDATION_ERROR",
                                            "message": "입력값을 확인해 주세요.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                            "errors": [
                                                { "field": "from", "reason": "조회 기간은 최대 365일입니다." }
                                            ]
                                        }
                                        """),
                                    @ExampleObject(name = "VALIDATION_ERROR (정렬)", value = """
                                        {
                                            "code": "VALIDATION_ERROR",
                                            "message": "입력값을 확인해 주세요.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                            "errors": [
                                                { "field": "sort", "reason": "정렬할 수 없는 항목입니다: lines" }
                                            ]
                                        }
                                        """)
                            })),

            @ApiResponse(
                    responseCode = "403",
                    description = "- `FORBIDDEN`: 역할이 `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`가 아닌 경우",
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
    PageResponse<PurchaseOrderSummaryResponse> getPurchaseOrders(
            @Parameter(description = "요청자 역할. `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`만 조회 가능함. Gateway가 채움",
                    example = "HQ_STAFF")
            String role,

            @Valid @ParameterObject
            PurchaseOrderSearchRequest searchRequest,

            @ParameterObject
            Pageable pageable);

    @Operation(summary = "구매 주문 수정 (DRAFT)",
            description = """
        DRAFT 상태의 구매 주문(PO)을 요청 본문 내용으로 통째로 바꿈
        - `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`만 수정 가능함
        - `DRAFT`일 때만 수정 가능함. 확정(`CONFIRMED`) 이후에는 409 `INVALID_STATUS_TRANSITION`
        - 헤더(공급사 · 입고 창고 · 입고 예정일 · 메모)와 라인을 모두 요청 값으로 교체함. 보내지 않은 라인은 삭제됨
        - 라인 번호는 요청 순서대로 1부터 다시 매겨짐
        - 품목명 · 단위 · 단가는 **수정 시점**의 Item 마스터 값으로 다시 저장됨
        - 공급사 · 창고 · 부품 규칙은 작성과 같음 (활성 공급사, 활성 본사 창고, SKU 중복 금지, 활성 부품)
        - `version`에는 상세 조회로 받은 값을 그대로 보냄. 그 사이 다른 사람이 수정했으면 409 `CONCURRENT_MODIFICATION`이고, 상세를 다시 조회한 뒤 재시도함
        - 같은 요청을 다시 보내면 `version`이 이미 올라가 있어 409가 됨. `Idempotency-Key`는 받지 않음
        - 확정은 이 API가 아니라 별도 확정 API로 처리함
        """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "수정 성공. 응답의 `version`을 다음 수정 요청에 사용",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = PurchaseOrderResponse.class))),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                        - `VALIDATION_ERROR`: 본문 검증에 실패한 경우 (공급사 · 창고 코드가 비었거나, `version`이 없거나, 라인이 비었거나, 수량이 1 미만이거나, 메모가 500자를 넘는 경우)
                        - `VALIDATION_ERROR`: `X-User-Role`, `X-Employee-Number` 헤더가 없거나 빈 값인 경우. `X-Employee-Number`는 20자를 넘어도 해당함
                        - `INACTIVE_VENDOR`: 공급사가 비활성 상태인 경우
                        - `INACTIVE_WAREHOUSE`: 입고 창고가 비활성 상태인 경우
                        - `NOT_HQ_WAREHOUSE`: 입고 창고가 본사 창고가 아닌 경우
                        - `DUPLICATE_SKU`: 같은 SKU가 두 라인 이상에 있는 경우
                        - `INACTIVE_ITEM`: 비활성 부품이 있는 경우
                        """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "VALIDATION_ERROR", value = """
                                        {
                                            "code": "VALIDATION_ERROR",
                                            "message": "입력값을 확인해 주세요.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                            "errors": [
                                                { "field": "version", "reason": "널이어서는 안됩니다" }
                                            ]
                                        }
                                        """),
                                    @ExampleObject(name = "INACTIVE_ITEM", value = """
                                        {
                                            "code": "INACTIVE_ITEM",
                                            "message": "비활성 부품입니다.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """)
                            })),

            @ApiResponse(
                    responseCode = "403",
                    description = "- `FORBIDDEN`: 역할이 `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`가 아닌 경우",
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
                    description = """
                        - `PURCHASE_ORDER_NOT_FOUND`: PO 번호가 없는 경우
                        - `VENDOR_NOT_FOUND`: 공급사 코드가 없는 경우
                        - `WAREHOUSE_NOT_FOUND`: 창고 코드가 없는 경우
                        - `ITEM_NOT_FOUND`: Item에 없는 SKU가 있는 경우
                        """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "PURCHASE_ORDER_NOT_FOUND", value = """
                                {
                                    "code": "PURCHASE_ORDER_NOT_FOUND",
                                    "message": "구매 주문을 찾을 수 없습니다.",
                                    "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                }
                                """))),

            @ApiResponse(
                    responseCode = "409",
                    description = """
                        - `INVALID_STATUS_TRANSITION`: PO가 `DRAFT`가 아닌 경우
                        - `CONCURRENT_MODIFICATION`: 보낸 `version`이 현재 값과 다른 경우 (다른 사람이 먼저 수정했거나 같은 요청을 다시 보낸 경우)
                        """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "INVALID_STATUS_TRANSITION", value = """
                                        {
                                            "code": "INVALID_STATUS_TRANSITION",
                                            "message": "현재 상태에서는 처리할 수 없습니다.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """),
                                    @ExampleObject(name = "CONCURRENT_MODIFICATION", value = """
                                        {
                                            "code": "CONCURRENT_MODIFICATION",
                                            "message": "다른 요청이 처리 중입니다. 잠시 후 다시 시도해 주세요.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """)
                            })),

            @ApiResponse(
                    responseCode = "503",
                    description = "- `UPSTREAM_UNAVAILABLE`: Item 또는 Inventory 서비스에 연결할 수 없는 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "UPSTREAM_UNAVAILABLE", value = """
                                {
                                    "code": "UPSTREAM_UNAVAILABLE",
                                    "message": "연동 서비스에 일시적으로 연결할 수 없습니다.",
                                    "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                }
                                """)))
    })
    PurchaseOrderResponse modifyDraftPurchaseOrder(
            @Parameter(description = "요청자 역할. `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`만 수정 가능함. Gateway가 채움",
                    example = "HQ_STAFF")
            String role,

            @Parameter(description = "요청자 사원번호. 필수이고 20자 이하. Gateway가 채움", example = "HQ002")
            @NotBlank @Size(max = 20)
            String employeeNumber,

            @Parameter(description = "PO 번호", example = "PO-2026-0005")
            String poNumber,

            @Valid
            UpdatePurchaseOrderRequest req);

    @Operation(summary = "구매 주문 확정",
            description = """
        DRAFT 상태의 구매 주문(PO)을 확정(CONFIRMED)함. 확정된 PO는 공급사에 전달되는 발주이며 더 이상 수정할 수 없음
        - `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`만 확정 가능함
        - `DRAFT`일 때만 확정 가능함. 그 외 상태는 409 `INVALID_STATUS_TRANSITION`
        - `version`에는 상세 조회로 받은 값을 그대로 보냄. 검토한 뒤 다른 사람이 수정했으면 409 `CONCURRENT_MODIFICATION`이고, 바뀐 내용을 다시 확인한 뒤 확정함
        - 작성 이후 마스터가 바뀌었을 수 있으므로 확정 시점에 공급사 · 입고 창고 · 라인의 부품이 모두 활성인지 다시 확인함
        - 작성 · 수정 이후 Item 단가가 바뀌었으면 409 `PRICE_CHANGED`. `errors`에 바뀐 라인을 모두 담음 (`field`: `lines[i].unitPrice`, `i`는 상세 응답 `lines` 배열의 위치). 수정 API로 다시 저장하면 현재 단가로 다시 스냅샷되며, 바뀐 금액을 확인한 뒤 확정함
        - 확정자(`confirmedBy`)는 `X-Employee-Number` 헤더 값으로 저장됨
        - 확정되면 본사 `HQ_STAFF`에게 인앱 알림(`PO_APPROVED`)을 보냄. 커밋 후 비동기로 보내므로 알림이 실패해도 확정 결과와 응답에는 영향이 없음
        """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "확정 성공",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = PurchaseOrderResponse.class))),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                        - `VALIDATION_ERROR`: `version`이 없는 경우
                        - `VALIDATION_ERROR`: `X-User-Role`, `X-Employee-Number` 헤더가 없거나 빈 값인 경우. `X-Employee-Number`는 20자를 넘어도 해당함
                        - `EMPTY_LINE`: 라인이 하나도 없는 경우
                        - `INACTIVE_VENDOR`: 공급사가 비활성 상태인 경우
                        - `INACTIVE_WAREHOUSE`: 입고 창고가 비활성 상태인 경우
                        - `NOT_HQ_WAREHOUSE`: 입고 창고가 본사 창고가 아닌 경우
                        - `INACTIVE_ITEM`: 비활성 부품이 있는 경우
                        """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "INACTIVE_VENDOR", value = """
                                        {
                                            "code": "INACTIVE_VENDOR",
                                            "message": "활성화되지 않은 공급사입니다.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """),
                                    @ExampleObject(name = "INACTIVE_ITEM", value = """
                                        {
                                            "code": "INACTIVE_ITEM",
                                            "message": "비활성 부품입니다.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """)
                            })),

            @ApiResponse(
                    responseCode = "403",
                    description = "- `FORBIDDEN`: 역할이 `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`가 아닌 경우",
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
                    description = """
                        - `PURCHASE_ORDER_NOT_FOUND`: PO 번호가 없는 경우
                        - `VENDOR_NOT_FOUND`: 공급사가 없어진 경우
                        - `WAREHOUSE_NOT_FOUND`: 입고 창고가 없어진 경우
                        - `ITEM_NOT_FOUND`: Item에 없는 SKU가 있는 경우
                        """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "PURCHASE_ORDER_NOT_FOUND", value = """
                                {
                                    "code": "PURCHASE_ORDER_NOT_FOUND",
                                    "message": "구매 주문을 찾을 수 없습니다.",
                                    "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                }
                                """))),

            @ApiResponse(
                    responseCode = "409",
                    description = """
                        - `INVALID_STATUS_TRANSITION`: PO가 `DRAFT`가 아닌 경우 (이미 확정 · 입고 · 취소됨)
                        - `CONCURRENT_MODIFICATION`: 보낸 `version`이 현재 값과 다른 경우 (검토 뒤 다른 사람이 수정함)
                        - `PRICE_CHANGED`: 작성 · 수정 이후 부품 단가가 바뀐 경우. `errors`에 바뀐 라인 위치 · SKU · 이전 · 현재 단가
                        """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "INVALID_STATUS_TRANSITION", value = """
                                        {
                                            "code": "INVALID_STATUS_TRANSITION",
                                            "message": "현재 상태에서는 처리할 수 없습니다.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """),
                                    @ExampleObject(name = "CONCURRENT_MODIFICATION", value = """
                                        {
                                            "code": "CONCURRENT_MODIFICATION",
                                            "message": "다른 요청이 처리 중입니다. 잠시 후 다시 시도해 주세요.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """),
                                    @ExampleObject(name = "PRICE_CHANGED", value = """
                                        {
                                            "code": "PRICE_CHANGED",
                                            "message": "작성 이후 단가가 변경되었습니다. 내용을 다시 저장한 뒤 확정해 주세요.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                            "errors": [
                                                { "field": "lines[0].unitPrice", "reason": "ENG-OIL-5W30-1L 단가가 8,000원에서 9,900원으로 변경되었습니다." }
                                            ]
                                        }
                                        """),
                            })),

            @ApiResponse(
                    responseCode = "503",
                    description = "- `UPSTREAM_UNAVAILABLE`: Item 또는 Inventory 서비스에 연결할 수 없는 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "UPSTREAM_UNAVAILABLE", value = """
                                {
                                    "code": "UPSTREAM_UNAVAILABLE",
                                    "message": "연동 서비스에 일시적으로 연결할 수 없습니다.",
                                    "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                }
                                """)))
    })
    PurchaseOrderResponse confirmDraftPurchaseOrder(
            @Parameter(description = "요청자 역할. `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`만 확정 가능함. Gateway가 채움",
                    example = "HQ_MANAGER")
            String role,

            @Parameter(description = "확정자 사원번호. 필수이고 20자 이하이며 PO의 확정자(`confirmedBy`)로 저장됨. Gateway가 채움",
                    example = "HQ001")
            @NotBlank @Size(max = 20)
            String employeeNumber,

            @Parameter(description = "PO 번호", example = "PO-2026-0005")
            String poNumber,

            @Valid
            PurchaseOrderVersionRequest req);

    @Operation(summary = "구매 주문 취소",
            description = """
        구매 주문(PO)을 취소함. 취소된 PO는 삭제되지 않고 `CANCELED` 상태로 영구 보존됨
        - `ADMIN`, `HQ_MANAGER`만 취소 가능함. `HQ_STAFF`는 403 (명세: 취소는 매니저 승인 사항)
        - `DRAFT`, `CONFIRMED`에서 취소 가능함. `RECEIVED`(재고 반영됨) · `CANCELED`는 409 `INVALID_STATUS_TRANSITION`
        - `version`에는 상세 조회로 받은 값을 그대로 보냄. 다르면 409 `CONCURRENT_MODIFICATION`
        - 취소 사유(`reason`)는 필수이며 `cancelReason`으로 저장됨
        - 취소자(`canceledBy`)는 `X-Employee-Number` 헤더 값, 취소 시각(`canceledAt`)은 서버 시각
        """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "취소 성공",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = PurchaseOrderResponse.class))),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                        - `VALIDATION_ERROR`: `version`이 없거나, `reason`이 비었거나 255자를 넘는 경우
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
                                        { "field": "reason", "reason": "공백일 수 없습니다" }
                                    ]
                                }
                                """))),

            @ApiResponse(
                    responseCode = "403",
                    description = "- `FORBIDDEN`: 역할이 `ADMIN`, `HQ_MANAGER`가 아닌 경우 (`HQ_STAFF` 포함)",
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
                    description = "- `PURCHASE_ORDER_NOT_FOUND`: PO 번호가 없는 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "PURCHASE_ORDER_NOT_FOUND", value = """
                                {
                                    "code": "PURCHASE_ORDER_NOT_FOUND",
                                    "message": "구매 주문을 찾을 수 없습니다.",
                                    "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                }
                                """))),

            @ApiResponse(
                    responseCode = "409",
                    description = """
                        - `INVALID_STATUS_TRANSITION`: 이미 입고(`RECEIVED`)됐거나 취소(`CANCELED`)된 경우
                        - `CONCURRENT_MODIFICATION`: 보낸 `version`이 현재 값과 다른 경우
                        """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "INVALID_STATUS_TRANSITION", value = """
                                        {
                                            "code": "INVALID_STATUS_TRANSITION",
                                            "message": "현재 상태에서는 처리할 수 없습니다.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """),
                                    @ExampleObject(name = "CONCURRENT_MODIFICATION", value = """
                                        {
                                            "code": "CONCURRENT_MODIFICATION",
                                            "message": "다른 요청이 처리 중입니다. 잠시 후 다시 시도해 주세요.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """)
                            }))
    })
    PurchaseOrderResponse cancelPurchaseOrder(
            @Parameter(description = "요청자 역할. `ADMIN`, `HQ_MANAGER`만 취소 가능함. Gateway가 채움",
                    example = "HQ_MANAGER")
            String role,

            @Parameter(description = "취소자 사원번호. 필수이고 20자 이하이며 PO의 취소자(`canceledBy`)로 저장됨. Gateway가 채움",
                    example = "HQ001")
            @NotBlank @Size(max = 20)
            String employeeNumber,

            @Parameter(description = "PO 번호", example = "PO-2026-0005")
            String poNumber,

            @Valid
            CancelPurchaseOrderRequest req);

    @Operation(summary = "구매 주문 입고",
            description = """
        확정(CONFIRMED)된 구매 주문의 물품이 도착했을 때 입고 처리함. 입고 창고의 재고가 늘어나며 되돌릴 수 없음
        - `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`만 입고 가능함
        - `CONFIRMED`일 때만 입고 가능함. 그 외 상태는 409 `INVALID_STATUS_TRANSITION`
        - **전량 입고만 지원함.** 모든 라인을 한 번씩, 남은 수량 그대로 보내야 하며 하나라도 다르면 400 `PARTIAL_RECEIPT_NOT_SUPPORTED`
        - 입고 일자(`receivedDate`)는 물품이 실제로 도착한 날이며 오늘 이후일 수 없음. 처리 시각(`receivedAt`)은 서버 시각으로 따로 저장됨
        - 입고 처리자(`receivedBy`)는 `X-Employee-Number` 헤더 값
        - 입고 창고의 재고는 Inventory에 PO 번호 기준 멱등 키(`PO_RECEIPT:{poNumber}`)로 반영되므로, 재시도해도 재고는 한 번만 늘어남
        - Inventory 반영에 실패하면 입고 처리도 취소되어 PO는 `CONFIRMED`로 남음
        - 입고되면 본사 `HQ_MANAGER`, `HQ_STAFF`에게 인앱 알림(`PO_RECEIVED`)을 보냄. 커밋 후 비동기로 보내므로 알림이 실패해도 입고 결과와 응답에는 영향이 없음
        - `version`에는 상세 조회로 받은 값을 그대로 보냄. 다르면 409 `CONCURRENT_MODIFICATION`
        - 잘못 입고했다면 재고 조정으로 바로잡음
        """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "입고 성공. 모든 라인의 `receivedQuantity`가 주문 수량과 같아짐",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = PurchaseOrderResponse.class))),

            @ApiResponse(
                    responseCode = "400",
                    description = """
                        - `VALIDATION_ERROR`: `version` · `receivedDate`가 없거나, 라인이 비었거나, 라인 번호 · 수량이 1 미만이거나, 메모가 500자를 넘는 경우
                        - `VALIDATION_ERROR`: 입고 일자가 오늘 이후인 경우
                        - `VALIDATION_ERROR`: `X-User-Role`, `X-Employee-Number` 헤더가 없거나 빈 값인 경우. `X-Employee-Number`는 20자를 넘어도 해당함
                        - `PARTIAL_RECEIPT_NOT_SUPPORTED`: 빠진 라인 · 없는 라인 · 중복 라인이 있거나, 남은 수량과 다른 수량이 있는 경우
                        - `INACTIVE_WAREHOUSE`: 입고 창고가 비활성 상태인 경우 (Inventory 응답)
                        """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "PARTIAL_RECEIPT_NOT_SUPPORTED", value = """
                                        {
                                            "code": "PARTIAL_RECEIPT_NOT_SUPPORTED",
                                            "message": "전량 입고만 가능합니다. 모든 부품을 남은 수량 그대로 입력해 주세요.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """),
                                    @ExampleObject(name = "VALIDATION_ERROR (입고 일자)", value = """
                                        {
                                            "code": "VALIDATION_ERROR",
                                            "message": "입력값을 확인해 주세요.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                            "errors": [
                                                { "field": "receivedDate", "reason": "입고 일자는 오늘 이후일 수 없습니다." }
                                            ]
                                        }
                                        """)
                            })),

            @ApiResponse(
                    responseCode = "403",
                    description = "- `FORBIDDEN`: 역할이 `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`가 아닌 경우",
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
                    description = """
                        - `PURCHASE_ORDER_NOT_FOUND`: PO 번호가 없는 경우
                        - `WAREHOUSE_NOT_FOUND`: 입고 창고가 없어진 경우 (Inventory 응답)
                        """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "PURCHASE_ORDER_NOT_FOUND", value = """
                                {
                                    "code": "PURCHASE_ORDER_NOT_FOUND",
                                    "message": "구매 주문을 찾을 수 없습니다.",
                                    "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                }
                                """))),

            @ApiResponse(
                    responseCode = "409",
                    description = """
                        - `INVALID_STATUS_TRANSITION`: PO가 `CONFIRMED`가 아닌 경우 (작성 중 · 이미 입고 · 취소됨)
                        - `CONCURRENT_MODIFICATION`: 보낸 `version`이 현재 값과 다른 경우
                        """,
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "INVALID_STATUS_TRANSITION", value = """
                                        {
                                            "code": "INVALID_STATUS_TRANSITION",
                                            "message": "현재 상태에서는 처리할 수 없습니다.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """),
                                    @ExampleObject(name = "CONCURRENT_MODIFICATION", value = """
                                        {
                                            "code": "CONCURRENT_MODIFICATION",
                                            "message": "다른 요청이 처리 중입니다. 잠시 후 다시 시도해 주세요.",
                                            "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                        }
                                        """)
                            })),

            @ApiResponse(
                    responseCode = "503",
                    description = "- `UPSTREAM_UNAVAILABLE`: Inventory 서비스에 연결할 수 없거나 반영에 실패한 경우. PO는 `CONFIRMED`로 남으며 같은 요청으로 다시 시도하면 됨",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "UPSTREAM_UNAVAILABLE", value = """
                                {
                                    "code": "UPSTREAM_UNAVAILABLE",
                                    "message": "연동 서비스에 일시적으로 연결할 수 없습니다.",
                                    "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47"
                                }
                                """)))
    })
    PurchaseOrderResponse receivePurchaseOrder(
            @Parameter(description = "요청자 역할. `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`만 입고 가능함. Gateway가 채움",
                    example = "HQ_STAFF")
            String role,

            @Parameter(description = "입고 처리자 사원번호. 필수이고 20자 이하이며 `receivedBy`로 저장됨. Gateway가 채움",
                    example = "HQ002")
            @NotBlank @Size(max = 20)
            String employeeNumber,

            @Parameter(description = "PO 번호", example = "PO-2026-0003")
            String poNumber,

            @Valid
            ReceivePurchaseOrderRequest req);

    @Operation(summary = "구매 주문 요약(KPI) 조회",
            description = """
        구매 주문 화면 상단 카드에 보여줄 건수를 조회함
        - `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`만 조회 가능함
        - 목록 검색 조건(기간 · 상태 · 공급사)과 상관없이 전체 PO 기준으로 셈
        - `activeCount`(전체): 취소(`CANCELED`)를 제외한 PO 수
        - `draftCount`(작성 중): `DRAFT` PO 수. 화면의 '확정 전'
        - `inTransitCount`(도착 예정): `CONFIRMED` PO 수. 확정됐고 아직 입고되지 않은 PO
        - `delayedCount`(지연): `CONFIRMED`이면서 도착 예정일이 오늘(서울 기준)보다 이전인 PO 수
          - 도착 예정일 당일은 지연이 아니며, 다음 날부터 지연으로 셈
          - 도착 예정일이 없는 PO는 세지 않음
          - 지연 건수는 도착 예정 건수에 포함됨
        """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "조회 성공",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = PurchaseOrderKpiResponse.class),
                            examples = @ExampleObject(value = """
                                {
                                    "activeCount": 9,
                                    "draftCount": 3,
                                    "inTransitCount": 4,
                                    "delayedCount": 0
                                }
                                """))),

            @ApiResponse(
                    responseCode = "400",
                    description = "- `VALIDATION_ERROR`: `X-User-Role` 헤더가 없는 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class))),

            @ApiResponse(
                    responseCode = "403",
                    description = "- `FORBIDDEN`: 역할이 `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`가 아닌 경우",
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
    PurchaseOrderKpiResponse getKpi(
            @Parameter(description = "요청자 역할. `ADMIN`, `HQ_MANAGER`, `HQ_STAFF`만 조회 가능함. Gateway가 채움",
                    example = "HQ_STAFF")
            String role);
}
