<p align="center">
  <img src="docs/assets/banner.png" alt="전파 감독 — AI 안경·몰래카메라, 폰 한 대로 찾는 시험장 감독관 앱" width="100%">
</p>

<p align="center">
  <a href="https://github.com/chanhodoogaza/Exam_AI_Detection/releases/latest"><img alt="Release" src="https://img.shields.io/github/v/release/chanhodoogaza/Exam_AI_Detection?color=D97757&label=release"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-4F8A5B">
  <img alt="No INTERNET permission" src="https://img.shields.io/badge/INTERNET%20%EA%B6%8C%ED%95%9C-%EC%97%86%EC%9D%8C-3D3935">
  <a href="LICENSE"><img alt="GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-B95A3A"></a>
</p>

<p align="center">
  <b><a href="https://chanhodoogaza.github.io/Exam_AI_Detection/">📥 다운로드 페이지</a></b>
  &nbsp;·&nbsp;
  <a href="https://github.com/chanhodoogaza/Exam_AI_Detection/releases/latest/download/exam-ai-detection.apk">APK 바로 받기</a>
  &nbsp;·&nbsp;
  <a href="README.en.md">English</a>
</p>

---

**전파 감독**은 시험장 감독관이 **스마트폰 한 대로** 교실 안의 숨은 무선 기기를 찾도록 돕는 안드로이드 앱입니다.
학생들의 휴대폰을 걷은 뒤, 빈 교실에서 잡아 둔 **기준선**에 없던 신호가 나타나면 알려 주고, 신호 세기를 따라 **어느 자리에서 나오는지** 좁혀 갑니다.

- **폰 한 대, 0원** — 추가 장비, 루팅, 서버, 유료 서비스가 필요 없습니다.
- **수신 전용** — 전파를 내보내거나 방해·차단하지 않습니다.
- **인터넷 권한 없음** — 앱이 어떤 데이터도 밖으로 보낼 수 없습니다.
- **특정 제품이 아니라 전파 자체를 봅니다** — AI 안경뿐 아니라 숨긴 폰, 핫스팟, 와이파이 카메라, 스마트워치까지.

## 제작 이유

AI 안경은 촬영할 때 표시등이 켜지지만, 스티커 한 장으로 가려진다는 보도가 나왔습니다. 단춧구멍만 한 카메라는 눈으로 찾기 더 어렵습니다.
하지만 이런 기기가 **실시간으로 무언가를 주고받으려면 대부분 전파를 냅니다.** 감독관 손에는 이미 그 전파를 들을 수 있는 폰이 있습니다.

## 화면

<p align="center">
  <img src="docs/assets/screens.png" alt="감시·신호·기록 화면" width="100%">
</p>

<sub>스크린샷의 와이파이 이름과 기기 ID는 개인정보 보호를 위해 가렸습니다.</sub>

## 동작 원리

```mermaid
flowchart LR
    A["빈 교실<br/>기준선 60초"] --> B["시험 중<br/>BLE · Wi-Fi · BT 수신"]
    B --> C{"기준선에<br/>없던 신호?"}
    C -- 아니오 --> B
    C -- 예 --> D["규칙 점수<br/>R1~R5"]
    D -->|"40점 이상"| E["주의"]
    D -->|"70점 이상"| F["경고 + 진동"]
    E & F --> G["찾기<br/>세기 따라 걷기 · 좌석표"]
```

1. **기준선** — 학생이 들어오기 전 빈 교실에서 들리는 신호(공유기, 옆 교실 기기 등)를 기억합니다. 무작위로 바뀌는 MAC 주소는 광고 내용의 지문으로 묶습니다.
2. **감시** — 시험 중 블루투스 LE를 계속 듣고, 와이파이는 10초마다, 블루투스 클래식은 60초마다 검색합니다.
3. **판정** — 새로 나타난 신호를 아래 규칙으로 점수 매깁니다. 교실 밖일 수 있는 약한 신호는 점수를 절반으로 낮춥니다.
4. **찾기** — 의심 신호를 누르고 걸으면, 신호가 강해질수록 게이지가 차고 소리가 빨라집니다.

