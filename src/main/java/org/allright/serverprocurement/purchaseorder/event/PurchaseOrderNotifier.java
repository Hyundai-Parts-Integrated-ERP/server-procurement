package org.allright.serverprocurement.purchaseorder.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.allright.serverprocurement.purchaseorder.client.NotificationClient;
import org.allright.serverprocurement.purchaseorder.client.NotificationRequest;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class PurchaseOrderNotifier {

    private final NotificationClient notificationClient;

    // 이 메서드를 직접적으로 호출하는 코드는 없다. Spring이 파라미터 타입을 보고 PurchaseOrderConfirmedEvent가 발행되면 실행한다.
    //      Async: asynchronous(비동기)로써, 별도 스레드에서 실행한다. 사용자가 알림 전송을 기다리지 않도록 한다.
    //      TransactionalEventListener: 이벤트를 받는 메서드임을 명시. Spring이 이 메서드를 구독자로 등록한다.
    //          트랜잭션 결과가 정해질 때까지 기다렸다가 실행한다.
    //          여담으로 @EventListener는 publishEvent()를 부르는 즉시 실행된다. 이는 커밋 실패 시 확정되지 않은 알람이 갈 수도 있다.
    //              TransactionPhase.AFTER_COMMIT: 트랜잭션이 커밋된 뒤 실행하라고 명시
    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onConfirmed(PurchaseOrderConfirmedEvent event) {
        String expected = event.expectedDate() == null ? "미정" : event.expectedDate().toString();

        try {
            notificationClient.publish(new NotificationRequest(
                    "PO_APPROVED",
                    "NORMAL",
                    new NotificationRequest.Recipients(List.of("HQ_STAFF"), "HQ"),
                    "구매 주문 확정",
                    "%s(%s)이 확정되었습니다. 입고 예정일: %s"
                            .formatted(event.poNumber(), event.vendorName(), expected),
                    "PO",
                    event.poNumber(),
                    List.of("INAPP"),
                    "procurement:po-confirmed:" + event.poNumber()
            ), event.confirmedBy(), event.traceId());

            log.info("구매 주문 확정 알림 발행 성공 poNumber={} traceId={}", event.poNumber(), event.traceId());
        } catch (RuntimeException e) {
            log.warn("구매 주문 확정 알림 발행 실패 poNumber={} traceId={}", event.poNumber(), event.traceId(), e);
        }
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onReceived(PurchaseOrderReceivedEvent event) {
        try {
            notificationClient.publish(new NotificationRequest(
                    "PO_RECEIVED",
                    "NORMAL",
                    new NotificationRequest.Recipients(List.of("HQ_MANAGER", "HQ_STAFF"), "HQ"),
                    "구매 주문 입고 완료",
                    "%s(%s)이 %s에 입고되었습니다. 총 수량: %,d"
                            .formatted(event.poNumber(), event.vendorName(), event.warehouseName(),
                                    event.totalQuantity()),
                    "PO",
                    event.poNumber(),
                    List.of("INAPP"),
                    "procurement:po-received:" + event.poNumber()
            ), event.receivedBy(), event.traceId());

            log.info("구매 주문 입고 알림 발행 성공 poNumber={} traceId={}", event.poNumber(), event.traceId());
        } catch (RuntimeException e) {
            log.warn("구매 주문 입고 알림 발행 실패 poNumber={} traceId={}", event.poNumber(), event.traceId(), e);
        }
    }
}
