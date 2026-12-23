package org.allright.serverprocurement.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

// 알림 전송을 요청 스레드와 분리해서 실행한다.
// 클래스 안은 비어 있다. @EnableAsync가 @Async를 작동시키는 스위치 역할을 한다.
// Application 파일 자체에 붙여도 동작은 같으나, global/config 에 설정에 모아두고 있으므로 파일로 나누었다.
@Configuration
@EnableAsync
public class AsyncConfig { }
