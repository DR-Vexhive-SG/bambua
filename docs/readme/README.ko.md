<h1 align="center">Bambua</h1>

<p align="center"><b>내 돈, 명확하고 정돈되게.</b><br>
Android용 개인 가계 앱입니다. 사용하기 간단하고 기능이 갖춰져 있으며 오픈 소스입니다. 오프라인으로 동작합니다.
Bambua는 Hanry Franco(H3yK0)의 오픈소스 가계부 앱을 포크해 시작했고,
이후 Bambua 브랜드로 이름을 바꾸고 다시 다듬어 확장했습니다.</p>

<p align="center">
  <a href="../../README.md">English</a> ·
  <a href="README.pt-BR.md">Português</a> ·
  <a href="README.es.md">Español</a> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.it.md">Italiano</a> ·
  <a href="README.ja.md">日本語</a> ·
  <b>한국어</b> ·
  <a href="README.zh-CN.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

<p align="center">
  <img src="../../fastlane/metadata/android/ko-KR/images/phoneScreenshots/1.png" width="19%" alt="홈">
  <img src="../../fastlane/metadata/android/ko-KR/images/phoneScreenshots/2.png" width="19%" alt="빠른 기록">
  <img src="../../fastlane/metadata/android/ko-KR/images/phoneScreenshots/6.png" width="19%" alt="Saldito">
</p>

