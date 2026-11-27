# 아키텍처 및 Apple TV Companion Link 프로토콜 명세

본 문서는 `ATV 리모컨` 앱의 내부 아키텍처와 Apple TV 제어에 사용된 **Companion Link (`rapportd`) 프로토콜**의 구현 세부 사항을 설명합니다.

---

## 1. 시스템 아키텍처 개요

앱은 단방향 데이터 흐름(UDF) 기반의 **UI (Jetpack Compose) ➔ ViewModel (`StateFlow`) ➔ Protocol / Discovery / Storage** 계층으로 분리되어 있습니다.

```mermaid
flowchart TD
    UI["RemoteScreen (Jetpack Compose)"]
    Act["MainActivity (물리 볼륨키 인터셉트)"]
    VM["RemoteViewModel (StateFlow 상태 관리)"]
    Disc["AppleTvDiscovery (NsdManager + MulticastLock)"]
    Store["CredentialStore (SharedPreferences)"]
    Client["CompanionClient (TCP 비동기 소켓)"]
    Crypto["HapSrpClient / HapCrypto / Tlv8"]
    Codec["Opack (CoreUtils 바이너리 직렬화)"]
    ATV["Apple TV 4K (_companion-link._tcp)"]

    Act --> VM
    UI --> VM
    VM --> Disc
    VM --> Store
    VM --> Client
    Client --> Crypto
    Client --> Codec
    Disc -. "mDNS 탐색" .-> ATV
    Client <== "ChaCha20-Poly1305 E_OPACK 프레임" ==> ATV
```

---

## 2. 네트워크 탐색 (mDNS Discovery)

* **서비스 타입:** `_companion-link._tcp.`
* **Android 멀티캐스트 처리:** 일부 Android 기기(삼성 갤럭시 등)는 절전 정책으로 인해 기본적으로 mDNS 멀티캐스트 패킷을 드롭합니다. `AppleTvDiscovery`는 탐색 시작 시 `WifiManager.MulticastLock`을 획득하고 탐색 종료 시 해제합니다.
* **필터링 및 식별자 추출:**
  * TXT 레코드의 `rpMd`(모델명)가 `Mac`, `iPhone`, `iPad`로 시작하는 기기는 제외하여 Apple TV만 표시합니다.
  * 고유 기기 ID는 `rpBA` ➔ `rpMac` ➔ `serviceName` 우선순위로 추출하여 IP가 변경되더라도 저장된 페어링 자격 증명을 매칭할 수 있게 합니다.

---

## 3. 프레임 구조 및 OPACK 직렬화

### 3.1 TCP 프레임 헤더 (4 Bytes)
모든 Companion Link TCP 패킷은 **1바이트 프레임 타입 + 3바이트 Big-Endian 페이로드 길이** 헤더를 가집니다.

| Frame Type | 코드 | 설명 |
| :--- | :---: | :--- |
| `PS_START` | `0x03` | 최초 PIN 페어링 시작 (`Pair-Setup M1`) |
| `PS_NEXT` | `0x04` | PIN 페어링 후속 단계 (`Pair-Setup M2 ~ M6`) |
| `PV_START` | `0x05` | 재연결 세션 검증 시작 (`Pair-Verify M1`) |
| `PV_NEXT` | `0x06` | 재연결 세션 검증 후속 단계 (`Pair-Verify M2 ~ M4`) |
| `U_OPACK` | `0x07` | 평문 OPACK 페이로드 |
| `E_OPACK` | `0x08` | ChaCha20-Poly1305 암호화 OPACK 페이로드 (16바이트 인증 태그 포함) |

