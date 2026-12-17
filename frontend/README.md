# NoviIs Frontend

NoviIs 커뮤니티 플랫폼의 Vue 3 기반 프론트엔드 애플리케이션입니다. Vite, TypeScript, Pinia, TanStack Vue Query, Vue Router, Vue I18n을 사용하며 백엔드 API, 인증, SSE/Web Push 알림, 게시글 에디터, 노비콘, PWA 기능과 연동됩니다.

## 기술 스택

선언 버전과 지원 Node 범위는 `package.json`, 재현 가능한 설치 버전은 `package-lock.json`을 기준으로 합니다.

- Framework: Vue, Composition API, `<script setup>`
- Build Tool: Vite
- Language: TypeScript
- State: Pinia, TanStack Vue Query
- Routing: Vue Router
- Styling: Tailwind CSS, PostCSS, `nv-*` design tokens
- HTTP: Axios
- Editor: TipTap
- Icons: Lucide Vue Next
- I18n: Vue I18n
- Unit/component tests: Vitest, Vue Test Utils, jsdom
- Browser tests: Playwright, axe-core accessibility checks

## 프로젝트 구조

```text
src/
|-- api/          Axios clients, request/response handling, API adapters
|-- assets/       CSS and static frontend assets
|-- components/   Reusable UI components
|-- composables/  Shared cross-feature and low-level composables
|-- extensions/   TipTap/editor extensions
|-- features/     Domain feature logic and feature-local composables
|   |-- admin/
|   |-- board/
|   |   |-- icons/
|   |   |-- posts/
|   |   |   |-- detail/
|   |   |   |-- draft/
|   |   |   |-- editor/
|   |   |   |-- form/
|   |   |   `-- queries/
|   |   `-- queries/
|   |-- comments/
|   |-- emoticon/
|   |   |-- detail/
|   |   |-- form/
|   |   |-- list/
|   |   `-- picker/
|   |-- feed/
|   |-- mentions/
|   |-- notifications/
|   |-- search/
|   |-- shop/
|   `-- user/
|-- locales/      Translation resources
|-- router/       Route definitions and guards
|-- stores/       Pinia stores
|-- styles/       Shared stylesheet modules
|-- test/         Shared test setup and helpers
|-- types/        Shared TypeScript types
|-- utils/        Utilities, constants, logger, sanitizers, storage helpers
`-- views/        Route-level pages
```

`main.ts`는 플러그인과 API/스토어 연결을 초기화하고, `App.vue`는 레이아웃과 공통 알림·모달을 조립합니다. `router/routes.ts`는 페이지를 지연 로딩하며 `router/guards.ts`가 인증·권한 접근을 검사합니다.

API 요청은 `api/index.ts`의 공유 Axios 인스턴스를 거칩니다. 서버 상태는 Vue Query, 인증·테마·공통 UI 상태는 Pinia가 담당합니다. 인증 세션 변경 시 `queryAuthScope.ts`와 `main.ts`의 세션 효과가 계정별 query와 알림 스트림을 정리합니다.

PWA는 `service-worker.ts`에서 API/OAuth 요청을 네트워크 전용으로 처리하고 해시 정적 자원을 캐시합니다. 네트워크 실패 시 `/`와 `/index.html`은 앱 셸, 다른 문서 경로는 `offline.html`로 fallback합니다. `pwa.ts`는 업데이트를 자동 적용하되 `pwaReloadGuard.ts`의 폼 보호가 활성화되어 있으면 적용을 미룹니다.

## 구조 기준

- 도메인 전용 query key, cache invalidation, form state, page resource, mutation orchestration은 `src/features/{domain}` 아래에 둡니다.
- `src/composables`는 여러 feature가 공유하는 helper와 낮은 수준의 재사용 로직에 사용합니다.
- 도메인 로직은 `src/features/...`에서 직접 import하며, `src/composables` 아래에 호환용 re-export shim을 다시 만들지 않습니다.
- `components`는 재사용 UI, `views`는 route-level orchestration을 담당합니다.
- 백엔드 응답 envelope와 DTO 변경은 `src/api`, `src/types`, 관련 feature composable, UI consumer를 함께 맞춥니다.

### Dialog UI 규칙

- 일반 확인·입력 UI는 `BaseModal`의 기본 `layout="standard"`를 사용합니다. 본문에는 별도 shell 패딩을 두지 않고, 필드 묶음은 `nv-dialog-stack`, 메타 정보는 `nv-dialog-meta`, 읽기 전용 대상은 `nv-dialog-readonly`를 사용합니다.
- standard modal의 취소·제출 같은 최종 액션은 `#footer` 슬롯의 직접 자식으로 둡니다. 본문 안의 보조 액션은 해당 필드와 결합된 동작일 때만 허용합니다.
- 자체 스크롤·섹션 레이아웃이 필요한 대화창, 미리보기, 상세 shell은 `layout="immersive"`를 명시합니다. 공통 body 여백이 필요 없는 경우에만 `body-padding="none"`을 사용합니다.
- `BaseModal` 밖의 dialog는 `nv-dialog-overlay`와 `nv-dialog-surface`를 사용하고 `popover`, `sheet`, `media` 중 역할에 맞는 변형을 명시합니다. 모달 custom dialog는 `useDialogLifecycle`로 Escape, focus trap·복귀, scroll lock, 중첩 순서를 공유합니다.
- 알림 드롭다운 같은 non-modal dialog에는 `aria-modal`과 scroll lock을 적용하지 않습니다. listbox, menu, tooltip과 단순 시각 overlay는 dialog 계약 대상이 아닙니다.
- 확인·사유 입력은 `useConfirm()`의 `confirm` 또는 `confirmWithReason`을 사용합니다. 생산 코드에서 브라우저 기본 `window.alert`, `window.confirm`, `window.prompt`를 직접 호출하지 않습니다.
- 새 UI는 `npm run check:ui`로 중복 패딩, 구형 액션 wrapper, 분류되지 않은 raw dialog가 없는지 확인합니다.

