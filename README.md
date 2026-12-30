<p align="center">
  <img src="docs/assets/droidsvn_icon.png" alt="DroidSVN App Icon" width="144" />
</p>

<h1 align="center">DroidSVN</h1>

<p align="center">
  <strong>TortoiseSVN의 친숙한 사용 경험을 스마트폰에 맞게 재설계한 안드로이드 Subversion(SVN) 클라이언트</strong><br/>
  Material 3 Native UX • SVNKit 1.10 Engine • Git Diff &amp; WinMerge Diff (좌우/상하 분할) • VS Code 스타일 워크스페이스 코드 에디터
</p>

---

## 주요 화면 미리보기 (Screenshots)

<table>
  <tr>
    <td align="center" width="25%">
      <img src="docs/assets/screenshot_explorer.png" alt="Working Copy Explorer & TortoiseSVN Actions" width="220" /><br/>
      <strong>1. Working Copy 탐색기 &amp; TortoiseSVN 시트</strong><br/>
      <sub>파일/폴더 상태 오버레이 배지, 브레드크럼, 상태 필터 및 롱프레스 컨텍스트 바텀시트</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/assets/screenshot_winmerge_diff.png" alt="Git Diff & WinMerge Diff Viewer" width="220" /><br/>
      <strong>2. Git Diff &amp; WinMerge Diff 뷰어</strong><br/>
      <sub>Git Unified Diff / WinMerge 스타일 즉시 전환, 좌우(Side-by-Side)·상하(Top-Bottom) 분할 및 인라인 하이라이트</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/assets/screenshot_vscode_editor.png" alt="VS Code-style Workspace Code Editor" width="220" /><br/>
      <strong>3. VS Code 스타일 워크스페이스 에디터</strong><br/>
      <sub>숨기기 가능한 사이드바 파일 트리, 멀티 파일 탭(미저장 ● 표시), SVN 상태 표시 및 즉시 Diff/Commit</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/assets/screenshot_commit.png" alt="SVN Commit Screen" width="220" /><br/>
      <strong>4. SVN Commit &amp; 최근 메시지</strong><br/>
      <sub>변경 파일 체크리스트, Recent Messages 재사용, Unversioned 자동 추가 및 커밋 전 즉시 Diff 확인</sub>
    </td>
  </tr>
</table>

---

## 핵심 기능 (Features)

### 1. TortoiseSVN 스타일 모바일 UX
- **상태 오버레이 배지 (Status Overlay Badges)**: 데스크톱 TortoiseSVN 탐색기와 동일한 직관적 배지 시스템
  - 초록 체크(`Normal`), 빨강 느낌표(`Modified`), 노랑 삼각형(`Conflicted`), 파랑 플러스(`Added`), 빨강 X(`Deleted`), 회색 물음표(`Unversioned`), 금색 자물쇠(`Locked`)
  - 하위 폴더에 수정/충돌 파일이 있으면 상위 폴더 배지에도 자동 반영됩니다.
- **한 손 조작 컨텍스트 바텀시트**: 파일/폴더 롱프레스 또는 `SVN ▾` 버튼으로 `Update`, `Commit`, `Show Log`, `Diff`, `Revert`, `Add`, `Delete`, `Resolve Conflict`, `Blame (Annotate)`, `Lock/Unlock`, `svn:ignore`, `Properties`, `Branch / Tag`, `Switch`, `Merge`, `Relocate`, `Cleanup`, `Export`, `Create Patch`를 터치 친화적으로 실행합니다.
- **실시간 TortoiseSVN 진행 로그 다이얼로그**: 작업 중 발생하는 `A`/`U`/`D`/`G`/`C`/`M` 이벤트를 실시간 컬러 스트림으로 표시하고 작업 취소 및 Activity 탭 기록 조회를 지원합니다.

### 2. 듀얼 Diff 뷰어 — Git Diff & WinMerge (좌우 / 상하 분할)
- **Git Diff (Unified)**: 파일 헤더, `@@` Hunk, 이전/이후 라인 번호 거터, 추가(`+`)/삭제(`-`) 하이라이트 및 통계 배지 제공.
- **WinMerge 스타일**:
  - 수정된 행을 좌우/상하로 1:1 정렬하고 **인라인 문자 단위 변경 하이라이트**와 빈 슬롯 패딩을 표시합니다.
  - **좌우 분할(Side-by-Side)** ↔ **상하 분할(Top-Bottom, 양방향 스크롤 동기화 토글 지원)**을 상단 버튼으로 즉시 전환할 수 있어 세로 스마트폰 화면에서도 긴 코드 라인을 쾌적하게 비교할 수 있습니다.
  - **이전/다음 변경 블록 이동 (`▲` / `▼`)** 및 우측 **Location Overview 미니맵 바**를 제공합니다.

### 3. VS Code 스타일 워크스페이스 코드 에디터
- 워킹카피 전체를 계층형 **파일 트리 사이드바**로 탐색하며, 상단 토글 버튼 또는 바깥 영역 터치로 사이드바를 깔끔하게 **숨기기/펼치기**할 수 있습니다.
- 열어둔 파일은 상단 **멀티 탭 바**로 관리되며, 미저장 변경(`●`), SVN 상태 코드(`M`/`A`/`C`/`?`), 닫기 전 저장 확인, 파일 내 검색, 줄 번호 거터, 줄바꿈(Word Wrap), 단건/전체 저장, 그리고 에디터에서 바로 **Diff 보기** 및 **Commit**을 지원합니다.

