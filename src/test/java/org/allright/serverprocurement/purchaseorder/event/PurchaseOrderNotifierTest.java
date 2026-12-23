package org.allright.serverprocurement.purchaseorder.event;

import org.allright.serverprocurement.purchaseorder.client.NotificationClient;
import org.allright.serverprocurement.purchaseorder.client.NotificationRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.ResourceAccessException;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class PurchaseOrderNotifierTest {

    @Mock
    NotificationClient notificationClient;

    @InjectMocks
    PurchaseOrderNotifier notifier;

    static PurchaseOrderConfirmedEvent confirmed(LocalDate expectedDate) {
        return new PurchaseOrderConfirmedEvent("PO-2026-0005", "한빛부품", expectedDate, "HQ001", "trace-1");
    }

    static PurchaseOrderReceivedEvent received() {
        return new PurchaseOrderReceivedEvent("PO-2026-0005", "한빛부품", "서울 창고", 1250, "HQ001", "trace-1");
    }

    NotificationRequest publishedRequest() {
        ArgumentCaptor<NotificationRequest> captor = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(notificationClient).publish(captor.capture(), eq("HQ001"), eq("trace-1"));
        return captor.getValue();
    }

    @Test
    @DisplayName("확정된 PO를 본사 HQ_STAFF에게 PO_APPROVED로 알린다")
    void onConfirmed() {
        notifier.onConfirmed(confirmed(LocalDate.of(2026, 12, 20)));

        assertThat(publishedRequest()).isEqualTo(new NotificationRequest(
                "PO_APPROVED", "NORMAL",
                new NotificationRequest.Recipients(List.of("HQ_STAFF"), "HQ"),
                "구매 주문 확정",
                "PO-2026-0005(한빛부품)이 확정되었습니다. 입고 예정일: 2026-12-20",
                "PO", "PO-2026-0005", List.of("INAPP"),
                "procurement:po-confirmed:PO-2026-0005"));
    }

    @Test
    @DisplayName("입고 예정일이 없으면 미정으로 표시한다")
    void onConfirmed_withoutExpectedDate() {
        notifier.onConfirmed(confirmed(null));

        assertThat(publishedRequest().body()).endsWith("입고 예정일: 미정");
    }

    @Test
    @DisplayName("알림 전송이 실패해도 예외를 밖으로 던지지 않는다")
    void onConfirmed_failureSwallowed() {
        doThrow(new ResourceAccessException("Notification 연결 실패"))
                .when(notificationClient).publish(any(), anyString(), anyString());

        assertThatCode(() -> notifier.onConfirmed(confirmed(null))).doesNotThrowAnyException();
        verify(notificationClient).publish(any(), anyString(), anyString());
    }

    @Test
    @DisplayName("입고된 PO를 본사 HQ_MANAGER · HQ_STAFF에게 PO_RECEIVED로 알린다")
    void onReceived() {
        notifier.onReceived(received());

        assertThat(publishedRequest()).isEqualTo(new NotificationRequest(
                "PO_RECEIVED", "NORMAL",
                new NotificationRequest.Recipients(List.of("HQ_MANAGER", "HQ_STAFF"), "HQ"),
                "구매 주문 입고 완료",
                "PO-2026-0005(한빛부품)이 서울 창고에 입고되었습니다. 총 수량: 1,250",
                "PO", "PO-2026-0005", List.of("INAPP"),
                "procurement:po-received:PO-2026-0005"));
    }

    @Test
    @DisplayName("입고 알림 전송이 실패해도 예외를 밖으로 던지지 않는다")
    void onReceived_failureSwallowed() {
        doThrow(new ResourceAccessException("Notification 연결 실패"))
                .when(notificationClient).publish(any(), anyString(), anyString());

        assertThatCode(() -> notifier.onReceived(received())).doesNotThrowAnyException();
        verify(notificationClient).publish(any(), anyString(), anyString());
    }
}