## 지원 언어

한국어(`ko`), 영어(`en`), 일본어(`ja`)를 지원합니다. 내 정보 → 설정 → 일반에서 언어를 저장하면 화면과 API 응답 언어가 바뀌고, 다음 로그인에도 저장한 설정을 불러옵니다. 기본 언어는 한국어이며 영어·일본어 번역은 선택할 때 지연 로딩합니다. 날짜·숫자는 선택한 언어 형식으로 표시하고, 표시 시간대는 별도 설정을 따릅니다.

## 주요 기능

- 반응형 커뮤니티 UI와 다크모드
- 게시판, 게시글, 댓글, 검색, 신고 UI
- TipTap 기반 게시글 작성/수정 에디터
- 커스텀 노비콘 등록, 수정, 목록, picker
- 사용자 설정, 프로필, 쪽지, 알림, 구독 게시판
- 관리자 대시보드와 관리 화면
- OAuth callback, token refresh, route guard
- SSE 기반 실시간 알림과 브라우저 Web Push 구독·설정
- 설치형 PWA, 오프라인 fallback, 작성 중인 폼의 보호가 해제되면 새 버전 자동 적용
- SEO sitemap/prerender scripts

## 시작하기

### 요구 사항

- Node.js `>=24.22.3 <25` (2026-11-11 보안 패치 최소 버전; Docker·CI·`.nvmrc`는 24.22.3 사용)
- npm

### 설치

```bash
npm ci
```

lockfile 갱신이 필요한 명시적 의존성 변경 작업이 아니라면 `npm install`보다 `npm ci`를 사용합니다.

로컬 기준 버전은 `.nvmrc`에 고정되어 있습니다. Windows에서 nvm-windows를 사용한다면 `frontend/`에서 다음 순서로 준비합니다.

```powershell
$frontendNodeVersion = (Get-Content .nvmrc -Encoding UTF8).Trim()
nvm install $frontendNodeVersion
nvm use $frontendNodeVersion
node --version
npm.cmd ci
npm.cmd run check:dependencies
```

macOS/Linux의 nvm에서는 `nvm install`과 `nvm use`가 `.nvmrc`를 읽습니다. 다른 런타임 관리자를 사용해도 `package.json`의 Node 범위를 충족해야 합니다. `.npmrc`의 `engine-strict=true`는 지원하지 않는 Node에서 의존성 설치를 중단합니다. 브랜치 이동이나 잠금 파일 변경 후에는 `npm ci`와 `npm run check:dependencies`를 실행한 뒤 테스트·타입 검사·빌드를 실행합니다. `check:dependencies`는 `npm ls --all --package-lock-only`로 잠금 파일 전체 의존성 트리의 `invalid`/`missing` 및 peer 충돌을 검사합니다. 잠금 파일을 사용하는 `npm ci`가 성공해도 optional peer의 버전 충돌을 놓칠 수 있으므로 CI에서도 설치 직후 이 검사를 실행합니다. 기존 `node_modules`로 통과한 결과는 잠금 파일 버전의 검증을 대신하지 않습니다.

