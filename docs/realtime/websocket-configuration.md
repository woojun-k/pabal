---
tags:
  - pabal
  - websocket
  - stomp
  - config
---

# Websocket 설정

> 상위 문서: [Pabal 상세 설계 허브](../design/design-hub.md)
> 관련 문서: [Pabal STOMP 연동 가이드](stomp-guide.md), [Pabal Realtime 이벤트 스키마](event-schema.md), [Pabal 보안과 JWT Claim 설계](../security/jwt-claim-design.md), [Pabal 인가 경계와 멀티테넌시 체크포인트](../security/authorization-and-multitenancy.md), [Pabal 로컬 개발과 런타임 구성](../architecture/local-runtime.md), [Pabal Observability와 운영 설정](../architecture/observability-and-operations.md)

## 엔드포인트 설정

Layer: Infrastructure

Code:

- `WebSocketBrokerConfig`
- `WebsocketEndpointProperties`
- `WebsocketRelayProperties`

설정:

- endpoint path: `pabal.websocket.endpoint.path`
- allowed origin patterns: `pabal.websocket.endpoint.allowed-origin-patterns`
- SockJS: `pabal.websocket.endpoint.sock-js-enabled`
- app prefix: `/app`
- broker: simple broker 또는 STOMP broker relay

기본/local 설정은 `/websocket`이고, test profile은 `/ws`를 사용한다. Profile별 런타임 차이는 [Pabal 로컬 개발과 런타임 구성](../architecture/local-runtime.md)에서 본다.

## Broker 설정

Layer: Infrastructure

`WebSocketBrokerConfig`는 항상 application destination prefix를 `/app`으로 설정한다.

- `pabal.websocket.relay.enabled=false`: `enableSimpleBroker("/topic", "/queue")`
- `pabal.websocket.relay.enabled=true`: `enableStompBrokerRelay("/topic", "/queue")`

relay 사용 시 host, port, login/passcode, virtual host, heartbeat 값을 `pabal.websocket.relay.*`로 설정한다. `pabal.websocket.relay.ssl.enabled`의 기본값은 `true`이고, 사설 CA를 쓰면 `pabal.websocket.relay.ssl.bundle`에 Spring Boot SSL bundle 이름을 지정한다.

relay 대상 broker는 RabbitMQ(`rabbitmq_stomp` plugin)다. RabbitMQ는 topic 이름 안의 `/`를 거부하고 `/queue/...`에 세션이 끝나도 남는 durable queue를 만들기 때문에, `RabbitMqStompCodec`이 relay TCP 연결에서만 destination을 바꾼다.

| 애플리케이션/클라이언트 | RabbitMQ |
| --- | --- |
| `/topic/tenants/{tenantId}/chat-rooms/{chatRoomId}/events` | `/topic/tenants.{tenantId}.chat-rooms.{chatRoomId}.events` |
| `/queue/chat.control-user{sessionId}` | `/exchange/amq.direct/chat.control-user{sessionId}` |

client와 구독 인가는 항상 왼쪽 형식만 본다. topic 경로 segment에는 `.`을 넣지 않는다(되돌릴 때 `/`와 구분할 수 없다). `ChatWebSocketRabbitMqRelayIntegrationTest`가 실제 RabbitMQ로 이 동작을 검증한다.

## 인증 설정

Layer: Security / Infrastructure

Code:

- `StompConnectAuthenticationInterceptor`
- `WebSocketAuthenticationManagerConfig`
- `PabalJwtAuthenticationConverter`
- `StompAuthenticationToken`
- `RealtimePrincipal`

CONNECT native header에서 token을 읽는다.

- `Authorization: Bearer {token}`
- `access_token: {token}`

인증 성공 시 JWT 인증 결과는 `PabalJwtAuthenticationToken(PabalPrincipal)`이고, STOMP accessor user에는 messenger infrastructure의 `StompAuthenticationToken`이 설정된다. 이 wrapper는 `/user` destination routing을 위해 `DestinationUserNameProvider`를 구현하지만, `pabal-security`는 Spring Messaging에 의존하지 않는다.

## 메시지 인가

Layer: Infrastructure / Application Port

Code:

- `StompMessageAuthorizationConfig`
- `RoomSubscriptionAuthorizationManager`

인가 규칙:

- `/app/**`: authenticated
- `/user/queue/chat.control`: authenticated subscribe
- `/topic/tenants/{tenantId}/chat-rooms/{chatRoomId}/events`: room member subscribe check
- `/topic/tenants/{tenantId}/chat-rooms/{chatRoomId}/typing`: room member subscribe check
- 기타 MESSAGE/SUBSCRIBE: deny

현재 `/app/**`에서 구현된 command destination은 다음과 같다.

- `/app/chat.message.send`
- `/app/chat.message.edit`
- `/app/chat.message.delete`
- `/app/chat.typing.start`
- `/app/chat.typing.stop`

### 구독 이후 접근 회수

구독은 한 번만 인가된다. 이후 탈퇴하거나 비활성화된 사용자에게 방 event가 계속 전달되지 않도록 `RoomDeliveryInterceptor`가 room topic frame을 client로 보내기 직전에 자격을 다시 확인하고, 자격이 없으면 frame을 버린다.

- 허용 결과는 `pabal.websocket.room-access.recheck-interval`(기본 `5s`) 동안 cache한다. 거부 결과는 cache하지 않으므로 다시 참여하면 바로 전달된다.
- event를 처리한 instance의 탈퇴는 즉시 반영된다. 다른 instance에서 일어난 탈퇴, tenant user 비활성화, workspace 탈퇴는 이 주기 안에 반영된다.
- 탈퇴한 사용자는 자신의 `MEMBER_LEFT` event를 room topic으로 받지 않는다. `/user/queue/chat.control`의 revocation payload로 확인한다.

## 포트 및 어댑터

Layer: Application / Infrastructure

- Port: `ChatRealtimePort`
- Adapter: `StompChatRealtimeAdapter`
- Destination helper: `ChatRealtimeDestinations`

메서드:

- `publishRoomEvent`
- `publishTyping`
- `publishSubscriptionRevocation`

## 이벤트 리스너

Layer: Application

- `MessageSentEventListener`
- `MessageEditedEventListener`
- `MessageDeletedEventListener`
- `MessageReadEventListener`
- `MemberJoinedEventListener`
- `MemberLeftEventListener`

도메인 이벤트는 after-commit 이후 application listener가 realtime payload로 변환한다. 상세 경계는 [Pabal 이벤트 발행과 트랜잭션 경계](../architecture/event-and-transaction-boundary.md)에서 본다.

## 관측 포인트

Layer: Observability

local profile은 WebSocket, messaging, security 관련 로그를 DEBUG/TRACE로 높인다. 장애 조사 시 CONNECT 인증 로그와 SUBSCRIBE 인가 로그를 분리해서 확인한다. 상세 내용은 [Pabal Observability와 운영 설정](../architecture/observability-and-operations.md)에서 본다.
