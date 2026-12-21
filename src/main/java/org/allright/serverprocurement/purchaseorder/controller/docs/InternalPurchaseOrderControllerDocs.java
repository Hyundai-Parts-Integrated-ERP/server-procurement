package org.allright.serverprocurement.purchaseorder.controller.docs;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.allright.serverprocurement.global.auth.AuthHeaders;
import org.allright.serverprocurement.global.exception.ErrorResponse;
import org.allright.serverprocurement.purchaseorder.dto.response.DashboardSummaryResponse;
import org.allright.serverprocurement.purchaseorder.dto.response.PurchaseOrderActivityResponse;
import org.springframework.http.MediaType;

import java.util.List;

@Tag(name = "Procurement (Internal)", description = "서비스 간 내부 호출 전용")
public interface InternalPurchaseOrderControllerDocs {
    String JSON = MediaType.APPLICATION_JSON_VALUE;

    @Operation(summary = "대시보드용 구매 주문 요약 조회",
            description = """
            본사 대시보드(DA-01) 집계를 위해 Sales 서비스가 호출하는 내부 API
            - Gateway를 거치지 않으며, `X-Internal-Token` 헤더로 인증함 (역할 검사 없음)
            - 오늘 날짜는 서울 기준으로 계산함
            - `inProgressCount`(진행 중): `CONFIRMED` PO 수 (지연 포함)
            - `arrivingWithin7DaysCount`(7일 이내 도착 예정): `CONFIRMED`이고 오늘 ≤ 도착 예정일 ≤ 오늘+7 (지연 제외)
            - `delayedCount`(지연): `CONFIRMED`이고 도착 예정일 < 오늘. 도착 예정일이 없는 PO는 제외
            - `draftCount`(작성 중): `DRAFT` PO 수
            - `statusCounts`: 모든 상태의 건수. 0건인 상태도 0으로 포함
            - `delayed`: 지연 PO 중 오래 밀린 순으로 최대 5건. 전체 건수는 `delayedCount`로 확인
              - `delayDays`: 오늘 − 도착 예정일 (일 단위)
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "조회 성공",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = DashboardSummaryResponse.class),
                            examples = @ExampleObject(value = """
                                    {
                                        "inProgressCount": 2,
                                        "arrivingWithin7DaysCount": 1,
                                        "delayedCount": 1,
                                        "draftCount": 1,
                                        "statusCounts": { "DRAFT": 1, "CONFIRMED": 2, "RECEIVED": 12, "CANCELED": 0 },
                                        "delayed": [
                                            { "poNo": "PO-2026-0119", "vendorName": "만도오토", "expectedDate": "2026-12-18", "delayDays": 2 }
                                        ]
                                    }
                                    """))),

            @ApiResponse(
                    responseCode = "401",
                    description = "- `UNAUTHENTICATED`: `X-Internal-Token` 헤더가 없거나 값이 다른 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "UNAUTHENTICATED", value = """
                                    {
                                        "code": "UNAUTHENTICATED",
                                        "message": "인증이 필요합니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                        "errors": []
                                    }
                                    """)))
    })
    @Parameter(name = AuthHeaders.INTERNAL_TOKEN, in = ParameterIn.HEADER, required = true,
            description = "서비스 간 공유 시크릿", example = "internal-token")
    DashboardSummaryResponse getDashboard();

    @Operation(summary = "사용자별 구매 주문 활동 조회",
            description = """
            마이페이지의 내 활동 표시를 위해 User 서비스가 호출하는 내부 API
            - Gateway를 거치지 않으며, `X-Internal-Token` 헤더로 인증함 (역할 검사 없음)
            - `employeeNumber` 사번이 직접 처리한 활동만 최신순으로 최대 5건 조회함
            - 처리 시각이 같으면 나중에 기록된 활동이 먼저 나옴 (예: 작성과 동시에 확정하면 `CONFIRMED`, `CREATED` 순)
            - 활동이 없거나 존재하지 않는 사번이면 빈 배열(`[]`)로 응답함
            - Sales의 지점 발주 활동 API(`/internal/sales-orders/activities`)와 같은 형식으로 응답함
              - `orderType`: 항상 `PO`
              - `orderNumber`: 구매 주문 번호
              - `action`: `CREATED`(작성), `MODIFIED`(수정), `CONFIRMED`(확정), `RECEIVED`(입고), `CANCELED`(취소)
              - `occurredAt`: 처리 시각
            """)
    @ApiResponses({
            @ApiResponse(
                    responseCode = "200",
                    description = "조회 성공",
                    content = @Content(
                            mediaType = JSON,
                            array = @ArraySchema(schema = @Schema(implementation = PurchaseOrderActivityResponse.class)),
                            examples = @ExampleObject(value = """
                                    [
                                        { "orderType": "PO", "orderNumber": "PO-2026-0012", "action": "CONFIRMED", "occurredAt": "2026-12-21T14:30:00+09:00" },
                                        { "orderType": "PO", "orderNumber": "PO-2026-0012", "action": "CREATED", "occurredAt": "2026-12-21T14:10:00+09:00" }
                                    ]
                                    """))),

            @ApiResponse(
                    responseCode = "400",
                    description = "- `VALIDATION_ERROR`: `employeeNumber` 파라미터가 없는 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class))),

            @ApiResponse(
                    responseCode = "401",
                    description = "- `UNAUTHENTICATED`: `X-Internal-Token` 헤더가 없거나 값이 다른 경우",
                    content = @Content(
                            mediaType = JSON,
                            schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "UNAUTHENTICATED", value = """
                                    {
                                        "code": "UNAUTHENTICATED",
                                        "message": "인증이 필요합니다.",
                                        "traceId": "3f2c8a1e-7b4d-4e9a-9c21-5d6f0b8e1a47",
                                        "errors": []
                                    }
                                    """)))
    })
    @Parameter(name = AuthHeaders.INTERNAL_TOKEN, in = ParameterIn.HEADER, required = true,
            description = "서비스 간 공유 시크릿", example = "internal-token")
    List<PurchaseOrderActivityResponse> getPurchaseOrderActivities(
            @Parameter(description = "활동을 조회할 사용자의 사번", example = "HQ001")
            String employeeNumber);
}