| 규칙 | 내용 | 점수 |
| --- | --- | --- |
| R1 | 폰 계열 신호(아이폰 근처 알림, 핫스팟, 갤럭시 등) | +60 |
| R2 | 새 핫스팟 · Wi-Fi Direct · 숨긴 와이파이 · 카메라형 이름 | +60 |
| R2′ | 무작위 주소를 쓰지만 핫스팟인지 불확실한 새 와이파이 | +40 |
| R3 | 기준선에 있던 폰 계열 신호가 10 dB 이상 강해짐(누군가 가지고 들어옴) | +55 |
| R4 | 강한 신호가 15초 넘게 유지됨 | +35 |
| R5 | 새 블루투스 클래식 기기 | +40 |
| 보조 | 안경 제조사(Meta·Luxottica·Snap·Vuzix·Even Realities)와 Meta 서비스 UUID +40 · 마이크/오디오 +20 | |

**핫스팟 오분류 줄이기** — 공유기도 게스트·메시용 망에 무작위처럼 보이는 주소를 씁니다. 같은 검색 결과에 그 주소와 가운데 바이트가 같은 공유기가 있거나, 같은 이름을 쓰는 공유기가 있으면 핫스팟이 아니라 공유기로 봅니다. 프린터의 `DIRECT-` 망도 따로 구분합니다. 이름도 단서도 없이 주소만 무작위인 망은 "핫스팟 가능성"으로 낮춰 표시합니다.

**AI 안경 후보** — 신호 탭의 필터입니다. 안경 제조사로 확인된 신호(확실도 높음), 기준선 뒤에 새로 나타난 웨어러블·오디오 기기(중간), 이름도 종류도 모르는 새 블루투스 기기(낮음)를 모아 보여 줍니다. 연결된 안경은 제조사 이름을 숨기는 경우가 많아서 범위를 넓게 잡았습니다.

**감시 멈춤 경고** — 블루투스나 위치가 꺼지면 앱은 아무것도 듣지 못하는데, 화면은 "정상"처럼 보일 수 있습니다. 이때는 상태 원이 빨간 **"감시 멈춤"** 으로 바뀌고, 기준선이 있으면 진동하며 기록에도 남깁니다.

## 잡는 것과 못 잡는 것

솔직하게 적습니다. 일반 스마트폰은 **"누구나 들으라고 내보내는 신호"**(블루투스 광고, 와이파이 비콘)만 들을 수 있고, **이미 연결된 기기끼리의 통신이나 LTE·5G는 들을 수 없습니다.**

| ✅ 잘 잡습니다 | ❌ 원리상 어렵습니다 |
| --- | --- |
| **숨긴 아이폰** — 블루투스가 켜져 있으면 광고를 계속 내보냅니다. | **SD카드에만 녹화하는 카메라** — 전파가 전혀 없습니다. 렌즈 점검(손전등 반사)은 보조 수단입니다. |
| **와이파이로 영상을 보내는 단춧구멍 카메라·핫스팟** — 와이파이를 만든 쪽은 1초에 약 10번 이름을 방송합니다. | **블루투스로 연결된 채 조용한 안드로이드 폰 + AI 안경** — 연결 구간도, LTE 구간도 보이지 않습니다. |
| **짝이 되는 폰 없이 켜진 AI 안경** — 다시 연결하려고 광고를 내보내는 경우가 많습니다. *(실측 데이터 모으는 중)* | **LTE·5G 통화와 데이터** — 다른 단말의 송신은 일반 폰 칩이 듣지 못합니다. |

### 와이파이에 접속한 휴대폰은 보이지 않습니다

