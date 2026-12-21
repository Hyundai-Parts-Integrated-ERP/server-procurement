package org.allright.serverprocurement.purchaseorder.service;

import org.allright.serverprocurement.global.exception.BusinessException;
import org.allright.serverprocurement.global.exception.CommonErrorCode;
import org.allright.serverprocurement.purchaseorder.domain.PurchaseOrderStatus;
import org.allright.serverprocurement.purchaseorder.dto.request.CreatePurchaseOrderLineRequest;
import org.allright.serverprocurement.purchaseorder.dto.request.CreatePurchaseOrderRequest;
import org.allright.serverprocurement.purchaseorder.dto.response.PurchaseOrderResponse;
import org.allright.serverprocurement.purchaseorder.exception.PurchaseOrderErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PurchaseOrderFacadeTest {

    static final String KEY = "7c1d2c1e-5b8a-4f0e-9a3d-2f6b1c9e4d10";
    static final CreatePurchaseOrderRequest REQ = new CreatePurchaseOrderRequest(
            "V001", "WH-HQ-001", LocalDate.of(2026, 12, 20), null, false,
            List.of(new CreatePurchaseOrderLineRequest("ENG-OIL-5W30-1L", 10)));
    static final PurchaseOrderResponse RESPONSE = PurchaseOrderResponse.builder()
            .poNumber("PO-2026-0003").status(PurchaseOrderStatus.DRAFT).lines(List.of()).build();

    @Mock
    PurchaseOrderService service;

    @InjectMocks
    PurchaseOrderFacade facade;

    @Test
    @DisplayName("충돌이 없으면 서비스 결과를 그대로 돌려준다")
    void passThrough() {
        when(service.createPurchaseOrder("HQ002", KEY, REQ)).thenReturn(RESPONSE);

        assertThat(facade.createPurchaseOrder("HQ002", KEY, REQ)).isEqualTo(RESPONSE);
        verify(service, never()).findReplay(any(), any());
    }

    @Test
    @DisplayName("unique 위반 뒤 같은 키의 PO가 있으면 그 결과를 돌려준다")
    void conflict_replay() {
        when(service.createPurchaseOrder("HQ002", KEY, REQ))
                .thenThrow(new DataIntegrityViolationException("uk_purchase_orders_idempotency_key"));
        when(service.findReplay(KEY, REQ)).thenReturn(Optional.of(RESPONSE));

        assertThat(facade.createPurchaseOrder("HQ002", KEY, REQ)).isEqualTo(RESPONSE);
    }

    @Test
    @DisplayName("unique 위반 뒤 같은 키의 PO가 없으면(번호 충돌) CONCURRENT_MODIFICATION")
    void conflict_poNumber() {
        when(service.createPurchaseOrder("HQ002", KEY, REQ))
                .thenThrow(new DataIntegrityViolationException("uk_purchase_orders_po_number"));
        when(service.findReplay(KEY, REQ)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> facade.createPurchaseOrder("HQ002", KEY, REQ))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.CONCURRENT_MODIFICATION);
    }

    @Test
    @DisplayName("unique 위반 뒤 같은 키에 다른 본문이 저장돼 있으면 IDEMPOTENCY_KEY_REUSED")
    void conflict_reusedKey() {
        when(service.createPurchaseOrder("HQ002", KEY, REQ))
                .thenThrow(new DataIntegrityViolationException("uk_purchase_orders_idempotency_key"));
        when(service.findReplay(KEY, REQ))
                .thenThrow(new BusinessException(PurchaseOrderErrorCode.IDEMPOTENCY_KEY_REUSED));

        assertThatThrownBy(() -> facade.createPurchaseOrder("HQ002", KEY, REQ))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(PurchaseOrderErrorCode.IDEMPOTENCY_KEY_REUSED);
    }

    @Test
    @DisplayName("비즈니스 예외는 수습하지 않고 그대로 올린다")
    void businessException_notCaught() {
        when(service.createPurchaseOrder("HQ002", KEY, REQ))
                .thenThrow(new BusinessException(PurchaseOrderErrorCode.DUPLICATE_SKU));

        assertThatThrownBy(() -> facade.createPurchaseOrder("HQ002", KEY, REQ))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(PurchaseOrderErrorCode.DUPLICATE_SKU);
        verify(service, never()).findReplay(any(), any());
    }
}