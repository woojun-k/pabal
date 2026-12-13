# Pull Request 가이드

PR은 `dev` 브랜치로 보낸다. PR 하나에는 목적 하나만 담는다. 기능 추가와 큰 리팩터링은 따로 보낸다.

## 제목

commit과 PR 제목은 `type(scope): 요약` 형식이다. scope는 바뀐 context나 모듈이다.

```text
feat(messenger): 메시지 답장 추가
fix(security): 폐기된 refresh token 재사용 차단
```

| type | 쓰는 경우 |
| --- | --- |
| `feat` | 새 기능 |
| `fix` | 버그 수정 |
| `refactor` | 동작을 바꾸지 않는 구조 개선 |
| `docs` | 문서만 변경 |
| `test` | 테스트만 변경 |
| `chore` | 빌드, 의존성, CI |

## 본문

다음 형식을 쓴다. 해당하지 않는 항목은 지운다.

```md
## 변경 이유

## 변경 내용

## 확인한 방법

## 리뷰할 때 볼 부분

## 배포할 때 주의할 점
```

API 호환성, DB migration, 환경 변수가 바뀌면 "배포할 때 주의할 점"에 적는다.

## 보내기 전에

- [ ] 백엔드를 바꿨다면 `backend`에서 `./scripts/run-test.sh`가 통과한다.
- [ ] 프론트엔드를 바꿨다면 `frontend`에서 `npm run lint`와 `npm run build`가 통과한다.
- [ ] 화면 동작이나 프론트엔드와 백엔드 사이의 API·event를 바꿨다면 `frontend`에서 [`npm run test:e2e`](../../frontend/README.md)가 통과한다.
- [ ] 바뀐 동작을 검증하는 테스트가 있다.
- [ ] [관련 문서](docs-guide.md#무엇을-바꾸면-어떤-문서를-고치는가)를 고쳤다.
- [ ] 구조를 바꿨다면 [ADR이 필요한지](docs-guide.md#adr을-쓰는-경우) 확인했다.

## 리뷰할 때

빌드가 모듈 의존과 layer 방향을 검사하므로 리뷰에서는 다음을 확인한다.

- tenant와 사용자를 request가 아니라 인증 정보에서 얻는가
- 새 조회에 `tenantId` 조건이 있는가
- 상태를 바꾸기 전에 권한을 확인하는가
- 동시에 실행해도 DB 제약이나 lock이 정합성을 지키는가
- 외부로 나가는 event를 상태 변경과 같은 transaction에서 outbox에 저장하는가
- 이미 적용한 migration 파일을 수정하지 않았는가
- API나 event payload 변경이 기존 client를 깨뜨리지 않는가

## 병합

`dev`에는 PR로만 반영한다. CI가 통과하고 리뷰 의견을 모두 해결한 뒤 병합한다.

GitHub 규칙에 따라 리뷰 스레드를 모두 해결해야 병합할 수 있다. 병합 방식은 merge commit만 허용한다. CI 통과는 규칙으로 강제하지 않으므로 병합하기 전에 직접 확인한다.
