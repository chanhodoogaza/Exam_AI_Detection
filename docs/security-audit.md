# 오픈소스 보안 점검 결과

점검일: 2026-12-13 · 대상: 기획안에 나온 오픈소스 9개(각 저장소의 최신 커밋을 얕은 클론으로 받음)

## 결론

치명적인 문제(악성 코드, 커밋된 비밀키, 몰래 데이터를 보내는 추적 SDK)는 9개 중 어디에서도 발견되지 않았다. 다만 그대로 가져다 쓰기에는 부적합한 점이 몇 가지 있다. 그래서 앱은 이 오픈소스의 코드를 통째로 포함하지 않고, **데이터와 동작 원리만 가져와** 새로 작성했다.

- 앱에는 **인터넷 권한이 없다.**
- 외부 라이브러리는 Google의 AndroidX와 Jetpack Compose뿐이다.

## 점검 방법

| 항목 | 방법 |
| --- | --- |
| 알려진 취약점 | Gradle 의존성 231개를 추출해 OSV(osv.dev) 공개 취약점 DB에 조회 |
| 커밋된 실행 파일 | `.apk .so .dex .exe .dll .jar`가 저장소에 들어 있는지 검색 |
| 비밀키 | AWS·Google·GitHub·Slack·Stripe 키 형식, 개인키 헤더 검색 |
| 추적 SDK | Firebase, Crashlytics, Analytics, Sentry, 광고 SDK 등 검색 |
| 네트워크 | 소스에 하드코딩된 접속 주소 목록 |
| 위험 코드 | 셸 실행, 동적 코드 로딩, WebView JS 브리지, 인증서 검증 우회, 평문 통신 허용 |
| 권한 | AndroidManifest의 권한 목록 |

공개된 공급망 점검 도구 상당수가 npm·PyPI·Go만 지원해, 안드로이드(Gradle) 저장소인 이번 대상은 위 항목을 직접 점검했다.

## 저장소별 결과

| 저장소 | 결과 | 주요 내용 | 이번 앱에서 쓴 것 |
| --- | --- | --- | --- |
| [RFSentinel](https://github.com/CIS-C0/RFSentinel) | 주의 | 인터넷 권한, 앱 자체 업데이트 기능(SHA-256·서명 확인 있음), MQTT 연결에 "인증서 검증 끄기" 옵션(사용자가 켤 때만). 취약 의존성 없음 | 블루투스 SIG 제조사 ID 표(`bt_company.tsv`)만 사용 |
| [Flock-You-Android](https://github.com/MaxwellDPS/Flock-You-Android) | 주의 | 시스템 권한급 요청 다수(READ_PRIVILEGED_PHONE_STATE, MODIFY_PHONE_STATE 등, OEM 빌드용), 마이크 권한, 셸 실행 코드 1곳. Guava 32.1.3에 취약점 1건(GHSA-xxph-c9ww-hj94, 임시 디렉터리 권한) | 기준선 개념만 참고 |
| [AirGuard](https://github.com/seemoo-lab/AirGuard) | 양호 | 취약 의존성·위험 코드 없음. 연구용 설문 서버 접속 코드가 있음 | 애플·삼성 광고 구분 방식 참고 |
| [continuity](https://github.com/furiousMAC/continuity) | 주의 | 오래된 Wireshark 윈도우 설치 파일(.exe) 2개가 커밋돼 있음 | 문서(애플 메시지 종류 코드)만 참고, 실행 파일 미사용 |
| [WiFiAnalyzer](https://github.com/VREMSoftwareDevelopment/WiFiAnalyzer) | 양호 | 인터넷 권한 없음, 취약 의존성 없음 | Wi-Fi 스캔 처리 방식 참고 |
| [WiGLE](https://github.com/wiglenet/wigle-wifi-wardriving) | 주의 | jackson-databind 2.11.1에 알려진 취약점 다수(GHSA-57j2-w4cx-62h2 등), 빌드된 APK가 저장소에 커밋돼 있음 | 블루투스 클래식 검색 방식만 참고 |
| [LAPD](https://github.com/frizensami/lapd) | 주의 | 2022년 이후 업데이트 없음, 테스트용 junit 4.12 취약점 1건 | 이번 버전에서는 미사용(렌즈 점검은 손전등 방식) |
| [Nexmon](https://github.com/seemoo-lab/nexmon) | 제외 | 루팅 필요, 미리 빌드된 컴파일러·`.so`·RootTools.jar 포함 | 사용 안 함 |
| [yj_nearbyglasses](https://github.com/yjeanrenaud/yj_nearbyglasses) | 양호 | 인터넷 권한 없음, 위험 코드 없음 | 코드 미사용(AGPL), 안경 제조사 ID는 SIG 공개 표에서 확인 |

## 만든 앱에 적용한 원칙

1. **인터넷 권한 없음**: 수집한 신호는 폰 밖으로 나가지 않는다.
2. **수신 전용**: 블루투스·Wi-Fi 신호를 받기만 하고, 다른 기기에 연결하거나 신호를 보내지 않는다.
3. **기록은 메모리에만**: 앱을 끄면 사라진다. 보고서는 사용자가 공유 버튼을 누를 때만 나가고, 기기 주소는 해시로 바꾼다.
4. **의존성 최소화**: Google AndroidX와 Compose만 쓰고, 빌드 후 같은 방식으로 OSV 조회를 다시 한다.

## 만든 앱(전파 감독 0.1.1) 점검 결과

| 항목 | 결과 |
| --- | --- |
| 최종 APK의 권한 | 블루투스(스캔·연결), 위치, Wi-Fi 상태·스캔, 근처 Wi-Fi 기기, 진동. **INTERNET 없음** |
| 외부에 열린 구성요소 | 메인 화면 1개, AndroidX 성능 프로파일 수신기 1개(시스템 DUMP 권한이 있어야 호출 가능) |
| 포함 라이브러리 | 81개(AndroidX·Compose·Kotlin), OSV 조회 결과 **알려진 취약점 0건** |
| 빌드 공급망 | Gradle 배포판 SHA-256 고정, 의존성 339개 구성요소의 SHA-256을 `gradle/verification-metadata.xml`에 고정 |
| 정적 분석 | Android lint 오류 0건(경고: 라이브러리 새 버전 있음 3건) |
| 서명 | APK Signature Scheme v2 + v3, RSA 3072. 인증서 SHA-256 `92e90262349d5936ea428a2f725baafd9c599b2345e83507c2383d5a011ab452` |
| APK SHA-256 | `9429e7019c2ff48be60b8213094f379b7bfa4a33c174e2d3ea0e5695398565f9` |