와이파이 검색으로 보이는 것은 **망을 만든 쪽**(공유기, 핫스팟, 카메라)입니다. 교실이나 학교 와이파이에 **접속만 한** 휴대폰·태블릿은 이름을 방송하지 않아서 와이파이 목록에 나타나지 않습니다. 그런 기기는 블루투스가 켜져 있을 때만 블루투스 신호로 보입니다.

그래서 시험 중에는 다음을 권합니다.

- **교실·학교 와이파이를 끄거나 시험 시간에 접속을 막아 주세요.** 접속할 망이 없으면 폰은 LTE를 쓰거나 핫스팟을 만들어야 하고, 핫스팟은 이 앱에 보입니다.
- 끌 수 없다면, 와이파이 목록에 아무것도 없다고 "폰이 없다"고 판단하지 마세요.

> 이 앱은 감독관의 판단을 돕는 **보조 도구**입니다. 신호만으로 부정행위를 단정하지 말고, 반드시 눈으로 확인하세요.

실제 기기로 시험한 결과를 [탐지 결과 제보](https://github.com/chanhodoogaza/Exam_AI_Detection/issues/new?template=detection_report.yml)로 보내 주시면 위 표를 실측 데이터로 채워 가겠습니다.

## 설치

**[다운로드 페이지](https://chanhodoogaza.github.io/Exam_AI_Detection/)** 에서 APK를 받아 설치하세요. Android 8.0 이상에서 동작합니다.

- Play 스토어에 등록되지 않은 앱이라 **"Play 프로텍트에서 차단됨"** 이 뜰 수 있습니다. Play 스토어 → 프로필 → Play 프로텍트 → 톱니바퀴 → "Play 프로텍트로 앱 검사"를 잠시 끄고 설치한 뒤 **바로 다시 켜 주세요.**
- 개발자 옵션의 **"Wi-Fi 검색 제한"** 을 끄면 와이파이를 더 자주 확인할 수 있습니다.
- 받은 파일은 릴리스에 적힌 SHA-256 값으로 확인할 수 있습니다. 서명 인증서 SHA-256:
  `92e90262349d5936ea428a2f725baafd9c599b2345e83507c2383d5a011ab452`

## 권한과 개인정보

| 권한 | 쓰는 곳 |
| --- | --- |
| 근처 기기(블루투스 스캔·연결) | 블루투스 LE 광고와 클래식 기기 이름 수신 |
| 위치 | 안드로이드가 와이파이·블루투스 스캔에 요구함. 위치를 저장하거나 보내지 않음 |
| Wi-Fi 상태 · 근처 Wi-Fi 기기 | 주변 와이파이 목록 검색 |
| 진동 | 경고 알림 |
| ~~인터넷~~ | **요청하지 않음** |

- 통신 **내용**은 읽지 않습니다. 화면과 보고서의 기기 주소는 해시(앞 10자리)로만 표시합니다.
- 사건 기록은 메모리에만 있고 앱을 끄면 사라집니다. 보고서는 감독관이 **공유** 버튼을 누를 때만 밖으로 나갑니다.
- 백업과 기기 간 이전을 막아 두었습니다(`allowBackup=false`, 데이터 추출 규칙 전부 제외).

### 법적 고려 (대한민국)

- **전파법** — 수신만 합니다. 재밍, 연결 끊기(deauth) 같은 송신 기능은 넣지 않으며 그런 기여도 받지 않습니다.
- **통신비밀보호법** — 통신 내용을 저장하거나 해석하지 않고, 공개 방송되는 광고·비콘의 존재와 세기만 봅니다.
- **개인정보 보호법** — 기기 식별자는 해시로 바꾸고, 기록은 휘발성으로 둡니다.

## 소스에서 빌드

JDK 17과 Android SDK(platform 35, build-tools 35)가 필요합니다.

```bash
git clone https://github.com/chanhodoogaza/Exam_AI_Detection.git
cd Exam_AI_Detection
./gradlew :app:assembleDebug
```

- 의존성은 `gradle/verification-metadata.xml`의 SHA-256으로 검증하고, Gradle 배포판도 체크섬으로 고정했습니다.
- 릴리스 서명은 저장소 밖의 `keystore.properties`(storeFile, storePassword, keyAlias, keyPassword)에서 읽습니다. 이 파일이 없으면 서명 없이 빌드됩니다.

### 코드 구조

| 파일 | 역할 |
| --- | --- |
| [`ScanEngine.kt`](app/src/main/java/kr/examguard/radio/ScanEngine.kt) | BLE 연속 스캔(10분마다 재시작, 실패 시 재시도), Wi-Fi 스캔과 제한 감지, 블루투스 클래식 검색 |
| [`Classifier.kt`](app/src/main/java/kr/examguard/radio/Classifier.kt) | 제조사 ID · 애플 Continuity 종류 · 서비스 UUID · SSID 패턴으로 신호 분류, MAC 무작위화 지문 |
| [`AppController.kt`](app/src/main/java/kr/examguard/radio/AppController.kt) | 기준선, R1~R5 판정, 사건 기록, 찾기(소리·좌석표), 보고서 |
| [`Screens.kt`](app/src/main/java/kr/examguard/radio/Screens.kt) | 감시 · 신호 · 기록 · 준비 · 찾기 · 렌즈 점검 화면 |

## 로드맵

- [x] 핫스팟 오분류 줄이기 · AI 안경 후보 필터 · 감시 멈춤 경고 (v0.2.0)
- [ ] 실제 기기(AI 안경, 스마트워치, 이어폰, 카메라) 탐지율 실측표
- [ ] 연결 중에도 광고하는 기기 목록과 지문 데이터 확장
- [ ] 영어 UI
- [ ] 교실 크기에 맞춘 좌석표 설정
- [ ] 보고서 PDF 내보내기

## 기여

버그 제보, 실측 결과 제보, 코드 기여 모두 환영합니다. [CONTRIBUTING.md](CONTRIBUTING.md)를 먼저 읽어 주세요.
보안 문제는 공개 이슈 대신 [SECURITY.md](SECURITY.md)의 방법으로 알려 주세요.

## 감사의 말

이 앱은 아래 오픈소스의 **데이터와 아이디어**를 바탕으로 새로 작성했습니다. 가져다 쓰기 전에 각 저장소를 보안 점검했고, 결과는 [docs/security-audit.md](docs/security-audit.md)에 있습니다.

| 프로젝트 | 가져온 것 |
| --- | --- |
| [CIS-C0/RFSentinel](https://github.com/CIS-C0/RFSentinel) (GPL-3.0) | 블루투스 SIG 제조사 · UUID · OUI 표 |
| [furiousMAC/continuity](https://github.com/furiousMAC/continuity) | 애플 Continuity 메시지 종류 문서 |
| [seemoo-lab/AirGuard](https://github.com/seemoo-lab/AirGuard) | 애플 · 삼성 광고 구분 방식 |
| [MaxwellDPS/Flock-You-Android](https://github.com/MaxwellDPS/Flock-You-Android) | 기준선 기반 탐지 개념 |
| [VREMSoftwareDevelopment/WiFiAnalyzer](https://github.com/VREMSoftwareDevelopment/WiFiAnalyzer) | 와이파이 스캔 처리 방식 |
| [wiglenet/wigle-wifi-wardriving](https://github.com/wiglenet/wigle-wifi-wardriving) | 블루투스 클래식 검색 방식 |
| [yjeanrenaud/yj_nearbyglasses](https://github.com/yjeanrenaud/yj_nearbyglasses) | 스마트 안경을 제조사 ID로 찾는 아이디어 |
| [frizensami/lapd](https://github.com/frizensami/lapd) | 렌즈 반사 탐지 아이디어 |

## 라이선스

[GPL-3.0](LICENSE). 제조사 표가 GPL-3.0 프로젝트(RFSentinel)에서 왔기 때문에 같은 라이선스를 따릅니다.