TypeScript major 업그레이드는 `openapi-typescript`, `typescript-eslint`, `vue-tsc`의 지원 범위를 함께 확인한 뒤 진행합니다. `@vitest/eslint-plugin`은 TypeScript 5와 호환되는 1.6.27로 고정합니다. 1.6.28은 TypeScript 6 이상을 요구하지만 현재 `openapi-typescript`는 5.x를 요구하므로 Dependabot에서 해당 버전만 제외합니다. 이후 호환 릴리스가 나오면 pin과 예외를 다시 검토합니다. peer 검사를 끄거나 `--legacy-peer-deps`로 충돌을 우회하지 않습니다.

`--package-lock-only`는 운영체제별로 설치에서 제외되는 선택적 네이티브 패키지까지 잠금 파일의 올바른 버전 경로로 검사합니다. 설치된 트리만 검사하면 glibc 환경에서 제외된 musl 패키지 대신 다른 버전의 상위 패키지를 찾아 오탐할 수 있습니다. optional peer를 포함한 호환성 검사는 유지하며, 실제 설치와 실행 검증은 `npm ci` 및 후속 빌드·테스트가 담당합니다.

보안 패치를 위해 `package.json`의 `overrides`에서 Satori의 `fflate`를 0.7.5로,
Tailwind typography의 `postcss-selector-parser`를 7.1.7로 지정합니다. 상위 패키지가
취약한 버전을 고정하고 있어 해당 의존 경로에만 적용합니다. 상위 패키지가 수정
버전을 채택하면 override 제거를 검토하고, 변경 시 공유 이미지 생성과 typography
CSS 출력을 확인합니다. Vitest와 `@vitest/coverage-v8`는 동일 버전으로 갱신합니다.

2026-11-18 보안 갱신에서는 취약 범위의 `glob`을 14.0.6, `minimatch`를 11.0.9,
`serialize-javascript`를 7.1.4로 제한합니다. Glob/Minimatch major 변경은 lint,
테스트 파일 탐색, production build와 PWA precache 검증을 함께 수행해야 합니다.

