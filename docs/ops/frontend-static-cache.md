# 프론트엔드 정적 자산과 PWA 캐시

## 배포와 이전 버전 호환

[운영 프론트엔드 배포](../../.github/workflows/deploy-frontend.yml)는 검증된 새 빌드를 준비할 때 현재 서비스 중인 파일 중 새 빌드에서 빠진 해시 자산을 함께 복사한다. JS·CSS와 빌드에서 사용하는 이미지·폰트·WASM만 대상이다. HTML, 서비스 워커, 복구 스크립트, 소스 맵, 릴리스 정보와 하위 디렉터리는 승계하지 않는다. 같은 경로에 새 파일이 있으면 새 파일을 그대로 사용한다.

보존 기간은 자산이 처음 빠진 배포부터 48시간이다. 그 뒤 첫 배포에서 제외한다. 연속 배포로 기한이 갱신되지 않으며 별도 삭제 작업은 없다. 배포 계정은 리눅스 호스트에서 Python 3을 실행하고 기존 자산과 `.noviis-retired-assets.json`을 읽을 수 있어야 한다. 이 파일은 시각만 기록하며 배포 계정만 읽고 쓸 수 있다(0600). 활성화 전에 링크, 잘못된 보존 정보, 배포물의 동일 이름 파일 등으로 검증이 실패하면 기존 사이트를 유지한다. 롤백은 기존 경로와 보존 정보를 함께 복원한다. 첫 적용 전에 이미 없어진 파일은 복원되지 않는다.

## HTTP와 앱 복구

운영 템플릿 `deploy/nginx/noviis.conf`와 Docker `frontend/nginx.conf`는 `/assets/`, `/js/`, `/css/`, `/img/`, `/fonts/`의 정상 파일에만 immutable 캐시를 적용한다. 누락된 자산과 보존 정보 경로는 보안 헤더와 함께 `404`, `Cache-Control: no-store`를 반환한다. 홈·SPA·게시판·게시글 HTML과 `/service-worker.js`, `/app-recovery.js`도 no-store다. API·OAuth·파일 프록시는 경로 끝이 .html이어도 기존 백엔드로 전달한다.

서비스 워커는 온라인 문서 탐색에서 HTTP 캐시를 건너뛰고 서버에 먼저 요청한다. 네트워크 실패 시 홈은 저장한 앱 셸, 다른 경로는 오프라인 안내를 사용한다. 설치 시점과 캐시를 읽을 때 JS·CSS의 HTTP 상태와 MIME을 확인한다. 활성화 시 `noviis-static-v1`의 잘못된 응답만 정리한다. 다른 캐시 전체나 사용자 저장소는 지우지 않는다.

페이지 이동에 필요한 파일을 불러오지 못하면 라우터와 PWA가 같은 갱신 절차를 사용한다. 입력 보호를 지키고 새 워커 전환을 기다리며, 업데이트 확인이 끝나지 않으면 8초 뒤 한 번만 새로고침을 시도한다. 다시 실패하면 초기 묶음에 포함된 오류 화면을 연다. 초기 모듈이 실행되기도 전에 실패하는 경우에는 독립된 `/app-recovery.js`가 한 번 재시도한다. 세션 저장소를 사용할 수 없거나 자동 재시도를 소진하면 수동 새로고침을 안내한다.

## 로컬 검증

Node 24, frontend 의존성, Playwright Chromium, Python 3, Bash와 Docker 엔진을 준비한다. 저장소 루트에서 다음 Windows PowerShell 명령을 실행한다.

```powershell
npm.cmd --prefix frontend run test:run -- src/utils/__tests__/staticAssetCache.spec.ts src/__tests__/pwa.spec.ts src/router/__tests__/index.spec.ts
npm.cmd --prefix frontend run build
npm.cmd --prefix frontend run test:e2e:run -- e2e/pwa.spec.ts e2e/deploy-recovery.spec.ts
node --test '--test-name-pattern=retired|retention' deploy/scripts/tests/inline-deployment.test.mjs
& 'C:/Program Files/Git/bin/bash.exe' deploy/scripts/test-nginx-config.sh
```

macOS/Linux에서는 `bash deploy/scripts/test-nginx-config.sh`를 실행한다. 이 검증은 임시 파일과 고정 Nginx 이미지로 운영 및 Docker 템플릿에서 각각 29개 HTTP 응답의 상태·캐시·보안 헤더를 검사한다. 실제 운영 호스트에는 접속하지 않는다.

`frontend/e2e/pwa.spec.ts`는 새 frontend 빌드 후 Chromium에서 오염 캐시 정리, 늦게 저장된 HTML 거부, 정상 JS 복구, 기존 정상 자산의 오프라인 재사용을 검사한다. 기존 cold-offline app shell 검증도 유지한다.

## 운영 적용과 복구

2026-12-17 운영 Nginx의 캐시 규칙을 반영하고 공개 HTTPS에서 검증했다. 이전 릴리스의 누락된 JS 6개와 CSS 1개는 모두 404·no-store, 현재 JS와 CSS는 200·immutable, 홈과 게시판 HTML은 200·no-store였다. 당시 활성 릴리스는 `79785eb86`이었다. 이전 파일 보존과 앱 복구 코드는 해당 변경을 포함한 프론트엔드 배포부터 동작한다.

[현재 배포 workflow](../../.github/workflows/README.md)는 frontend artifact만 교체하며 Nginx 템플릿을 자동 설치하거나 reload하지 않는다. 운영 변경 권한이 있는 담당자가 현재 호스트 설정을 백업하고 수정된 location을 반영한 뒤 `nginx -t` 성공을 확인하여 reload해야 한다. 별도 작업 없이 저장소 파일만 수정한 상태를 운영 반영 완료로 취급하지 않는다. 이 과정은 API·인증 설정이나 데이터 저장소를 바꾸지 않는다.

적용 전 현재 HTML의 JS와 CSS 경로를 기록한다. 적용 후 이전·현재 파일이 각각 정상 MIME과 immutable 정책으로 200을 반환하고, 존재하지 않는 `/js/` 및 `/assets/` URL과 `/.noviis-retired-assets.json`이 HTML 앱 셸 없이 404·no-store를 반환하는지 확인한다. 홈과 `/boards/`, 실제 게시글, 복구 스크립트의 no-store와 릴리스 식별자도 확인한다. 새 워커 활성화 후 홈을 오프라인으로 다시 열어 본다.

Nginx 검사·reload가 실패하면 백업 설정으로 복구하고 구문과 응답을 다시 확인한다. 이후의 인증서·프록시 변경이 덮어써지지 않도록 백업 시점과 현재 설정의 차이를 먼저 확인한다. 프론트엔드 롤백 시에도 누락 파일에 404·no-store를 반환하는 설정을 유지한다.
