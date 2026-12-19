# 오픈소스 고지와 배포 검사

빌드 시 외부 의존성의 라이선스를 검사하고 고지문을 생성한다. 배포할 때는 실행 JAR과 프론트엔드 `dist` 폴더를 각각 통째로 전달한다.

| 대상 | 저장소 루트에서 실행할 명령 | 배포물의 고지문 |
| --- | --- | --- |
| [백엔드](../backend/pabal-app/licenses/) | `cd backend && ./gradlew :pabal-app:bootJar` | JAR 내부 `META-INF/THIRD-PARTY-NOTICES.txt` |
| [프론트엔드](../frontend/licenses/) | `cd frontend && npm ci && npm run build` | `dist/THIRD-PARTY-NOTICES.txt` |

검사에 실패하면 해당 버전의 라이선스 원문과 배포 조건을 확인하고 필요한 고지를 추가한다.
[직접 가져온 코드](../frontend/licenses/copied-sources.txt), 이미지, 글꼴, 컨테이너 이미지는 별도로 검토한다.
