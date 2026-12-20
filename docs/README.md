# 문서

프로젝트 소개는 [루트 README](../README.md)에 있다. 폴더별 명령과 소스 위치는 [백엔드](../backend/README.md)와 [프론트엔드](../frontend/README.md) README에 있다.

처음이라면 [로컬 개발](architecture/local-runtime.md)을 따라 실행한 뒤 [아키텍처 개요](architecture/overview.md), [런타임 흐름](architecture/runtime-flow.md), [도메인 모델](domain/messenger-domain-model.md) 순서로 읽는다.

## 개발

| 문서 | 내용 |
| --- | --- |
| [로컬 개발](architecture/local-runtime.md) | 실행, 테스트, 환경 변수, 개발용 token |
| [채팅 화면](../frontend/README.md#채팅-화면) | 답글, 사진과 첨부파일, 알림 설정, 한글 검색 |
| [테스트 전략](testing/testing-strategy.md) | 테스트를 두는 위치와 작성 기준 |
| [오픈소스 고지와 배포 검사](licenses.md) | 의존성 자동 검사, 배포물 고지와 검토 범위 |
| [Pull Request 가이드](contributing/pull-request-guide.md) | 제목, 본문, 리뷰 기준 |
| [문서 작성 가이드](contributing/docs-guide.md) | 변경별로 고칠 문서, ADR 기준 |

## 구조

| 문서 | 내용 |
| --- | --- |
| [아키텍처 개요](architecture/overview.md) | bounded context, 시스템 구성, 지켜야 할 규칙 |
| [모듈 구조와 의존 규칙](architecture/package-structure-and-layers.md) | 모듈별 책임, 허용하는 의존, 자동 검증 |
| [런타임 흐름](architecture/runtime-flow.md) | 요청 처리, transaction 경계, event 발행 |
| [도메인 모델](domain/messenger-domain-model.md) | 상태와 규칙 |
| [Persistence 경계](architecture/persistence-boundary-and-mapping.md) | domain과 JPA 사이의 변환, version 검증 |
| [데이터베이스 스키마](architecture/database-schema-and-constraints.md) | table 관계, 제약의 의도, 변경 절차 |

## API와 보안

| 문서 | 내용 |
| --- | --- |
| [HTTP API](use-cases/http-api-and-error-mapping.md) | endpoint별 요청과 응답, [본문 이미지](use-cases/http-api-and-error-mapping.md#본문-이미지)와 [첨부파일](use-cases/http-api-and-error-mapping.md#첨부파일), 오류 |
| [STOMP 연동 가이드](realtime/stomp-guide.md) | 연결, 구독, 명령, event payload |
| [오류 코드](use-cases/error-code-exception-mapping.md) | 오류 코드와 예외 |
| [유스케이스 카탈로그](use-cases/command-query-catalog.md) | 요청별 handler와 event |
| [인증과 JWT](security/jwt-claim-design.md) | claim, 발급 방식, refresh token |
| [권한 모델과 tenant 격리](security/authorization-governance.md) | 접근 검증, permission, 역할 |

## 운영

| 문서 | 내용 |
| --- | --- |
| [관측과 운영 설정](architecture/observability-and-operations.md) | 상태 확인, metric, 환경 변수, TLS, key 교체 |
| [WebSocket 설정](realtime/websocket-configuration.md) | broker, 구독 인가, 문제 조사 |
| [기술 부채](architecture/technical-debt.md) | 알려진 문제와 남은 작업 |

## 결정 기록

구조를 선택한 이유는 [ADR](adr/README.md)에 있다.