### 3.2 OPACK 인코더 / 디코더 (`Opack.kt`)
Apple `CoreUtils` 프레임워크의 바이너리 직렬화 포맷으로, 모든 다중 바이트 수치는 **Little-Endian**으로 인코딩됩니다(UUID 16바이트만 Big-Endian).
* `0x01` / `0x02`: `true` / `false`
* `0x03`: `null` (또는 가변 길이 컨테이너 `0xDF`, `0xEF`, `0x9F`의 종료 마커)
* `0x08..0x2F`: 소형 정수 `0..39` (1바이트 압축)
* `0x30..0x33`: 1, 2, 4, 8바이트 정수 (`1 << (tag - 0x30)` 바이트)
* `0x35` / `0x36`: `Float32` / `Float64`
* `0x40..0x60`, `0x61..0x64`: UTF-8 문자열 (인라인 0~32바이트 또는 1~4바이트 길이 헤더)
* `0x70..0x90`, `0x91..0x94`: 원시 바이트 배열 (`ByteArray`)
* `0xA0..0xC0`, `0xC1..0xC4`: 이전에 디코딩된 다중 바이트 스칼라 객체를 가리키는 백레퍼런스 포인터
* `0xD0..0xDE` (`0xDF`), `0xE0..0xEE` (`0xEF`): 배열(`List`) 및 딕셔너리(`Map`)

---

## 4. 보안 페어링 및 세션 암호화 흐름

```mermaid
sequenceDiagram
    participant App as Android 앱 (CompanionClient)
    participant ATV as Apple TV 4K

    Note over App,ATV: [최초 1회] Pair-Setup (SRP-6a 3072-bit + SHA-512)
    App->>ATV: PS_START (0x03) {_pd: TLV(Method=0, State=M1), _pwTy: 1}
    ATV-->>App: PS_NEXT (0x04) {_pd: TLV(State=M2, Salt, ServerPubB)} (TV에 4자리 PIN 표시)
    App->>ATV: PS_NEXT (0x04) {_pd: TLV(State=M3, ClientPubA, ProofM1)}
    ATV-->>App: PS_NEXT (0x04) {_pd: TLV(State=M4, ServerProofM2)}
    App->>ATV: PS_NEXT (0x04) {_pd: TLV(State=M5, Enc[ClientID, Ed25519Pub, Sig])}
    ATV-->>App: PS_NEXT (0x04) {_pd: TLV(State=M6, Enc[AccessoryID, Ed25519Pub, Sig])}

    Note over App,ATV: [매 연결 시] Pair-Verify (X25519 + Ed25519)
    App->>ATV: PV_START (0x05) {_pd: TLV(State=M1, X25519ClientPub), _auTy: 4}
    ATV-->>App: PV_NEXT (0x06) {_pd: TLV(State=M2, X25519ServerPub, Enc[ServerID, Sig])}
    App->>ATV: PV_NEXT (0x06) {_pd: TLV(State=M3, Enc[ClientID, Sig])}
    ATV-->>App: PV_NEXT (0x06) {_pd: TLV(State=M4)}

    Note over App,ATV: 암호화 세션 초기화 (E_OPACK 0x08)
    App->>ATV: _systemInfo ➔ _sessionStart ➔ _touchStart ➔ _tiStart
    App->>ATV: FetchLaunchableApplicationsEvent (설치된 앱 목록 수신)
```

### 암호화 구현 시 주의 사항 (구현 반영됨)
1. **TLV8 대용량 청크 분할 (`Tlv8.kt`):** 3072-bit SRP 공개키(`384 bytes`)는 TLV8의 단일 길이 한계(`255 bytes`)를 넘기 때문에 동일 태그(`0x03`)의 연속 청크(`255 + 129 bytes`)로 분할 송신 및 병합 수신해야 합니다.
2. **SRP 패딩 규칙 (`HapSrp.kt`):**
   * `k = SHA512(PAD384(N) || PAD384(g))`
   * `u = SHA512(PAD384(A) || PAD384(B))`
   * `M1 = SHA512((SHA512(PAD384(N)) xor SHA512(0x05)) || SHA512("Pair-Setup") || Salt || A || B || K)`
3. **E_OPACK 스트림 암호화 (`CompanionClient.kt`):**
   * `Pair-Verify`에서 생성한 X25519 공유 비밀키(`sharedSecret`)에 HKDF-SHA512(`salt = ""`)를 적용하여 송신 키(`info = "ClientEncrypt-main"`)와 수신 키(`info = "ServerEncrypt-main"`)를 유도합니다.
   * 패킷마다 `0`부터 시작하는 12바이트 Little-Endian 카운터 논스를 사용하며, **4바이트 프레임 헤더를 ChaCha20-Poly1305의 AAD(Additional Authenticated Data)로 지정**해야 복호화 및 무결성 검증이 통과됩니다.

