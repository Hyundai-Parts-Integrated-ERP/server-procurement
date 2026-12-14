package org.allright.serverprocurement.vendor.controller;

import org.allright.serverprocurement.global.auth.AuthHeaders;
import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.global.exception.GlobalExceptionHandler;
import org.allright.serverprocurement.vendor.dto.CreateVendorRequest;
import org.allright.serverprocurement.vendor.dto.VendorResponse;
import org.allright.serverprocurement.vendor.exception.VendorErrorCode;
import org.allright.serverprocurement.vendor.service.VendorService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
}