`picomatch`는 공식 수정 릴리스가 없어 4.0.7에
[upstream PR #237](https://github.com/micromatch/picomatch/pull/237)의 단일 분기 반복
extglob 수정안을 기반으로 로컬 패치를 적용합니다. 기존 파서의 토큰을 사용해 따옴표와
POSIX 문자클래스의 반복 의미를 보존하고, 경로 구분자 등 안전한 병합을 증명할 수 없는
패턴은 Picomatch의 기존 위험 패턴 처리처럼 리터럴로 취급합니다.
`scripts/patch-picomatch.mjs`는 공식 tarball에서 확인한
원본과 수정 후 SHA-256을 검사하고, 다른 버전이나 변형된 파일은 수정하지 않고 실패합니다.
`npm ci`의 `postinstall`에서 적용하며, `npm run check:dependencies`는 적용 여부도
검증합니다. 기본 build/dev/test 및 CI lint/type-check 진입점도 패치 누락 시 중단합니다.
`npm ci --ignore-scripts`를 사용하는 환경은 다른 도구 실행 전에
`npm run security:patch`를 명시적으로 실행해야 합니다.

패키지 버전은 4.0.7로 유지하므로 `npm audit`의 GHSA-fc5q-39xc-vjpf 경고는 계속
표시됩니다. 취약점을 숨기거나 감사 실패를 일괄 무시하지 않습니다. 공격 입력은 별도
프로세스의 시간 제한을 둔 `scripts/__tests__/dependency-security.spec.mjs`에서 검증합니다.
공식 수정 버전이 출시되면 override·로컬 패치·설치 hook을 함께 제거하고 재검증합니다.

### 개발 서버

```bash
npm run dev
```

기본 주소:

```text
http://localhost:5173
```

## 환경 변수

로컬 환경 변수는 커밋하지 않는 Vite env 파일에 둡니다.

- `frontend/.env.local`
- `frontend/.env.development.local`

개발 서버·빌드 설정과 브라우저 코드가 사용하는 변수를 구분합니다.

| 변수 | 소비 위치와 역할 |
| --- | --- |
| `VITE_API_BASE_URL` | Vite 개발 서버의 `/api`, `/oauth2` proxy 대상. 기본 `http://localhost:8080` |
| `VITE_API_URL` | 브라우저 Axios API base URL. 기본 `/api/v1` |
| `VITE_INQUIRY_BOARD_URL` | 문의 작성 화면의 게시판 식별자. 기본 `inquiry` |
| `VITE_COMMIT_HASH` | 빌드 시 `__COMMIT_HASH__`로 주입. 없으면 Vite가 Git SHA 조회 |
| `VITE_WEB_VITALS_ENDPOINT` | production Web Vitals 전송 경로. 비어 있으면 전송하지 않음 |
| `VITE_ANALYZE` | Vite production build의 bundle 분석 활성화 |

`VITE_*` 값에는 브라우저에 공개하면 안 되는 비밀을 넣지 않습니다.

`VITE_WEB_VITALS_ENDPOINT`는 production Web Vitals 전송 경로를 지정합니다. `VITE_ANALYZE=true`는 production build에서 bundle 분석 보고서를 생성하며, `--mode analyze`도 같은 분석 기능을 활성화합니다.

## 검증 명령

```bash
npm run lint:ci
npm run check:ui
npm run type-check
npm run test:run
```

대상 테스트만 실행할 때:

```bash
npm run test:run -- PostForm.spec.ts
npm run test:run -- usePost.spec.ts
npm run test:run -- EmoticonRegister.spec.ts
```

커버리지가 필요한 경우:

```bash
npm run coverage
```

OpenAPI 계약과 브라우저 흐름 검증:

```powershell
npm.cmd run api:check
npm.cmd run test:e2e
```

`api:check`는 `../docs/api/openapi-frontend.json`에서 생성한 타입이 `src/types/generated/api.ts`와 일치하는지 확인합니다. 의도적으로 API snapshot을 갱신했을 때는 `npm.cmd run api:generate`로 재생성합니다.

`test:e2e`는 production build 후 기본 Playwright suite를 실행합니다. `test:e2e:run`은 기존 build를 사용하며, 다운로드·HTML sandbox·별도 통합 suite는 각각 `test:e2e:download`, `test:e2e:sandbox`, `test:e2e:full`의 별도 설정을 사용합니다. `test:e2e:full`은 실행 중인 대상 서버의 `E2E_BASE_URL` 설정이 필요합니다. `src/test/setup.ts`는 Vitest 공통 환경이며 browser tests는 `e2e/`에 있습니다.

이미지 로딩·실패 상태는 `npm.cmd run test:e2e:images`로 검증하며 CI에서도 별도로 실행합니다. 별도 Vite 서버(4182 포트)에서 Chromium·WebKit으로 지연 응답, 인증 이미지 실패, 크기 유지, 모바일 및 동작 줄이기 설정을 확인하며 백엔드 연결은 필요하지 않습니다.

## 빌드

일반 production build (`vite build`와 `pwa:verify`, 타입 검사는 별도 `type-check`):

```bash
npm run build
```

SEO sitemap/prerender 절차까지 포함한 build:

```bash
npm run build:seo
```

SEO 정적 페이지는 공개 URL의 스페이스 식별자와 글 번호로 제목과 링크를 구분합니다. OG 이미지는 사이트 브랜드만 포함합니다. 게시글·게시판 원문은 API 권한 확인 뒤 화면에 표시하며, 상세 정책은 [SEO 정적 콘텐츠 정책](../docs/ops/seo-static-content-policy.md)을 참고합니다.

로컬 Docker runtime에 frontend 변경을 반영해야 하는 경우 repository root에서 실행합니다.

```bash
docker compose build frontend
```

`docker compose build frontend`는 `frontend/Dockerfile`을 사용해 `noviis-frontend:local` 이미지를 만들며, 이미지 build stage 안에서 `npm run build`를 실행합니다.

## 관련 문서

- [frontend/AGENTS.md](./AGENTS.md): AI agent 작업 규칙
- [frontend/docs/frontend-commonization-guidelines.md](./docs/frontend-commonization-guidelines.md): 공통화와 feature boundary 기준
- [docs/design-notes/frontend-color-token-guidelines-2026-05-29.md](../docs/design-notes/frontend-color-token-guidelines-2026-05-29.md): 색상 token 사용 기준
- [docs/qa/frontend-dark-mode-smoke-checklist-2026-05-29.md](../docs/qa/frontend-dark-mode-smoke-checklist-2026-05-29.md): 다크모드 smoke checklist