### 4. 완전한 Subversion 엔진, 인증 및 저장소 지원
- **SVNKit 1.10.11 순수 Java 엔진**: `http://`, `https://`, `svn://`, `svn+ssh://`, `file://` 프로토콜 및 데스크톱 TortoiseSVN(1.7~1.10+) `.svn` 워킹카피 포맷과 완벽 호환됩니다.
- **충돌 해결기 (Conflict Resolver)**: `Use Mine`, `Use Theirs`, `Revert to Base`, `Mine vs Theirs` 비교 및 충돌 마커(`<<<<<<<`/`=======`/`>>>>>>>`) 수동 편집 후 `Mark Resolved`를 지원합니다.
- **Repo Browser**: 체크아웃 없이 원격 저장소 트리 탐색, 북마크, 파일 미리보기(`svn cat`), 원격 폴더 생성/삭제, Branch/Tag, Checkout을 수행합니다.
- **암호화 인증 & SSL 신뢰 관리**: Android Keystore(`EncryptedSharedPreferences`) 기반 자격 증명 암호화 저장 및 사설(Self-Signed) SSL 인증서 지문 확인/신뢰 다이얼로그를 제공합니다.
- **저장소 유연성**: 추가 권한 없이 바로 쓰는 **앱 전용 저장소**를 기본으로 하되, 외부 코드 에디터/IDE와 워킹카피를 공유할 수 있는 **공용 저장소(`All Files Access`)** 선택을 지원합니다.
- **오프라인 로컬 데모 샌드박스**: 원격 서버 없이도 앱 내에서 실제 FSFS Subversion 저장소와 워킹카피를 원클릭으로 생성해 모든 기능을 바로 체험할 수 있습니다.
- **앱 내 APK 새 버전 체크 & 업데이트**: GitHub Releases(및 `version.json` 폴백)에서 새 버전을 자동/수동으로 확인하고, APK 다운로드 진행률 표시 및 `FileProvider`를 통한 원탭 업데이트 설치를 지원합니다.

---

## 아키텍처 (Architecture)

```text
app/src/main/java/com/droidsvn/app/
├── DroidSvnApplication.kt          # SVNKit pure-Java 초기화 및 의존성 컨테이너
├── MainActivity.kt                 # Navigation Compose 4-Tab + 상세 화면 호스트
├── model/
│   └── SvnModels.kt                # WorkingCopy, Status, Diff/WinMerge, Log, Blame, Settings 모델
├── core/svn/
│   ├── SvnEngine.kt                # 전체 SVN 명령 Suspend 인터페이스
│   ├── SvnKitEngine.kt             # SVNKit 1.10.11 구현 (이벤트 스트리밍 & 취소 지원)
│   ├── SvnAuthBridge.kt            # Keystore 인증 & UI 프롬프트 브릿지 (Auth/SSH/SSL)
│   └── DiffParser.kt               # Unified Diff 파서 + WinMerge 정렬 행/인라인 하이라이트 빌더
├── data/
│   ├── EncryptedCredentialStore.kt # Android Keystore AES256-GCM 암호화 저장소
│   ├── StorageManager.kt           # 앱 전용/공용 저장소(All Files Access) & FileProvider
│   └── DroidSvnRepository.kt       # WorkingCopy, 북마크, 최근 커밋 메시지, 활동 로그 영속화
└── ui/
    ├── theme/Theme.kt              # Subversion Blue + Android Green Material 3 테마
    ├── components/                 # TortoiseSVN 오버레이 아이콘, 진행 다이얼로그, 인증 팝업
    ├── viewmodel/DroidSvnViewModel.kt
    └── screens/                    # WorkingCopies, Explorer, WorkspaceEditor, Commit,
                                    # DiffViewer(Git/WinMerge), Log, Blame, Conflict, RepoBrowser, Settings
```

---

## 빌드 및 정식 릴리즈 서명 (Build & Release Signing)

### 요구 사항
- JDK 17+ / Android SDK 35 (`minSdk 26`, `targetSdk 35`)

### 테스트 실행
```bash
# 단위 테스트(DiffParser, Repository) + 실제 로컬 FSFS SVN 통합 테스트
./gradlew testDebugUnitTest
```

### 정식 서명 릴리즈 APK 빌드
1. 릴리즈 키스토어가 없다면 생성합니다:
   ```bash
   keytool -genkeypair -v -keystore droidsvn-release.jks -storetype PKCS12 \
     -keyalg RSA -keysize 4096 -validity 10000 -alias droidsvn
   ```
2. 템플릿을 복사해 `keystore.properties`를 작성합니다 (`.gitignore`에 등록되어 Git에 커밋되지 않습니다):
   ```bash
   cp keystore.properties.example keystore.properties
   ```
   또는 환경 변수(`DROIDSVN_KEYSTORE_PATH`, `DROIDSVN_KEYSTORE_PASSWORD`, `DROIDSVN_KEY_ALIAS`, `DROIDSVN_KEY_PASSWORD`)로 주입할 수 있습니다.
3. 릴리즈 APK를 빌드하고 서명을 검증합니다:
   ```bash
   ./gradlew assembleRelease
   apksigner verify --verbose app/build/outputs/apk/release/app-release.apk
   ```
