# SEO 정적 콘텐츠 정책

## 적용 범위

정적 파일은 빌드 이후 게시글 삭제·비밀글 전환·블라인드·게시판 비공개 변경을 감지하지 못한다. 따라서 `frontend/scripts/prerender-posts.mjs`는 게시글 제목·본문·작성자·작성 시각, 게시판 이름·설명, 목록의 본문 요약을 배포 HTML에 저장하지 않는다. JSON-LD도 작성자와 발행 시각을 포함한 `Article` 대신 공통 `WebPage`를 사용한다. OG PNG에는 사이트 브랜드만 넣는다.

초기 HTML의 제목·설명·목록 링크와 JSON-LD는 공개 URL에 있는 스페이스 식별자와 글 번호로 구분한다. 예를 들어 `/board/free/post/17/`의 초기 제목은 `free 스페이스 게시글 #17 | NoviIs`다. 스페이스 이름이나 실제 글 제목을 API에서 가져와 정적 파일에 넣지 않는다. 사이트맵은 빌드 시점의 공개 URL 목록이므로 이후 삭제된 URL이 다음 빌드 전까지 남을 수 있지만, 해당 정적 페이지에는 변경 가능한 콘텐츠가 없다. Vue 화면에서 실제 내용을 읽는 기존 API와 권한 검사는 유지된다.

JavaScript를 실행하지 않는 검색·공유 봇에는 URL 식별자와 공개 상태 확인 안내가 보인다. 게시글별 미리보기를 다시 제공하려면 요청 시 공개 상태를 검증하는 렌더링 경로와 캐시 무효화 설계가 먼저 필요하다.

## 게시글 주소와 목록 복귀

게시판과 게시글의 공개 경로는 끝에 `/`를 붙인다. 게시판 목록의 페이지 번호는 기존처럼 `?page=N`으로 표현한다. 목록에서 글을 열 때 해당 번호는 Vue Router 방문 기록의 `boardListPage`에 0부터 시작하는 값으로 보관한다. 직접 진입한 글에 목록 위치나 검색 조건이 없으면 API의 `boardListPage`를 화면에 적용한다. 글 아래 목록을 넘겨도 게시글 URL은 유지한다. 목록 복귀 시 2페이지부터 주소에 1부터 시작하는 페이지 번호를 복원한다.

기존 게시글 링크의 명시적 페이지와 필터는 계속 읽는다. 공유 링크는 목록 쿼리를 제외하고 댓글 위치를 가리키는 프래그먼트를 유지한다. 표준 주소에는 쿼리와 프래그먼트를 포함하지 않는다.

## 배포와 확인

현재 배포 경로는 [GitHub Actions 운영 계약](../../.github/workflows/README.md)을 따른다. 새 frontend artifact 전체를 활성화해야 기존 본문 HTML과 게시글 제목 OG 파일도 공개 디렉터리에서 교체된다. 부분 파일 덮어쓰기나 이전 `dist`를 합치는 방식으로 배포하지 않는다. Nginx 설정·백엔드 API·DB 스키마 변경은 필요 없다.

backend와 frontend를 함께 배포할 때 운영 API를 읽는 frontend SEO 빌드는 backend 활성화와 실행 SHA 검증이 성공한 뒤 시작한다. frontend만 배포할 때는 요청하지 않은 backend의 skip을 허용한다. 사이트맵 API의 일시적인 502 등은 운영 계약의 제한된 횟수와 대기 시간으로 재시도하지만, 지속적인 장애에서는 strict 빌드를 실패시킨다. 재시도는 서버 기동 실패나 운영 복구를 대신하지 않는다.

`SEO_STRICT=true`의 API 실패, URL 0건, 산출물 개수, release SHA와 사이트맵 digest 검증은 유지한다. 로컬 Windows에서 Node 24와 설치된 frontend 의존성으로 다음 검증을 실행한다.

```powershell
cd frontend
npm.cmd run test:run -- scripts/__tests__
npm.cmd run type-check
```

`prerender-privacy.spec.mjs`는 공개 콘텐츠를 반환하는 로컬 API로 실제 prerender·manifest·산출물 검증 명령을 실행하고, 생성된 게시글·게시판·전체 게시판 HTML에 원문이 없는지 확인한다. 이 fixture 통과는 운영 배포 확인과 별개다.

배포 후 검증과 정기 SEO monitor는 사이트맵의 게시글 주소에 쿼리가 없고 끝에 슬래시가 하나인지 검사한다. 표본 글은 첫 HTTP 응답이 200이고 초기 HTML의 `head`에 해당 주소와 일치하는 canonical 링크가 정확히 하나여야 한다. 공개 상태나 검색 색인 등록까지 보장하는 검사는 아니다. Google의 재크롤링 이후 Search Console의 URL 검사에서 실제로 선택된 표준 주소와 렌더링된 글을 대조한다.

운영 적용 후 release SHA와 SEO monitor 결과를 확인하고, 글을 비공개로 바꾼 뒤 해당 URL의 원본 HTTP 응답에도 원문이 없는지 확인한다. 이전 artifact로 rollback하면 기존 노출 방식이 돌아오므로 콘텐츠 정책을 포함한 artifact로 복구해야 한다. 이미 외부 검색·공유 서비스가 저장한 사본은 새 배포만으로 회수되지 않는다.
