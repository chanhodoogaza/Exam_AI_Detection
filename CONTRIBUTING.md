# 기여 안내

전파 감독에 관심 가져 주셔서 고맙습니다. 가장 도움이 되는 기여는 **실제 기기로 시험한 결과**입니다.

## 실측 결과 제보

[탐지 결과 제보](https://github.com/chanhodoogaza/Exam_AI_Detection/issues/new?template=detection_report.yml) 양식을 써 주세요.

1. 시험할 기기를 끈 상태에서 [준비] 탭 → 기준선 60초
2. 기기를 켜고 [감시] 탭에서 잡히는지, 몇 초 걸리는지 확인
3. 1m · 3m · 6m에서 세기(dBm) 기록

**와이파이 이름, MAC 주소, 사람 이름은 꼭 가려 주세요.**

## 코드 기여

```bash
./gradlew :app:assembleDebug :app:lintDebug
```

- Kotlin + Jetpack Compose, 화면 문구는 한국어가 기본입니다.
- 새 의존성을 추가하면 검증 메타데이터를 갱신해 주세요:
  `./gradlew --write-verification-metadata sha256 :app:assembleDebug`
- PR 하나에는 한 가지 변경만 담아 주세요.

## 받지 않는 기여

이 앱의 신뢰는 아래 원칙에서 나옵니다. 이를 깨는 변경은 받지 않습니다.

- **INTERNET 권한 추가**, 원격 전송·분석·광고 SDK
- **송신 기능** — 재밍, 연결 끊기(deauth), 다른 기기에 접속하는 기능
- 통신 **내용**을 저장하거나 해석하는 기능
- 기기 식별자를 원래 값 그대로 저장하거나 내보내는 기능
