# GitHub Actions 운영 계약

## 통합 CI와 배포

`ci.yml`은 `main`·`develop` push와 pull request를 검증한다. 수동 배포 입력의 기본값은 모두 `false`이며 production 배포는 `main`에서만 허용한다. 변경 감지 뒤 선택된 backend, frontend, ops job이 모두 성공해야 `ci-gate`를 통과한다. 선택된 필수 job이 `skipped`여도 gate는 실패한다.

검증 범위와 배포 범위는 별도로 판정한다. CI·배포 workflow, 문서, backend/frontend 테스트만 변경되면 관련 검증 job은 실행하지만 candidate·release·production 배포 job은 실행하지 않는다. 자동 배포 범위는 현재 push 하나가 아니라 GitHub Actions 이력에서 찾은 component별 마지막 성공 production 배포 SHA부터 현재 SHA까지의 누적 diff로 계산한다. 이력 조회는 workflow run과 각 run의 전체 재실행 job 페이지를 모두 순회하므로 100개를 넘는 job 이력에서도 성공 배포를 빠뜨리지 않는다. 따라서 runtime 변경의 CI가 실패하고 테스트·설정만 수정한 후속 커밋이 성공해도 미배포 runtime 변경은 다음 성공 실행의 배포 범위에 남으며, 해당 component 검증도 다시 실행한다. 성공 배포 이력을 찾지 못하면 안전하게 해당 component를 검증·배포 대상으로 선택하고 contract migration으로 취급해 rollback 제한을 적용한다. `docs/ops/api-contract-revision.txt` 변경은 API 계약 동기화를 위해 backend와 frontend 배포 범위를 함께 선택한다. 수동 `workflow_dispatch`의 명시적 backend 배포도 마지막 성공 backend 배포 SHA를 조회하며, 경로 감지 결과와 무관하게 해당 검증·배포 체인을 실행한다.