---

## 5. 주요 Companion 명령 페이로드 명세

모든 메시지는 `_i`(명령 식별자), `_t`(메시지 타입: `1`=Event, `2`=Request, `3`=Response), `_x`(16비트 트랜잭션 ID), `_c`(내용 딕셔너리)로 구성됩니다.

### 5.1 세션 초기화 (tvOS 18+ / 26+ 필수 순서)
최신 tvOS에서는 연결 직후 아래 초기화 단계를 거치지 않으면 앱 목록 조회 등이 타임아웃되거나 소켓이 닫힙니다.
1. `_systemInfo`: 클라이언트 식별자 및 모델 메타데이터 전달
2. `_sessionStart`: `{"_srvT": "com.apple.tvremoteservices", "_sid": <uint32>}` 전송 후 응답 `_sid`와 결합해 64비트 세션 ID 구성
3. `TVRCSessionStart`: `{"ProtocolVersionKey": "1.2"}` 등록 (tvOS 18+/26+에서 `FetchLaunchableApplicationsEvent` 응답을 받기 위한 필수 단계)
4. `_touchStart`: `{"_height": 1000.0f, "_width": 1000.0f, "_tFl": 0}` 가상 터치 표면 등록
5. `_tiStart`: `{}` 원격 텍스트 입력(RTI) 브리지 활성화

### 5.2 리모컨 버튼 (`_hidC`)
버튼 누름(`_hBtS = 1`)과 뗌(`_hBtS = 2`) 두 패킷을 전송합니다. (길게 누르기는 누름과 뗌 사이에 `750~950ms` 지연)
* 주요 `_hidC` 코드: `Up(1)`, `Down(2)`, `Left(3)`, `Right(4)`, `Menu(5)`, `Select(6)`, `Home(7)`, `VolumeUp(8)`, `VolumeDown(9)`, `Siri(10)`, `Sleep(12)`, `Wake(13)`, `PlayPause(14)`, `ChannelIncrement(15)`, `ChannelDecrement(16)`

### 5.3 연속 트랙패드 (`_hidT`)
`_t = 1` 이벤트 프레임으로 약 20ms(50Hz) 간격으로 정규화 좌표를 스트리밍합니다.
```json
{
  "_i": "_hidT",
  "_t": 1,
  "_x": 1024,
  "_c": {
    "_cx": 512,
    "_cy": 480,
    "_ns": 713243707438041,
    "_tFg": 1,
    "_tPh": 3
  }
}
```
* `_tPh`: `1`(터치 시작), `3`(드래그 이동), `4`(터치 종료)

### 5.4 설치된 앱 조회 및 앱 바로가기 실행
* **조회 (`FetchLaunchableApplicationsEvent`):** `_c: {}` 요청 시 응답 `_c`에 `{"com.netflix.Netflix": "Netflix", ...}` 형태의 번들 ID-이름 맵이 반환됩니다.
* **실행 (`_launchApp`):** `_c: {"_bundleID": "<선택한 번들 ID>"}` 요청 시 Apple TV가 즉시 해당 앱으로 화면을 전환합니다.

---

## 6. 향후 확장 포인트

1. **원격 키보드 텍스트 입력 (RTI):**
   * 현재 `_tiStart` 구독이 이미 활성화되어 있으므로, Apple TV가 검색창 포커스 시 보내오는 `_tiD` (`NSKeyedArchiver` binary plist) 이벤트에서 `sessionUUID`를 파싱해 `RTITextOperations` 페이로드를 전송하면 스마트폰 키보드 타이핑 기능을 추가할 수 있습니다.
2. **Android 홈 화면 위젯 / 빠른 설정 타일(Quick Settings Tile):**
   * `GlanceAppWidget` 또는 `TileService`에서 `CredentialStore.loadLastDevice()`와 `CompanionClient`를 호출하면 앱을 열지 않고도 알림창이나 홈 화면에서 바로 B tv / 리모컨을 띄울 수 있습니다.
