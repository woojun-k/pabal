# WebSocket 설정

STOMP 서버의 broker, 인증, 구독 인가 구성을 설명한다. client 연동 방법은 [STOMP 연동 가이드](stomp-guide.md)에 있다.

## 설정 값

| 설정 | 기본값 | 용도 |
| --- | --- | --- |
| `pabal.websocket.endpoint.path` | `/websocket`, `test`는 `/ws` | handshake 경로 |
| `pabal.websocket.endpoint.allowed-origin-patterns` | HTTP로 접속하는 `localhost`와 `127.0.0.1`의 5173, 3000 포트 | 허용할 origin. `test`는 `*`, `prod`는 `PABAL_WEBSOCKET_ALLOWED_ORIGIN_PATTERNS`로 지정 |
| `pabal.websocket.endpoint.sock-js-enabled` | `false` | SockJS 사용 여부. 프런트엔드는 쓰지 않는다 |
| `pabal.websocket.relay.enabled` | `false`(`prod`는 `true`) | 외부 broker 사용 여부 |
| `pabal.websocket.relay.ssl.enabled` | `true` | broker와 TLS로 연결 |
| `pabal.websocket.relay.ssl.bundle` | 없음 | 사설 CA를 쓸 때 SSL bundle 이름 |
| `pabal.websocket.room-access.recheck-interval` | `5s` | 전달 권한을 다시 확인하는 주기 |

## Broker

relay를 끄면 애플리케이션 안의 simple broker가 같은 instance에 연결된 client에게만 event를 전달한다. instance를 두 개 이상 실행할 때는 RabbitMQ relay가 필요하다. broker에서는 `rabbitmq_stomp` plugin을 켠다.

RabbitMQ는 topic 이름의 `/`를 거부하고, `/queue/...`에 session이 끝나도 남는 queue를 만든다. `RabbitMqStompCodec`이 relay 연결에서만 destination을 바꿔 이 문제를 피한다.

| 애플리케이션과 client | RabbitMQ |
| --- | --- |
| `/topic/tenants/{tenantId}/chat-rooms/{chatRoomId}/events` | `/topic/tenants.{tenantId}.chat-rooms.{chatRoomId}.events` |
| `/queue/chat.control-user{sessionId}` | `/exchange/amq.direct/chat.control-user{sessionId}` |

사용자에게 보내는 메시지(`/user/...`)는 그 사용자가 연결된 instance만 전달할 수 있다. 다른 instance가 처리한 메시지는 relay의 `/topic/unresolved-user-destination`으로 모든 instance에 넘긴다.

topic 경로의 각 부분에는 `.`을 넣지 않는다. destination을 되돌릴 때 `/`를 바꾼 `.`과 구분할 수 없기 때문이다. `ChatWebSocketRabbitMqRelayIntegrationTest`가 실제 RabbitMQ로 변환을 검증한다.

## 인증과 인가

1. **연결.** `StompConnectAuthenticationInterceptor`가 `CONNECT`의 token을 검증하고 session에 `StompAuthenticationToken`을 설정한다.
2. **명령과 구독.** `StompMessageAuthorizationConfig`가 destination별 규칙을 적용한다. 목록에 없는 구독과 `/topic`, `/queue`로 직접 보내는 `SEND`는 거부한다. `/app/**`는 인증한 사용자면 통과하고, 처리할 handler가 없으면 오류 없이 무시한다.
3. **방 구독.** `RoomSubscriptionAuthorizationManager`가 tenant, 방 상태, 멤버십을 확인한다.
4. **event 전달.** `RoomDeliveryInterceptor`가 client로 보내기 직전에 자격을 다시 확인하고, 자격이 없으면 보내지 않는다.

모든 profile이 같은 보안 설정(`WebSocketSecurityConfig`)을 쓴다. 쿠키가 아니라 `CONNECT`의 bearer token으로 인증하므로 CSRF token은 검사하지 않는다. `@EnableWebSocketSecurity`는 CSRF token을 요구해 모든 연결을 거부하므로 쓰지 않는다.

`RoomDeliveryInterceptor`는 `WebSocketMessageBrokerConfigurer`가 아니라 `RoomDeliveryChannelConfig`에서 등록한다. 이유는 [전달 순서](#전달-순서)에 있다.

구독할 때 한 번만 확인하면 탈퇴한 사용자가 계속 event를 받는다. 4단계가 이를 막는다. 허용 결과는 `recheck-interval` 동안 보관하므로 변경마다 반영 시점이 다르다.

| 변경 | 전달이 멈추는 시점 |
| --- | --- |
| event를 처리한 instance에서 방 나가기, workspace에서 내보내기 | 즉시 |
| 다른 instance에서 방 나가기, workspace에서 내보내기 | `recheck-interval` 이내 |
| 사용자 비활성화 | `recheck-interval` 이내 |

## 명령 처리 순서

client가 보낸 명령은 여러 thread가 나눠 처리한다. `SessionOrderedTaskExecutor`가 같은 연결의 명령을 받은 순서대로 하나씩 처리하게 한다. 순서가 바뀌어 구독 해제를 구독보다 먼저 처리하면, 해제한 구독이 연결이 끝날 때까지 남아 같은 event를 두 번 보낸다. 다른 연결의 명령은 기다리지 않는다.

Spring의 `setPreserveReceiveOrder(true)`는 쓰지 않는다. 이 설정은 인증이나 인가에서 거부한 명령의 예외를 로그로만 남겨, client가 `ERROR` frame을 받지 못하고 연결도 끊기지 않는다.

## 전달 순서

client로 내보내는 작업은 여러 thread가 나눠 처리한다. `WebSocketBrokerConfig`가 `setPreservePublishOrder(true)`를 설정해 같은 session의 메시지를 받은 순서대로 보내게 한다.

이 설정을 켜면 Spring의 interceptor가 한 메시지를 처리한 뒤 다음 메시지를 보낸다. `RoomDeliveryInterceptor`가 그보다 먼저 실행돼 메시지를 버리면 다음 메시지로 넘어가지 못하고 session의 전달이 멈춘다. 그래서 `RoomDeliveryChannelConfig`가 Spring의 interceptor 뒤에 등록한다. `clientOutboundChannel`에 메시지를 버리는 interceptor를 추가할 때도 같은 방법을 쓴다.

## 문제를 조사할 때

| 증상 | 확인할 위치 |
| --- | --- |
| 연결이 거부된다 | `StompConnectAuthenticationInterceptor`, `WebSocketAuthenticationManagerConfig` |
| 구독이 거부된다 | `RoomSubscriptionAuthorizationManager` |
| 명령이 실패한다 | `ChatRealtimeErrorHandler`의 `STOMP command` 로그 |
| 구독했지만 event가 오지 않는다 | `RoomDeliveryInterceptor`, `RealtimeOutboxDispatcher`, `realtime_outbox`에 남은 행 |
| `prod`에서만 event가 오지 않는다 | RabbitMQ 연결과 TLS, `RabbitMqStompCodec` |

frame 단위의 흐름은 `org.springframework.messaging`과 `org.springframework.security`의 로그 수준을 `DEBUG`로 올려 확인한다. `local` profile은 이미 그렇게 설정돼 있다.
