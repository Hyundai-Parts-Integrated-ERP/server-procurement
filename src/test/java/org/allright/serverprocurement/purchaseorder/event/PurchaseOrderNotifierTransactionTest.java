package org.allright.serverprocurement.purchaseorder.event;

import org.allright.serverprocurement.global.config.AsyncConfig;
import org.allright.serverprocurement.purchaseorder.client.NotificationClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

// 이벤트가 트랜잭션 결과에 따라 실제로 전달되는지 확인한다. DB 없이 트랜잭션 흐름만 재현한다.
@SpringJUnitConfig({
        AsyncConfig.class,
        PurchaseOrderNotifier.class,
        PurchaseOrderNotifierTransactionTest.TransactionConfig.class
})
class PurchaseOrderNotifierTransactionTest {

    static final PurchaseOrderConfirmedEvent CONFIRMED = new PurchaseOrderConfirmedEvent(
            "PO-2026-0005", "한빛부품", LocalDate.of(2026, 12, 20), "HQ001", "trace-1");
    static final PurchaseOrderReceivedEvent RECEIVED = new PurchaseOrderReceivedEvent(
            "PO-2026-0005", "한빛부품", "서울 창고", 10, "HQ002", "trace-2");

    static Stream<Object> events() {
        return Stream.of(CONFIRMED, RECEIVED);
    }

    @MockitoBean
    NotificationClient notificationClient;

    @Autowired
    ApplicationEventPublisher eventPublisher;

    @Autowired
    PlatformTransactionManager transactionManager;

    @ParameterizedTest
    @MethodSource("events")
    @DisplayName("커밋된 뒤에 요청과 다른 스레드에서 알림을 보낸다")
    void sendsAfterCommitOnAnotherThread(Object event) throws Exception {
        CompletableFuture<Thread> sender = new CompletableFuture<>();
        doAnswer(invocation -> {
            sender.complete(Thread.currentThread());
            return null;
        }).when(notificationClient).publish(any(), anyString(), anyString());

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            eventPublisher.publishEvent(event);
            verifyNoInteractions(notificationClient);   // 커밋 전에는 보내지 않는다
        });

        assertThat(sender.get(5, TimeUnit.SECONDS)).isNotSameAs(Thread.currentThread());
    }

    @ParameterizedTest
    @MethodSource("events")
    @DisplayName("롤백되면 알림을 보내지 않는다")
    void doesNotSendAfterRollback(Object event) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            eventPublisher.publishEvent(event);
            status.setRollbackOnly();
        });

        // 비동기로 뒤늦게 보내는 경우까지 잡도록 잠시 기다린다
        verify(notificationClient, after(300).never()).publish(any(), anyString(), anyString());
    }

    // @Configuration이면 다른 테스트의 컴포넌트 스캔에 잡히므로 @TestConfiguration을 쓴다
    @TestConfiguration
    @EnableTransactionManagement
    static class TransactionConfig {

        @Bean
        PlatformTransactionManager transactionManager() {
            return new AbstractPlatformTransactionManager() {
                @Override
                protected Object doGetTransaction() {
                    return new Object();
                }

                @Override
                protected void doBegin(Object transaction, TransactionDefinition definition) {
                }

                @Override
                protected void doCommit(DefaultTransactionStatus status) {
                }

                @Override
                protected void doRollback(DefaultTransactionStatus status) {
                }
            };
        }
    }
}
