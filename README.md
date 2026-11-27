# ATV 리모컨 (Android용 Apple TV 리모컨)

광고, 인앱 결제, 외부 클라우드 서버 없이 로컬 Wi-Fi 네트워크에서 **Apple 공식 Companion Link 프로토콜**로 Apple TV 4K를 직접 제어하는 Android 네이티브 앱입니다. SK브로드밴드 B tv(애플TV 셋톱박스) 및 국내 OTT 환경에 맞춰 설계되었습니다.

### 📲 휴대폰 설치용 APK 바로 다운로드
* **[최신 APK 다운로드 (`ATV-Remote.apk`)](https://github.com/ryuisaka/apple-tv-remote-android/releases/latest/download/ATV-Remote.apk)** *(저장소 우측/하단 **Releases** 메뉴에서도 언제든 내려받을 수 있습니다.)*

---

## 1. 주요 기능

* **무설정 기기 자동 탐색 (mDNS / Bonjour)**
  * 동일 내부망(예: `192.168.55.x`) 내 `_companion-link._tcp` 서비스를 브로드캐스트하는 Apple TV를 자동 검색합니다.
  * 검색이 제한된 네트워크 환경을 위한 **수동 IP / 포트 연결**도 지원합니다.
* **공식 4자리 PIN 보안 페어링 및 자동 재연결**
  * 최초 연결 시 TV 화면에 표시되는 4자리 PIN 번호로 **HAP SRP-6a (3072-bit) + Ed25519** 장기 인증키를 교환합니다.
  * 이후 앱 실행 시 **X25519 + ChaCha20-Poly1305** 암호화 세션으로 즉시 자동 재연결됩니다.
* **3가지 조작 패드 모드**
  * **터치패드(스텝):** 드래그 거리에 비례해 햅틱 피드백과 함께 방향 이동 명령을 전달합니다. B tv 편성표, 유튜브, 넷플릭스 등 격자형 메뉴에서 미끄러짐 없이 정확하게 조작할 수 있습니다.
  * **트랙패드(연속):** Siri 리모컨의 유리 터치패드와 동일하게 `0~1000` 정규화 좌표 스트림(`_hidT`)을 실시간 전송합니다.
  * **십자키(D-Pad):** 상·하·좌·우 방향키(길게 누르면 연속 반복 입력) 및 중앙 확인 버튼을 제공합니다.
* **앱 바로가기 바 & 실시간 설치 앱 런처**
  * 연결 즉시 Apple TV에 설치된 실행 가능 앱 목록(`FetchLaunchableApplicationsEvent`)을 조회합니다.
  * **B tv, YouTube, Netflix, 쿠팡플레이, TVING, Wavve, Disney+, Apple TV** 등 자주 쓰는 앱을 상단 바로가기 바에서 원터치로 실행(`_launchApp`)합니다.
  * `전체 앱 / 편집` 시트에서 검색 및 `★` 별표 아이콘으로 상단 고정 앱을 자유롭게 편집할 수 있습니다.
* **실시간 TV(B tv) 및 편의 제어**
  * **채널 ▲ / ▼ 전용 로커 버튼** (`ChannelIncrement` / `ChannelDecrement`)
  * **볼륨 + / - 로커 버튼** 및 **스마트폰 측면 물리 볼륨 버튼 연동** (설정에서 ON/OFF 가능)
  * **10초 앞/뒤 탐색(`-10s / +10s`)**, 재생/일시정지, Siri/검색 호출, 전원(잠자기/깨우기), 홈 버튼 길게 눌러 **tvOS 제어센터** 열기 지원

---

## 2. 기술 스택 및 요구 사항

| 항목 | 버전 / 사양 |
| :--- | :--- |
| **언어** | Kotlin `2.0.21` (JVM Target 17) |
| **Android SDK** | `minSdk = 26` (Android 8.0+), `targetSdk = 35`, `compileSdk = 35` |
| **Android Gradle Plugin** | `8.7.3` |
| **UI 프레임워크** | Jetpack Compose (BOM `2024.11.00`, Material 3) |
| **비동기 처리** | Kotlin Coroutines & StateFlow (`1.9.0`) |
| **암호화 라이브러리** | BouncyCastle `bcprov-jdk18on:1.77` (SRP-6a 보조, HKDF-SHA512, Ed25519, X25519, ChaCha20-Poly1305) |
| **단위 테스트** | JUnit `4.13.2` |

---

## 3. 프로젝트 구조

```text
AppleTvRemote/
├── app/
│   ├── build.gradle.kts                  # 앱 모듈 빌드 설정 및 의존성
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml       # 네트워크, Wi-Fi MulticastLock, 진동 권한 정의
│       │   ├── java/com/ryuisaka/appletvremote/
│       │   │   ├── MainActivity.kt       # 엔트리 액티비티 및 물리 볼륨키 이벤트 연동
│       │   │   ├── discovery/
│       │   │   │   └── AppleTvDiscovery.kt   # Android NsdManager 기반 Apple TV mDNS 탐색
│       │   │   ├── protocol/
│       │   │   │   ├── CompanionClient.kt    # Companion Link 세션, 페어링, HID/터치/앱 런처 클라이언트
│       │   │   │   ├── CompanionModels.kt    # 프레임 타입, HID/미디어 명령 코드, 한국 OTT 프리셋 모델
│       │   │   │   ├── HapCrypto.kt          # Ed25519, X25519, HKDF-SHA512, ChaCha20-Poly1305 구현
│       │   │   │   ├── HapSrp.kt             # HAP 규격 3072-bit SRP-6a 클라이언트 구현
│       │   │   │   ├── Opack.kt              # Apple CoreUtils OPACK 바이너리 인코더/디코더
│       │   │   │   └── Tlv8.kt               # HAP TLV8 직렬화 및 255바이트 초과 청크 분할/병합
│       │   │   ├── storage/
│       │   │   │   └── CredentialStore.kt    # 페어링 키, 마지막 연결 기기, 즐겨찾기 앱 로컬 저장소
│       │   │   └── ui/
│       │   │       ├── RemoteScreen.kt       # Compose 기반 리모컨 UI, 터치패드 제스처, 모달 시트
│       │   │       └── RemoteViewModel.kt    # 연결 상태 머신 및 UI 상태 관리 ViewModel
│       │   └── res/                      # 앱 아이콘(적응형 벡터), 테마, 문자열 리소스
│       └── test/java/com/ryuisaka/appletvremote/
│           └── ProtocolUnitTest.kt       # OPACK, TLV8, SRP-6a, 암호화 라운드트립 단위 테스트
├── docs/
│   └── ARCHITECTURE_AND_PROTOCOL.md      # 아키텍처 및 Companion Link 프로토콜 상세 설계 문서
├── build.gradle.kts
├── settings.gradle.kts
└── gradle.properties
```

---

## 4. 빌드 및 테스트 방법

### 방법 A: PowerShell (CLI 빌드)
```powershell
# 단위 테스트 실행 및 디버그 APK 빌드
& "$env:USERPROFILE\.gradle\wrapper\dists\gradle-9.0.0-bin\d6wjpkvcgsg3oed0qlfss3wgl\gradle-9.0.0\bin\gradle.bat" -p "D:\asus_ap_firmware_update\AppleTvRemote" testDebugUnitTest assembleDebug
```

### 방법 B: Android Studio
1. Android Studio에서 `D:\asus_ap_firmware_update\AppleTvRemote` 폴더를 엽니다.
2. Gradle Sync 완료 후 상단 메뉴 **Build > Build App Bundle(s) / APK(s) > Build APK(s)**를 실행합니다.
3. 생성된 APK 경로:
   * `app/build/outputs/apk/debug/app-debug.apk`

---

## 5. 상세 프로토콜 및 설계 문서
내부 아키텍처, 암호화 핸드셰이크(SRP-6a / Pair-Verify), OPACK 포맷, 패킷 명세 및 기능 확장 가이드는 [docs/ARCHITECTURE_AND_PROTOCOL.md](docs/ARCHITECTURE_AND_PROTOCOL.md)를 참고하세요.