프로젝트의 Node 지원 범위는 `>=24.22.3 <25`다. changes job의 배포 기준 조회, frontend·ops 검증, frontend candidate, 배포 후 검증, SEO monitor의 shell Node는 검증된 보안 패치 버전 `24.22.3`로 고정한다. [2026년 11월 HTTP/2·TLS 보안 수정](https://nodejs.org/en/blog/release/v24.22.3)을 포함하며, runner 캐시에서 취약한 이전 Node 24 버전이 선택되는 것을 방지한다.

검증 job은 다음 책임을 가진다.

Frontend 의존성은 `npm ci` 직후 `npm run check:dependencies` (`npm ls --all --package-lock-only`)로 전체 트리의 peer 호환성까지 검사한다. 잠금 파일 설치가 성공해도 optional peer 버전 충돌이 남을 수 있으므로 이 검사가 실패하면 후속 검증을 진행하지 않는다. TypeScript major 전환은 API 타입 생성기와 Vue/ESLint 도구의 지원 범위를 함께 검토하며, Dependabot의 알려진 비호환 버전 예외는 `.github/dependabot.yml`에서 관리한다. Ops job도 같은 frontend 잠금 파일로 AST 검증기를 설치하므로 runner 기본 버전에 의존하지 않고 Node 24.22.3을 먼저 설정한다. `--ignore-scripts`를 사용하는 ops 설치는 AST 검증 전에 `scripts/patch-picomatch.mjs`를 명시적으로 실행해 일반 설치의 보안 패치와 동일한 상태를 만든다.

- Backend: Zulu CA Java 25.0.5.1+2, Gradle test, JaCoCo coverage verification
- PostgreSQL: Flyway 호환성·현재 schema smoke와 이전 revision→현재 revision upgrade smoke를 독립 job으로 실행. 현재 application smoke는 문서화된 `postgresSmokeTest --rerun-tasks` 작업 자체를 검증
- Frontend: Node 24.22.3, lint, i18n·UI 규약, type-check, coverage, build, Playwright E2E·접근성. i18n 템플릿 규칙은 `lint:ci`, locale 키 테스트는 전체 `coverage` 실행에서 검증한다. 이미지 로딩·실패 상태는 `test:e2e:images`로 Chromium·WebKit에서 별도 검증한다. 보호된 파일 다운로드의 Chromium 검증은 기본 E2E에 포함하며, CI의 다운로드 전용 실행은 Firefox·WebKit만 선택해 브라우저별로 한 번씩 검증한다. 로컬 `test:e2e:download` 명령은 세 브라우저를 모두 실행한다
- Ops: actionlint, Prometheus rule fixture, Grafana JSON, shell, sudoers, systemd, migration·activation fixture
- CI gate: 선택 여부와 실제 job 결과를 대조하고 우회된 `skipped` 또는 실패를 차단
- Deployment gate: CI 성공 뒤 요청된 backend/frontend production 배포가 `success`가 아니면 workflow를 실패시켜 contract 승인 누락이나 조건식 skip을 숨기지 않음

자동·수동 배포는 검증이 끝난 동일 실행에서 release artifact를 한 번 생성한다. 권한 없는 candidate job이 빌드하고, Gradle/npm을 실행하지 않는 별도 release job만 OIDC·attestation 쓰기 권한으로 candidate digest를 서명한다. artifact 이름은 영역, `run_id`, `run_attempt`, commit SHA를 모두 포함하지만 job 간 전달은 이름을 다시 계산하지 않고 `upload-artifact`가 반환한 immutable artifact ID를 사용한다. 서명된 metadata의 `run_attempt`는 candidate를 실제로 만든 attempt이며 consumer는 producer output으로 전달된 값을 검증한다. 따라서 실패한 job만 재실행해 `github.run_attempt`가 증가해도 성공한 이전 producer artifact를 정확한 ID로 안전하게 이어받고, 전체 재실행에서는 새 artifact ID가 생성된다.

backend와 frontend가 함께 변경되면 backend를 먼저 활성화한다. backend는 서비스 중지 성공과 `MainPID=0`을 확인한 뒤 JAR을 교체한다. 활성화와 별도 readback 연결 모두에서 설치된 JAR digest, systemd 활성 상태, 8081 management health와 `/actuator/info`의 실행 중 `build.commit`이 대상 SHA와 일치하는지 확인한 경우에만 `activated_sha`를 출력한다. Candidate JAR에는 `BUILD_COMMIT_SHA`로 해당 SHA를 내장하며 info endpoint는 loopback management port로만 접근한다. frontend도 `/var/www/app`의 release identity와 내부·공개 release endpoint를 별도 연결에서 재확인하며, 전달받은 backend SHA가 자신의 대상 SHA와 같은지 확인한 뒤 결과를 확정한다.

contract migration도 검증을 통과하면 일반 backend 변경과 동일하게 `main` push에서 배포하며 별도 `workflow_dispatch` 승인 입력을 요구하지 않는다. production environment 보호 규칙은 그대로 적용한다. 수동 DB snapshot이나 AWS 증거 검증은 배포 조건으로 사용하지 않는다. 적용이 끝난 migration filename만 `docs/ops/applied-contract-migrations.txt`에 별도 변경으로 기록한다.

## 활성화와 정리

Contract migration 여부는 release metadata와 envelope에 서명된다. 새 contract release의 서비스 시작을 시도한 뒤 실패하면 이전 JAR의 schema 호환성을 증명할 수 없으므로 자동 rollback하지 않는다. 서비스는 중지되며 운영자가 DB 복구 또는 contract-compatible artifact를 명시적으로 선택해야 한다.

Backend activation 실패 시 복구 전에 실패 단계(`stop`, `replace`, `start`, `readiness`, `integrity`)와 종료 코드를 기록하고, systemd의 `ActiveState`, `SubState`, `Result`, `ExecMainCode`, `ExecMainStatus`, `NRestarts`, `MainPID`만 조회한다. 이 진단이 실패해도 원래 실패 상태와 복구 절차는 유지한다. readiness는 기존 45회·2초 간격과 HTTP 요청당 5초 제한을 유지하며 health 미응답과 실행 SHA 미확인을 구분한다. 기동 예외의 확정에는 별도 호스트 로그 검토가 필요하며 journal·환경 변수·unit 원문은 CI 로그에 출력하지 않는다.

Backend SSH activation·readback은 `capture_stdout: false`로 실행한다. 고정된 SSH Action은 출력 수집 중 원격 명령이 실패하면 EOF 구분자를 닫지 못하므로, 독립 readback의 종료 상태로 성공을 판정한다. readback은 staging checksum·metadata의 commit/run identity·설치된 JAR digest·서비스 활성 상태·health·실행 SHA를 모두 검증하며 metadata의 attempt는 현재 재실행 번호가 아닌 producer의 `release_metadata_attempt`와 비교한다. runner는 readback `outcome`이 `success`일 때만 `activated_sha`를 출력하고, activation 자체의 실패를 성공으로 바꾸지 않는다.

배포 workflow는 GitHub runner에서 checksum, commit metadata와 attestation을 검증하고 EC2의 실행별 `/tmp` staging 경로로 전송한다. EC2에서도 checksum을 다시 확인한 뒤 기존 서비스 경로에 반영하며, 임시 staging 경로는 성공 여부와 관계없이 정리한다.

backend/frontend artifact는 payload·metadata·SBOM·SHA-256 manifest의 digest를 담은 `RELEASE_ENVELOPE`, envelope provenance attestation, 실제 payload를 대상으로 한 SBOM attestation을 포함한다. frontend SBOM은 source tree가 아니라 실제 배포 `dist`를 대상으로 생성한다. attestation bundle 다운로드는 bounded exponential backoff로 재시도하며 소진되면 release 생성을 실패시킨다. 배포 직전 최신 `origin/main`을 fetch하고 대상 이후의 변경 경로를 영역별로 비교한다. backend와 frontend에 무관한 문서 변경은 이미 검증된 배포를 막지 않지만 해당 영역 또는 공통 운영 경로가 바뀐 stale artifact는 차단한다. production deploy concurrency는 활성 실행을 취소하지 않고 최신 대기 실행 하나를 보존해 직렬화한다.

backend는 새 JAR 복사·digest 검증과 daemon reload, 이전 JAR backup·digest 확인을 서비스 stop 전에 완료한다. 이후 중지·교체·새 서비스 시작 시도 상태를 기록하고 EXIT·종료 signal 처리에서 복구한다. stop 실패 후 기존 서비스가 여전히 활성 상태면 유지하며, 중지 또는 교체 뒤 새 시작 전 실패는 검증된 이전 JAR을 복원하고 health를 확인한다. 일반 변경은 새 시작 실패도 같은 방식으로 복구한다. contract migration은 새 서비스 시작을 시도한 순간부터 이전 schema 호환성을 보장할 수 없으므로 자동 rollback하지 않고 종료 상태만 확인한다. backup이 없거나 종료·backup digest·복원 health를 확인할 수 없으면 실패로 보고하고 운영 복구를 요구한다. frontend는 현재 `/var/www/app`을 실행별 rollback 경로로 옮긴 뒤 새 파일을 활성화한다. 내부 및 공개 검증이 끝나면 backup을 제거한다. 활성화를 시도한 뒤 공개 readback 또는 SEO 검증이 실패하면 `activation-result` 출력 성공 여부와 무관하게 rollback을 시도한다. 활성 디렉터리가 실패한 대상 SHA이고 실행별 backup에 유효한 이전 release identity와 index가 있는지 확인한 뒤 복원하며, 복원 후 내부·공개 endpoint의 이전 SHA도 검증한다. 현재 release가 다른 대상으로 바뀌었거나 최초 배포라 backup이 없으면 임의로 삭제하지 않고 실패 상태로 운영 복구를 요구한다. 현재 reusable workflow는 이 단일 EC2 inline 경로를 production 구현으로 사용하며 별도 상시 설치 helper와 root-owned 배포 상태 파일을 요구하지 않는다. `deploy/scripts/activate-*-release.sh`, `deploy/systemd/`, `deploy/sudoers/`는 CI에서 별도로 검증되는 hardened host profile이지만, coordinated adoption 변경 없이 현재 workflow가 이를 호출한다고 간주하지 않는다.

프론트엔드 활성화 전에 배포 계정으로 Python 3을 실행해 이전 버전의 해시 자산을 새 빌드에 없는 경로에만 추가한다. 처음 빠진 시각부터 48시간을 보존하며 만료 이후 첫 배포에서 제외한다. 호스트에는 Python 3과 기존 자산 및 `.noviis-retired-assets.json` 읽기 권한이 필요하다. 검증이 실패하면 교체 전에 중단한다. 별도 hardened profile과 로컬 Docker 이미지 빌드에는 이 보존 단계가 없다.

운영 및 Docker Nginx 템플릿은 누락 자산에 `404`와 `Cache-Control: no-store`를 반환한다. 프리렌더 HTML과 복구 스크립트도 매번 새로 읽는다. `test-nginx-config.sh`는 구문 검사와 양쪽 템플릿의 HTTP 응답 58건을 검증한다. `frontend/nginx.conf` 변경도 백엔드 헤더 테스트와 운영 설정 검증을 실행한다. **프론트엔드 배포는 운영 Nginx 설정을 설치하거나 reload하지 않는다.** 실제 호스트 반영과 복구는 [프론트엔드 정적 캐시 운영 가이드](../../docs/ops/frontend-static-cache.md)를 따른다.

운영 native Nginx는 2026-11-19에 공식 stable `1.30.7-1~jammy`로 교체했다. 이 호스트 패키지는 frontend artifact 배포와 별도로 관리한다. Dockerfile과 ops fixture는 동일 보안 패치 버전의 이미지를 digest로 고정하며, 설치·응답·인증서 갱신 검증과 복구 절차는 [운영 Nginx 보안 업데이트](../../docs/ops/nginx-security-upgrade.md)를 따른다.

## SEO

Frontend candidate의 SEO 빌드는 운영 API를 조회하므로 `deploy-backend` 완료를 기다린다. backend도 배포 대상이면 배포 성공과 `activated_sha == github.sha`를 확인한 뒤 시작한다. frontend만 배포하는 push 또는 수동 실행에서는 요청하지 않은 backend의 `skipped`를 허용한다. 요청된 backend의 실패·취소·예상하지 않은 skip·실행 SHA 불일치는 frontend candidate를 차단한다. backend 복구 전에 사이트맵을 먼저 조회해 502로 실패하거나 backend 재시작과 같은 실행의 SEO 빌드가 겹치는 것을 방지하며, candidate/release 권한 분리와 최종 Deployment Gate는 유지한다.

production frontend release는 `SEO_STRICT=true`로 sitemap과 prerender를 생성한다. prerender HTML·PNG의 strict 검증은 `build:seo`에 포함된 `seo:verify:dist`에서 한 번 수행한다. API 조회 실패, 게시글 URL 0건, URL과 prerender 개수 불일치는 release 생성을 실패시킨다. sitemap과 prerender는 공통 `SEO_POST_URL_CAPACITY` 계약을 사용하며 기본 2,000개의 최신 게시글 URL만 포함한다. 전체 sitemap은 프로토콜 상한 50,000 URL을 넘지 못한다. `.noviis-seo-release.json`에 commit SHA, 전체 URL 수, 게시글 URL 수, prerender 수, 용량 상한과 sitemap SHA-256을 기록한다. 배포 후 검증과 정기 monitor는 `/.noviis-release`의 현재 활성 SHA를 manifest와 항상 결합한다. 배포 직후는 SHA 기반 결정적 표본을 사용하고, 정기 monitor는 SHA와 workflow run identity를 결합한 순환 표본으로 sitemap 앞부분만 반복 검사하는 편향을 피한다.

사이트맵의 각 API 요청은 HTTP 408·425·429·500·502·503·504, 네트워크 오류, 타임아웃만 재시도한다. `SITEMAP_FETCH_RETRIES`는 최초 요청 이후 재시도 횟수(기본 3, 0이면 재시도 없음), `SITEMAP_FETCH_RETRY_DELAY_MS`는 재시도 번호에 곱하는 대기 시간(기본 1,000ms)이다. CI에서는 각각 5와 2,000ms를 사용하며, 각 시도에는 `SITEMAP_REQUEST_TIMEOUT_MS`(기본 15,000ms)를 새로 적용한다. 401·404 등 영구 HTTP 오류, JSON 파싱 오류, API `success=false`는 즉시 실패한다. 재시도를 소진해도 strict 실패를 그대로 유지하며 이전 사이트맵을 성공 산출물로 대체 사용하지 않는다.

정적 HTML과 OG PNG에는 변경 가능한 게시글·게시판 원문을 저장하지 않는다. canonical과 목록 URL을 유지하고 공개 경로의 스페이스 식별자와 글 번호로 정적 제목과 링크를 구분한다. OG 이미지에는 사이트 브랜드만 표시한다. 실제 내용은 기존 API 권한 검사 후 Vue 화면에 표시된다. 이는 빌드 이후 삭제·비공개 전환된 콘텐츠가 정적 파일에 남는 것을 막기 위한 정책이며, JavaScript를 실행하지 않는 검색·공유 봇에는 공개 URL의 식별자와 안내 문구가 보인다. 적용과 rollback 주의는 [SEO 정적 콘텐츠 정책](../../docs/ops/seo-static-content-policy.md)을 따른다.

배포 후 SEO 검증과 정기 monitor는 Node 내장 모듈과 저장소의 SEO helper만 사용하므로 frontend npm 의존성을 설치하거나 캐시하지 않는다. 사이트맵의 게시글 주소는 쿼리 없이 슬래시 하나로 끝나야 한다. 표본 글은 리디렉션을 따라가지 않고 첫 응답 200과 초기 HTML의 단일 canonical이 요청 주소와 일치하는지 검사한다. 이미지 요청은 같은 실행 안에서 동일한 이미지 URL·User-Agent 조합의 HTTP 성공 및 `image/*` MIME 검증 결과만 재사용하며, 실패 결과나 이전 실행의 결과는 재사용하지 않는다.

production 배포와 정기 monitor는 공개 SEO endpoint 검증만 수행한다. 검색 엔진 제출 API와 제출 자격 증명은 운영하지 않는다.

## Ops 검증

관리자 모니터링 화면은 Spring이 로컬 Prometheus를 조회해 제공한다. CI에서 설정 파일을 검증하며 EC2의 Prometheus 설정 반영은 별도 운영 작업이다. [모니터링 전환 절차](../../deploy/monitoring/README.md#admin-monitoring-and-on-demand-grafana)에 따라 MCP 계측을 먼저 배포하고 수집 대상과 규칙을 반영한다. 관리자 화면과 Grafana 결과를 대조한 뒤 Grafana를 필요할 때만 시작하도록 전환한다.

Grafana dashboard는 JSON parse뿐 아니라 panel/refId 중복, backend query scope와 모든 PromQL을 검사한다. systemd unit과 monitoring drop-in은 `hardening-contract.json`의 exact directive 및 writable-path 계약을 통과해야 한다.

`ops-config-test`는 actionlint에 더해 YAML AST 기반 권한·concurrency·artifact identity 계약, 부분 재실행의 producer artifact ID 전달, 누적 backend 배포 기준과 migration 기준의 일치, Deployment Gate 원인 진단, Prometheus config/rules/fixtures, metric manifest, Grafana JSON, shell, systemd, migration policy, activation fixture를 검증한다. `inline-deployment.test.mjs`는 실제 reusable workflow의 shell을 추출해 서비스·HTTP 호출만 모킹하고, 준비 실패 시 서비스 유지, 중지 실패·잔여 PID·교체 실패·종료 signal 복구, 실행 SHA 불일치·contract 시작 경계의 rollback 금지·공개 readback 실패와 복원 identity 검증을 검사한다. 기존 테이블의 신규 인덱스는 bounded `lock_timeout`, `CREATE INDEX CONCURRENTLY`, Flyway 비트랜잭션 sidecar를 모두 갖춰야 한다. Prometheus·Grafana의 승인 버전과 host exporter의 최소 호환 버전은 `deploy/monitoring/tool-versions.env`에 기록한다. 운영 host는 Prometheus·Grafana의 동일 native 버전과 최소 버전 이상의 host exporter를 사용한다. 서명된 배포판 패키지가 승인 버전을 제공하지 않으면 공식 SHA-256을 검증한 upstream archive를 root 소유의 버전별 경로에 설치하고 systemd의 실제 실행 경로를 확인한다.

non-Agent `@Scheduled` 메서드는 `scheduled-jobs.txt`와 freshness rule이 일치해야 한다. sudoers는 `visudo -cf`와 허용·거부 command matrix를 모두 통과해야 한다. systemd 메모리 상한은 운영 측정 기록과 staging 검증이 없으면 추가하지 않는다.

Grafana 관리 비밀번호는 `/etc/noviis/monitoring.env`와 root-only 회전 helper로만 관리한다. helper는 loopback User API를 사용하고 비밀번호를 argv나 shell history에 넣지 않는다. Prometheus rule은 loopback Alertmanager에 연결되며 이메일 receiver는 서버 내부에서 별도 구성한다. 저장소 예제, firing 상태, API 접수 성공만으로 전달을 보장하지 않는다. SMTP 알림 성공·실패 counter와 실제 수신을 확인하고 비밀값은 저장소에 남기지 않는다.

## 권한과 유지보수

Backend/frontend production deploy는 `queue: single`, `cancel-in-progress: false`로 현재 활성 실행을 취소하지 않으면서 최신 pending 하나만 보존한다. 정기 SEO 검증은 실행 이력을 빠뜨리지 않도록 별도 `queue: max` group을 사용한다.

workflow 기본 권한은 `contents: read`이며 attestation과 artifact metadata 권한은 필요한 release job에만 부여한다. `changes` job만 마지막 성공 배포 실행을 조회하기 위해 `actions: read`를 추가로 사용한다. PR에서 repository script를 실행하는 PostgreSQL·ops job에는 `actions: read`, `deployments: read`, `id-token: write`를 부여하지 않는다. third-party Action은 검토한 release의 full commit SHA로 고정한다. workflow, activation script, sudoers, migration 정책 변경은 CODEOWNERS review 대상이다.

배포 freshness 경계의 source of truth는 `deploy/release-freshness-paths.txt`다. 이 manifest는 현재 production artifact 생성·검증·inline 배포 workflow가 실제 소비하는 경로만 추적하며, workflow가 참조하는 release 파일이 빠지면 ops CI가 실패한다. 별도 hardened host profile의 activation·provenance·sudoers·systemd 파일은 ops CI에서 계속 검증하지만, production workflow가 해당 profile을 채택하기 전에는 기존 inline release를 stale로 만들지 않는다. Contract migration release도 통합 CI와 production environment 보호 규칙을 통과하면 `main`에서 자동 배포될 수 있으며, production checkout은 Git credential을 보존하지 않는다.

Pinned actionlint 1.7.7은 GitHub의 2026 `concurrency.queue`와 `artifact-metadata` permission schema를 아직 알지 못하므로 CI는 그 두 exact parser diagnostics만 무시한다. 별도 YAML AST 계약이 production deploy의 `queue: single`, SEO 검증의 `queue: max`, 최소 permission, main-only deploy, secret allowlist를 검증한다. actionlint가 두 필드를 지원하는 버전으로 갱신되면 ignore도 같은 변경에서 제거한다.

주요 timeout은 change detection·gate·SEO preflight 5분, backend test 45분, frontend test 60분, PostgreSQL·ops 30분, backend/frontend candidate 각각 20분·25분, backend/frontend release 각각 10분, deploy 30분, SEO 검증 15분이다. YAML에서 값을 바꾸면 이 문서도 같은 변경에서 갱신한다.

## Production environment와 Secrets

GitHub `production` environment는 `main` branch restriction, required reviewer, self-review 금지를 별도로 설정한다. repository 파일만으로 environment 보호 규칙이 생성되는 것은 아니다. 실제 production 배포와 의도적인 rollback 시험은 운영 권한 단계에서 수행한다.

배포 연결에 필요한 secret:

- `EC2_HOST`
- `EC2_SSH_KEY`
- `EC2_USER`

secret 값은 workflow 로그, fixture, 문서, release metadata에 기록하지 않는다. reusable workflow에는 필요한 secret만 명시적으로 매핑하며 `secrets: inherit`를 사용하지 않는다.

## November 2026 JVM security baseline

CI and Docker use free Azul Zulu CA OpenJDK 25.0.5.1+2 (Zulu 25.38.201), which contains the November security update. The pinned setup-java action requires the full input `25.0.5.1+2`: omitting `+2` does not match this four-part Azul version. The Docker build verifies Azul's published SHA-256 for each AMD64/ARM64 JDK/JRE archive on pinned Alpine 3.24.4. Temurin 25.0.5 predates this update.

The native production unit is managed on the host, separately from artifact activation. Before the next backend deployment, the operator must update that host JDK and add `-XX:-UseBASE64Intrinsics` to its existing Java `ExecStart` arguments before `-jar`, preserving the configured paths, environment, and other arguments while applying the dedicated service account contract below. Then run `sudo systemctl daemon-reload` and perform a controlled `sudo systemctl restart app` under the normal operational rollout. Read back the effective `ExecStart` privately (it may contain secret arguments), check the running JVM version and `UseBASE64Intrinsics=false`, and verify the loopback health/build identity. These host operations were not performed by this repository change. The workflow fails before JAR preparation or service interruption when the explicit flag is absent; the separately tested hardened unit includes it directly.

The Base64 flag mitigates CVE-2026-114938 only. It is defense in depth for patched Zulu and an interim protection for native hosts awaiting the update, not a substitute for the other November JVM fixes. The preferred flag is supported on AMD64 and ARM64; do not substitute the x86-only `-XX:UseAVX=2` on ARM64.

References: [Red Hat advisory and mitigation](https://access.redhat.com/security/vulnerabilities/RHSB-2026-018), [Azul November versions](https://docs.azul.com/core/version-search), [Oracle November security update](https://www.oracle.com/security-alerts/cspunov2026.html).

The native preflight reloads unit definitions first and accepts only a direct `/usr/bin/java` ExecStart with simple unquoted arguments. It checks the last Base64 intrinsic option before `-jar`; shell wrappers, `@argfiles`, `-XX:VMOptionsFile`/`-XX:Flags` files, quoted/escaped arguments and ambiguous formats fail closed. Hosts using those forms must move to the supported direct form or extend the verifier and fixtures in a separately reviewed change. No unit or secret argument contents are written to logs.

## Inline backend service isolation

The inline workflow continues to activate artifacts using the existing SSH deployment account and its sudo permissions. The application runs separately as the non-login `noviis-app:noviis-app` account. Before preparing any JAR or stopping the service, the workflow checks the effective unit's `User`, `Group`, `ProtectHome=yes`, `ProtectSystem=strict`, and the exact writable paths `/opt/app/logs /opt/app/uploads` (either order). Both `/opt/app` and `/opt/app/backend` must be real directories owned by `root:root` with mode `0755`. Provision these prerequisites on the host before deploying; the workflow fails closed rather than changing host accounts or sandbox settings.

Keep the active JAR and backend code directory root-owned; grant the application access to its existing logs and uploads only. The production `logback-prod.xml` uses `/opt/app/logs`; confirm the effective logging configuration and upload path, existing file ownership, and any symlink targets before changing the service account. Preserve `PrivateTmp=true` for temporary-file writes under the strict sandbox. Verify the running process UID/GID, logging, upload/download, MCP, loopback health/build identity, and stable restart count after the controlled restart. Verify that code paths cannot be written from the service namespace while logs/uploads can. Keep a private backup of the previous unit and permission metadata for operator rollback; JAR rollback does not undo host provisioning.

This adopts service isolation only. It does not install the separately tested hardened activators, their sudoers matrix, start-state verifier, deployment state, or frontend symlink layout. Do not copy that profile's `ExecStartPre` helper into the inline service. Inline checksum, attestation, readback, and contract-migration rollback boundaries remain unchanged. The inline fixture covers isolation-preflight failures without preparing a JAR or interrupting the current service.
