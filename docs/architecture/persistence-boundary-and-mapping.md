# Persistence 경계와 데이터 변환

domain model, persistence 모델, JPA Entity를 분리한다. 이유는 [ADR-0004](../adr/0004-separate-domain-from-persistence-contract.md)에 있다. table과 제약은 [데이터베이스 스키마와 제약](database-schema-and-constraints.md)에 있다.

## 변환 단계

```text
Message ↔ MessageSnapshot ↔ MessageState / PersistedMessage ↔ MessageEntity ↔ message table
domain    domain            contract                          infrastructure
```

| 타입 | 위치 | 역할 |
| --- | --- | --- |
| `*Snapshot` | domain | aggregate의 전체 값. 필수 값을 검사하고, 상태와 시각이 맞아야 하는 aggregate는 그 정합성도 검증한다 |
| `*State` | contract | 저장된 행의 값과 `version`. 비즈니스 규칙을 갖지 않는다 |
| `Persisted*` | contract | domain 객체와 그 객체를 읽어 온 시점의 `State`를 묶은 wrapper |
| `*PersistenceMapper` | contract | domain과 `State`를 서로 변환한다 |
| `*Entity` | infrastructure | JPA mapping. infrastructure 밖으로 노출하지 않는다 |

모든 aggregate가 이 이름 규칙을 따른다. `User`의 Entity만 table 이름에 맞춰 `TenantUserEntity`다.

메시지 반응, 본문 이미지, 첨부파일은 JPA Entity와 version 없이 SQL로 저장한다.

- `MessageReactionRepositoryImpl`은 행의 유무로 반응을 표현한다. 조회 결과는 `MessageReactionState`로 읽는다.
- 메시지 목록이나 메시지 하나를 조회하면 `MessageFileRepositoryImpl`이 첨부 순서대로 파일 정보(`MessageFileState`)만 반환한다. 원본은 내려받을 때 `MessageFileData`로 읽는다.
- 본문 이미지는 본문의 표기로 알 수 있어 목록에서 조회하지 않는다. `MessageImageRepositoryImpl`은 원본(`MessageImageData`)만 읽는다.

## 수정과 version 검증

aggregate는 변경할 때마다 새 객체를 만든다. 그래서 수정할 때는 새 객체를 처음 읽은 `State`에 다시 묶어 저장한다.

```java
PersistedChatRoomMember updated = repository.update(persisted.withMember(nextMember));
```

`withMember` 같은 wrapper의 `with*` method는 식별자(`id`, `tenantId`, 소속 id)가 원래 `State`와 다르면 `IllegalArgumentException`을 던진다. 상태나 역할처럼 바뀔 수 있는 값은 비교하지 않는다. `withRegistration`은 tenant ID 대신 tenant 이름과 domain을 비교한다.

`User`와 `Tenant`에는 아직 수정하는 use case가 없어 `with*`와 `update`도 없다.

repository의 `update`는 다음 순서로 동작한다.

1. `State`의 `tenantId`와 `id`로 기존 행을 찾는다. 없으면 실패하고 새 행을 만들지 않는다. tenant가 아직 없는 `TenantRegistration`은 `id`로만 찾는다.
2. `State.version()`과 현재 version을 비교한다. 다르면 `ObjectOptimisticLockingFailureException`을 던진다.
3. 바뀔 수 있는 필드만 Entity에 반영한다. 식별자와 생성 시각은 바꾸지 않는다.

`chat_room`의 마지막 메시지 정보는 이 경로로 저장하지 않는다. 이유는 [런타임 흐름](runtime-flow.md#전송-transaction)에 있다.

## 제약 위반 변환

unique 제약 위반은 repository adapter가 domain 예외로 바꾼다.

| 제약 | 예외 |
| --- | --- |
| `uq_message_client_id` | `DuplicateMessageException` |
| `uq_direct_chat_mapping` | `DuplicateDirectChatMappingException` |
| `uq_chat_room_channel_name_alive` | `DuplicateChannelNameException` |
| `uq_tenant_registration_domain_open` | `TenantDomainAlreadyRegisteredException` |

어떤 제약을 위반했는지는 `pabal-persistence-support`의 `ConstraintViolations`로 구분한다. `direct_chat_mapping`만 제약 이름을 구분하지 않고 모든 무결성 위반을 중복으로 처리한다.

변환하지 않은 `DataIntegrityViolationException`은 `409`로 응답한다.

## Value object 검증을 강화할 때

저장된 행을 읽을 때도 domain value object를 다시 만든다. 검증 규칙을 강화하면 기존 행을 읽다가 실패할 수 있다. 배포하기 전에 기존 데이터를 migration으로 맞춘다.