> 출처: Hanry Franco(H3yK0)의 프로젝트를 기반으로 하며 AGPL-3.0으로 라이선스됩니다. [NOTICE](../../NOTICE)를 참고하세요.
> 이 번역은 AI의 도움을 받아 작성했습니다. 한국어 표현이 어색한 부분이 있으면 [issue를 열어 주세요](https://github.com/DR-Vexhive-SG/bambua/issues).

## 할 수 있는 일

- **입력하거나 말해서 기록하세요.** "점심 12.50 체크카드" 또는 "TV 500 신용카드 10개월 할부"처럼 입력하거나 말하면 Bambua가 금액, 카테고리, 계좌, 날짜, 할부 개월 수를 이해합니다. 확인하고 저장하면 됩니다.
- **월말 예측.** 지금 속도라면 월말에 얼마가 남을지, 하루에 얼마를 쓸 수 있는지 볼 수 있습니다.
- **계좌와 이체.** 현금, 은행, 지갑을 한곳에 모으고 계좌 간 이체를 할 수 있습니다(v0.1의 "caja").
- **CSV 내보내기**는 고정된 형식을 사용합니다(Coach 시스템과의 연결 인터페이스): `Fecha;Tipo;Descripción;Categoría;Cuenta;Destino;Tarjeta;Cuota;Importe;Nota;Deuda`.
- **은행 거래내역 가져오기.** OFX, CSV, 스프레드시트(XLSX), PDF를 지원하며, 무엇이든 들어가기 전에 목록을 검토합니다.
- **첫 실행 시 동의** (콜롬비아의 개인정보보호법인 법률 1581, habeas data): 온보딩에서 휴대폰에 남는 것과 Saldito를 켰을 때 전송되는 것을 설명하고 명시적으로 동의를 요청하며, "콜롬비아식 어투" 전환 스위치가 있습니다(기본값은 친근하고 중립적인 어투).
- **Saldito, 내 돈 도우미(선택).** 자기 말로 물어보면 변경 사항을 제안합니다. 화면에서 확인하기 전까지는 아무것도 기록되지 않으며, 화면에서 각 변경이 어느 계좌, 카테고리, 거래에 영향을 주는지 볼 수 있습니다. 켜기 전까지는 꺼져 있습니다. 무료 요금제: 하루 2건 제안. Saldito Pro: 하루 10건, Google Play 구독으로 제공됩니다.
- **신용카드, 부채, 계획, 예산, 목표, 투자**는 모두 원래 기반에서 계승한 기능입니다.
- **10개 언어와 원하는 통화.** 영어, 포르투갈어, 스페인어, 프랑스어, 독일어, 이탈리아어, 일본어, 한국어, 중국어, 힌디어.
- **Material You**, 라이트/다크 테마, 부드러운 애니메이션.

## 개인정보

- 금융 데이터는 휴대폰에만 남습니다. **인터넷을 사용하는 유일한 부분은 Saldito이며, 켰을 때만 사용합니다.**
- **Saldito가 보내는 것:** 입력한 내용과 금융 상태의 집계 요약(상태, 커버리지 개월 수, 주간 잔액과 수입, 연속 일수), 카테고리와 목표의 이름, 각 계좌의 유형입니다. 계좌명이나 카드명, 거래 내역, 메모는 절대 보내지 않습니다. Bambua 서버는 이를 AI 모델 제공업체로 처리하고 아무것도 저장하지 않습니다. 30일 동안 사용 횟수 집계만 남습니다.
- 가입 없음, 광고 없음, 추적 없음, 분석 도구 없음. Pro 구독에 쓰이는 Google Play Billing 라이브러리는, 사용 현황을 Google에 보고하는 사용 로그를 빼고 빌드합니다.
- 지문, 얼굴 또는 휴대폰의 화면 잠금으로 잠글 수 있습니다.
- **자동 백업**: 휴대폰의 폴더 또는 클라우드에 매일, 매주 또는 매월.
- 음성 입력은 기기에 설치된 음성 인식을 사용하며, 화면에서 동의한 뒤에만 작동합니다. 입력은 항상 됩니다.
- Bambua는 습관을 정리·분석하고 권고합니다. **신용을 제공하지 않으며 회계사나 재무 상담사를 대체하지 않습니다.**

## 소스에서 빌드하기

요구 사항: JDK 21과 Android SDK(플랫폼 36).

```bash
./gradlew assembleDebug      # 디버그 APK
./gradlew assembleRelease    # 릴리스 APK(키스토어가 없으면 서명되지 않음)
./gradlew cleanTestDebugUnitTest testDebugUnitTest --no-build-cache   # 자동 테스트, 실제로 실행됨
```

(`testDebugUnitTest`만 실행하면 아무것도 실행하지 않고 "up-to-date"나 "from cache"로 응답하는 경우가 많습니다.)

패키지: `com.bambua.app`. 라이선스: [AGPL-3.0](../../LICENSE). Bambua의 소스 코드는 AGPL-3.0에 따라 공개 상태로 유지되어야 합니다. 자체 키로 서명하려면 `keystore/keystore.properties` 파일에 `storeFile`, `storePassword`, `keyAlias`, `keyPassword`를 입력하세요(절대 공개하지 마세요).

### 코드 구성

| 폴더 | 내용 |
|---|---|
| `domain/` | Android 없이 동작하는 규칙: 잔액, 예측, 돈의 흐름, 문구 해석기, Coach CSV 내보내기(`CoachCsv.kt`) |
| `importer/` | 거래내역 읽기(OFX, CSV, XLSX, PDF) |
| `data/` | 데이터베이스(Room), 설정, 백업, 기본 카테고리, Saldito 클라이언트 |
| `ui/` | Jetpack Compose와 Material 3 화면(온보딩 동의, Saldito와 확인 시트) |
| `notify/` | 알림(WorkManager) |

원본 프로젝트의 문서(PRD, 시각 가이드, 거래내역 가져오기)는 [docs/](../)에 있으며 포르투갈어로 작성되었습니다.

Saldito의 AI 엔진은 이 저장소에 없습니다. 앱은 Bambua 서버하고만 통신하며, 모델 제공업체의 키는 서버가 보관합니다. 프롬프트와 서버는 운영자의 독점 구성 요소입니다.

## 라이선스

Copyright © 2026 Hanry Franco(원본 코드). 수정 © 2026 Bambua 운영자.

이 프로그램은 자유 소프트웨어입니다. Free Software Foundation이 발표한 [GNU Affero General Public License](../../LICENSE)의 버전 3 또는 (선택에 따라) 그 이후 버전의 조건에 따라 재배포하고 수정할 수 있습니다. 유용하게 쓰이기를 바라며 배포되지만 **어떠한 보증도 없습니다**.

### 서드파티 구성 요소

이 저장소의 소스 코드는 AGPL-3.0입니다. Google Play에 게시되는 APK에는 **Google Play Billing Library**(© Google LLC, 독점 라이선스인 Android Software Development Kit License 적용)도 함께 링크됩니다. 선택 사양인 Saldito Pro 구독에만 사용됩니다. Bambua 코드의 일부가 아니며 이 저장소에 포함되어 있지 않습니다. 빌드 시 Gradle이 내려받습니다. API 사용 현황을 Google에 보고하는 사용 로그는 빌드에서 제외했습니다. 자세한 내용은 [NOTICE](../../NOTICE)를 참고하세요.
