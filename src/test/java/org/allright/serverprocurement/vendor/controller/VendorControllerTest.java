package org.allright.serverprocurement.vendor.controller;

import org.allright.serverprocurement.global.auth.AuthHeaders;
import org.allright.serverprocurement.global.dto.PageResponse;
import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.global.exception.CommonErrorCode;
import org.allright.serverprocurement.global.exception.GlobalExceptionHandler;
import org.allright.serverprocurement.vendor.dto.request.ChangeVendorStatusRequest;
import org.allright.serverprocurement.vendor.dto.request.CreateVendorRequest;
import org.allright.serverprocurement.vendor.dto.request.UpdateVendorRequest;
import org.allright.serverprocurement.vendor.dto.request.VendorSearchRequest;
import org.allright.serverprocurement.vendor.dto.response.VendorResponse;
import org.allright.serverprocurement.vendor.dto.response.VendorSummaryResponse;
import org.allright.serverprocurement.vendor.exception.VendorErrorCode;
import org.allright.serverprocurement.vendor.service.VendorService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class VendorControllerTest {

    static final String URL = "/api/v1/procurement/vendors";
    static final String BODY = """
            {
              "code": "VD-002",
              "name": "만도오토",
              "address": "경기도 평택시",
              "contactPerson": "김대리",
              "phone": "02-000-0000",
              "paymentTerms": "월말 마감 익월 30일"
            }
            """;

    @Mock
    VendorService vendorService;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new VendorController(vendorService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
                .build();
    }

    MockHttpServletRequestBuilder create(String role, String body) {
        return post(URL)
                .contentType(MediaType.APPLICATION_JSON)
                .header(AuthHeaders.ROLE, role)
                .header(AuthHeaders.EMPLOYEE_NUMBER, "HQ001")
                .content(body);
    }

    @Nested
    @DisplayName("등록")
    class Create {

        @Test
        @DisplayName("HQ_MANAGER면 201이고 요청을 서비스에 넘긴다")
        void created() throws Exception {
            when(vendorService.createVendor(any(), any())).thenReturn(VendorResponse.builder()
                    .code("VD-002").name("만도오토").active(true).version(0L).build());

            mockMvc.perform(create("HQ_MANAGER", BODY))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.code").value("VD-002"))
                    .andExpect(jsonPath("$.active").value(true));

            verify(vendorService).createVendor("HQ001", new CreateVendorRequest(
                    "VD-002", "만도오토", "경기도 평택시", "김대리", "02-000-0000", "월말 마감 익월 30일"));
        }

        @Test
        @DisplayName("HQ_STAFF면 403")
        void staffForbidden() throws Exception {
            mockMvc.perform(create("HQ_STAFF", BODY))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));

            verifyNoInteractions(vendorService);
        }

        @Test
        @DisplayName("지점 역할이면 403")
        void branchForbidden() throws Exception {
            mockMvc.perform(create("BRANCH_MANAGER", BODY))
                    .andExpect(status().isForbidden());

            verifyNoInteractions(vendorService);
        }

        @Test
        @DisplayName("주소가 없으면 400")
        void missingAddress() throws Exception {
            mockMvc.perform(create("HQ_MANAGER", """
                            { "code": "VD-002", "name": "만도오토", "phone": "02-000-0000" }
                            """))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.errors[0].field").value("address"));

            verifyNoInteractions(vendorService);
        }

        @Test
        @DisplayName("코드가 10자를 넘으면 400")
        void codeTooLong() throws Exception {
            mockMvc.perform(create("HQ_MANAGER", BODY.replace("VD-002", "VD-00000002")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("code"));

            verifyNoInteractions(vendorService);
        }

        @Test
        @DisplayName("코드가 중복이면 409 DUPLICATE_VENDOR_CODE")
        void duplicate() throws Exception {
            when(vendorService.createVendor(any(), any()))
                    .thenThrow(new BusinessException(VendorErrorCode.DUPLICATE_VENDOR_CODE));

            mockMvc.perform(create("HQ_MANAGER", BODY))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("DUPLICATE_VENDOR_CODE"));
        }
    }

    @Nested
    @DisplayName("목록 조회")
    class Search {

        @Test
        @DisplayName("조건이 없으면 0페이지 · 20개 · 최신순으로 서비스에 넘긴다")
        void defaults() throws Exception {
            when(vendorService.getVendors(any(), any()))
                    .thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

            mockMvc.perform(get(URL).header(AuthHeaders.ROLE, "HQ_STAFF"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.size").value(20));

            verify(vendorService).getVendors(
                    new VendorSearchRequest(null, null),
                    PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt")));
        }

        @Test
        @DisplayName("검색 조건과 페이지 · 정렬을 바인딩한다")
        void bindsParams() throws Exception {
            when(vendorService.getVendors(any(), any()))
                    .thenReturn(new PageResponse<>(List.of(), 1, 50, 0, 0));

            mockMvc.perform(get(URL).header(AuthHeaders.ROLE, "HQ_STAFF")
                            .param("keyword", "만도")
                            .param("active", "false")
                            .param("page", "1")
                            .param("size", "50")
                            .param("sort", "name,asc"))
                    .andExpect(status().isOk());

            verify(vendorService).getVendors(
                    new VendorSearchRequest("만도", false),
                    PageRequest.of(1, 50, Sort.by(Sort.Direction.ASC, "name")));
        }

        @Test
        @DisplayName("응답에 확정 PO 건수를 담는다")
        void returnsConfirmedCount() throws Exception {
            when(vendorService.getVendors(any(), any())).thenReturn(new PageResponse<>(
                    List.of(VendorSummaryResponse.builder()
                            .code("VD-002").name("만도오토").active(true).version(0L)
                            .statusConfirmedCount(2).build()),
                    0, 20, 1, 1));

            mockMvc.perform(get(URL).header(AuthHeaders.ROLE, "HQ_MANAGER"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].code").value("VD-002"))
                    .andExpect(jsonPath("$.content[0].statusConfirmedCount").value(2))
                    .andExpect(jsonPath("$.totalElements").value(1));
        }

        @Test
        @DisplayName("지점 역할이면 403")
        void branchForbidden() throws Exception {
            mockMvc.perform(get(URL).header(AuthHeaders.ROLE, "BRANCH_STAFF"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));

            verifyNoInteractions(vendorService);
        }

        @Test
        @DisplayName("keyword가 20자를 넘으면 400")
        void keywordTooLong() throws Exception {
            mockMvc.perform(get(URL).header(AuthHeaders.ROLE, "HQ_STAFF").param("keyword", "k".repeat(21)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("keyword"));

            verifyNoInteractions(vendorService);
        }

        @Test
        @DisplayName("active가 불리언으로 바꿀 수 없는 값이면 400")
        void invalidActive() throws Exception {
            mockMvc.perform(get(URL).header(AuthHeaders.ROLE, "HQ_STAFF").param("active", "maybe"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

            verifyNoInteractions(vendorService);
        }
    }

    @Nested
    @DisplayName("상세 조회")
    class Detail {

        @Test
        @DisplayName("본사 역할이면 200과 공급사를 돌려준다")
        void ok() throws Exception {
            when(vendorService.getVendor("VD-002")).thenReturn(VendorResponse.builder()
                    .code("VD-002").name("만도오토").paymentTerms("월말 마감 익월 30일")
                    .active(false).version(3L).build());

            mockMvc.perform(get(URL + "/VD-002").header(AuthHeaders.ROLE, "HQ_STAFF"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value("VD-002"))
                    .andExpect(jsonPath("$.paymentTerms").value("월말 마감 익월 30일"))
                    .andExpect(jsonPath("$.active").value(false))
                    .andExpect(jsonPath("$.version").value(3));
        }

        @Test
        @DisplayName("지점 역할이면 403이고 서비스를 호출하지 않는다")
        void branchForbidden() throws Exception {
            mockMvc.perform(get(URL + "/VD-002").header(AuthHeaders.ROLE, "BRANCH_MANAGER"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));

            verifyNoInteractions(vendorService);
        }

        @Test
        @DisplayName("역할 헤더가 없으면 400")
        void missingRole() throws Exception {
            mockMvc.perform(get(URL + "/VD-002"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

            verifyNoInteractions(vendorService);
        }

        @Test
        @DisplayName("없는 공급사면 404 VENDOR_NOT_FOUND")
        void notFound() throws Exception {
            when(vendorService.getVendor("VD-999"))
                    .thenThrow(new BusinessException(VendorErrorCode.VENDOR_NOT_FOUND));

            mockMvc.perform(get(URL + "/VD-999").header(AuthHeaders.ROLE, "HQ_MANAGER"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("VENDOR_NOT_FOUND"));
        }
    }

    @Nested
    @DisplayName("수정")
    class Modify {

        static final String UPDATE_BODY = """
                {
                  "name": "만도오토(주)",
                  "address": "경기도 평택시 포승읍",
                  "contactPerson": "이과장",
                  "phone": "031-000-0000",
                  "paymentTerms": "익월 말일 지급",
                  "version": 1
                }
                """;

        MockHttpServletRequestBuilder modify(String role, String body) {
            return put(URL + "/VD-002")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(AuthHeaders.ROLE, role)
                    .header(AuthHeaders.EMPLOYEE_NUMBER, "HQ001")
                    .content(body);
        }

        @Test
        @DisplayName("HQ_MANAGER면 200이고 사번 · 코드 · 요청을 서비스에 넘긴다")
        void ok() throws Exception {
            when(vendorService.modifyVendor(any(), any(), any())).thenReturn(VendorResponse.builder()
                    .code("VD-002").name("만도오토(주)").active(true).version(2L).build());

            mockMvc.perform(modify("HQ_MANAGER", UPDATE_BODY))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.name").value("만도오토(주)"))
                    .andExpect(jsonPath("$.version").value(2));

            verify(vendorService).modifyVendor("HQ001", "VD-002", new UpdateVendorRequest(
                    "만도오토(주)", "경기도 평택시 포승읍", "이과장", "031-000-0000", "익월 말일 지급", 1L));
        }

        @Test
        @DisplayName("HQ_STAFF면 403")
        void staffForbidden() throws Exception {
            mockMvc.perform(modify("HQ_STAFF", UPDATE_BODY))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));

            verifyNoInteractions(vendorService);
        }

        @Test
        @DisplayName("지점 역할이면 403")
        void branchForbidden() throws Exception {
            mockMvc.perform(modify("BRANCH_MANAGER", UPDATE_BODY))
                    .andExpect(status().isForbidden());

            verifyNoInteractions(vendorService);
        }

        @Test
        @DisplayName("주소가 없으면 400")
        void missingAddress() throws Exception {
            mockMvc.perform(modify("HQ_MANAGER", """
                            { "name": "만도오토", "phone": "02-000-0000", "version": 1 }
                            """))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.errors[0].field").value("address"));

            verifyNoInteractions(vendorService);
        }

        @Test
        @DisplayName("version이 없으면 400")
        void missingVersion() throws Exception {
            mockMvc.perform(modify("HQ_MANAGER", UPDATE_BODY.replace(",\n  \"version\": 1", "")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("version"));

            verifyNoInteractions(vendorService);
        }

        @Test
        @DisplayName("없는 공급사면 404 VENDOR_NOT_FOUND")
        void notFound() throws Exception {
            when(vendorService.modifyVendor(any(), any(), any()))
                    .thenThrow(new BusinessException(VendorErrorCode.VENDOR_NOT_FOUND));

            mockMvc.perform(modify("HQ_MANAGER", UPDATE_BODY))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("VENDOR_NOT_FOUND"));
        }

        @Test
        @DisplayName("version이 다르면 409 CONCURRENT_MODIFICATION")
        void staleVersion() throws Exception {
            when(vendorService.modifyVendor(any(), any(), any()))
                    .thenThrow(new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION));

            mockMvc.perform(modify("HQ_MANAGER", UPDATE_BODY))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        }
    }

    @Nested
    @DisplayName("활성 상태 변경")
    class ChangeStatus {

        static final String STATUS_BODY = """
                { "active": false, "version": 1 }
                """;

        MockHttpServletRequestBuilder changeStatus(String role, String body) {
            return patch(URL + "/VD-002/active")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(AuthHeaders.ROLE, role)
                    .header(AuthHeaders.EMPLOYEE_NUMBER, "HQ001")
                    .content(body);
        }

        @Test
        @DisplayName("HQ_MANAGER면 200이고 사번 · 코드 · 요청을 서비스에 넘긴다")
        void ok() throws Exception {
            when(vendorService.changeVendorStatus(any(), any(), any())).thenReturn(VendorResponse.builder()
                    .code("VD-002").name("만도오토").active(false).version(2L).build());

            mockMvc.perform(changeStatus("HQ_MANAGER", STATUS_BODY))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.active").value(false))
                    .andExpect(jsonPath("$.version").value(2));

            verify(vendorService).changeVendorStatus("HQ001", "VD-002",
                    new ChangeVendorStatusRequest(false, 1L));
        }

        @Test
        @DisplayName("HQ_STAFF면 403")
        void staffForbidden() throws Exception {
            mockMvc.perform(changeStatus("HQ_STAFF", STATUS_BODY))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("FORBIDDEN"));

            verifyNoInteractions(vendorService);
        }

        @Test
        @DisplayName("지점 역할이면 403")
        void branchForbidden() throws Exception {
            mockMvc.perform(changeStatus("BRANCH_MANAGER", STATUS_BODY))
                    .andExpect(status().isForbidden());

            verifyNoInteractions(vendorService);
        }

        @Test
        @DisplayName("active가 없으면 400이고 비활성화되지 않는다")
        void missingActive() throws Exception {
            mockMvc.perform(changeStatus("HQ_MANAGER", """
                            { "version": 1 }
                            """))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                    .andExpect(jsonPath("$.errors[0].field").value("active"));

            verifyNoInteractions(vendorService);
        }

        @Test
        @DisplayName("version이 없으면 400")
        void missingVersion() throws Exception {
            mockMvc.perform(changeStatus("HQ_MANAGER", """
                            { "active": false }
                            """))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors[0].field").value("version"));

            verifyNoInteractions(vendorService);
        }

        @Test
        @DisplayName("없는 공급사면 404 VENDOR_NOT_FOUND")
        void notFound() throws Exception {
            when(vendorService.changeVendorStatus(any(), any(), any()))
                    .thenThrow(new BusinessException(VendorErrorCode.VENDOR_NOT_FOUND));

            mockMvc.perform(changeStatus("HQ_MANAGER", STATUS_BODY))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("VENDOR_NOT_FOUND"));
        }

        @Test
        @DisplayName("version이 다르면 409 CONCURRENT_MODIFICATION")
        void staleVersion() throws Exception {
            when(vendorService.changeVendorStatus(any(), any(), any()))
                    .thenThrow(new BusinessException(CommonErrorCode.CONCURRENT_MODIFICATION));

            mockMvc.perform(changeStatus("HQ_MANAGER", STATUS_BODY))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
        }
    }
}