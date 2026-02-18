# koreaInvestHTS

Mac에서 실행하는 웹 기반 HTS 프로토타입입니다.
기본 UI에서 `국내주식 / 해외주식 / 장내채권` 자산군 탭 전환이 가능합니다.

## Stack
- Frontend: React + TypeScript + Vite + Lightweight Charts
- Backend: Spring Boot + Gradle Kotlin DSL + Flyway + PostgreSQL
- Infra: Docker Compose (PostgreSQL, Redis, Backend, Frontend)

## Local Run (without Docker)
1. PostgreSQL 준비 (DB: `koreainvesthts`, USER/PW: `koreainvesthts`)
2. Backend
```bash
cd /Users/kmg/Project/koreaInvestHTS/backend
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
export PATH=$JAVA_HOME/bin:$PATH
./gradlew bootRun
```
3. Frontend
```bash
cd /Users/kmg/Project/koreaInvestHTS/frontend
npm install
npm run dev
```

## Docker Run
```bash
cd /Users/kmg/Project/koreaInvestHTS/infra
cp .env.example .env
docker compose up --build
```

### 필수 환경변수(실거래/조회)
- `KIS_TRADING_ACCOUNT_NO`: 계좌번호 앞 8자리
- `KIS_TRADING_ACCOUNT_PRODUCT_CODE`: 계좌상품코드(기본 `01`)
- `KIS_TRADING_OVERSEAS_BALANCE_TARGETS`: 해외 잔고 조회 대상 (`거래소:통화` CSV)
  - 기본값: `NASD:USD,SEHK:HKD,SHAA:CNY,SZAA:CNY,TKSE:JPY,HASE:VND,VNSE:VND`
- `KIS_TRADING_HTS_ID`: 조건검색 목록/결과 조회에 필요한 HTS ID (KIS Developers 고객 ID)

### 선택 환경변수(실시간 폴링 간격)
- `KIS_REALTIME_MARKET_POLL_MS` (기본 `1200`)
- `KIS_REALTIME_ORDER_POLL_MS` (기본 `1800`)
- `KIS_REALTIME_CONDITION_POLL_MS` (기본 `3500`)

## Quick Launch (macOS)
- 더블클릭 실행: `/Users/kmg/Project/koreaInvestHTS/Run_koreaInvestHTS.command`
- PostgreSQL 미설치 환경에서는 자동으로 H2 임베디드 모드로 실행됩니다.

## Important Endpoints
- Session: `/api/session/token/issue`, `/api/session/token/revoke`
- Credentials: `/api/credentials/kis/status`, `/api/credentials/kis/save`, `/api/credentials/kis`
- Account: `/api/account/summary`, `/api/account/positions`
- Chart: `/api/chart/candles?symbol=005930&exchange=KRX&interval=1m&limit=240`
- Symbols: `/api/symbols/search?query=삼성&assetClass=DOMESTIC_STOCK&limit=50`
- Order: `/api/order/buy`, `/api/order/sell`, `/api/order/modify`, `/api/order/cancel`, `/api/order/open`, `/api/order/fills`
- Market: `/api/market/subscribe`, `/api/market/unsubscribe`, `/api/market/subscriptions`
- Condition: `/api/condition/list`, `/api/condition/subscribe`, `/api/condition/unsubscribe`
- Risk: `/api/risk/policy`
- Alerts: `/api/alerts`
- Layout: `/api/layout`
- WebSocket: `/ws/market`, `/ws/order`, `/ws/condition`, `/ws/system`

## Note
현재 백엔드는 한국투자 REST 실연동(토큰 발급/폐기, 국내·해외·채권 주문/정정/취소, 계좌/체결 조회)을 사용합니다.
실시간 화면은 KIS REST 현재가/주문/조건검색 폴링 동기화 결과를 `/ws/*` 채널로 푸시합니다.
모의투자 미지원 API(특히 장내채권, 일부 해외 조회)는 정책상 제한됩니다.

차트 패널은 `캔들/선` 전환과 `1분/5분/15분/일/주/월` 주기를 지원합니다.
장내채권은 API 제약으로 `일/주/월` 주기만 제공합니다.

## 종목 검색 (국내/해외/채권)
- 관심종목 패널의 검색창에서 `종목코드/종목명`으로 통합 검색 가능
- 검색 데이터 소스: `/Users/kmg/Project/koreaInvestHTS/apiInfo` 내 마스터 파일
- 경로 변경 시 환경변수 `KIS_SYMBOL_MASTER_DIR`로 지정 가능

## 키체인 기반 로그인/토큰 발급
- 입력 방식: `직접 입력`, `파일 불러오기`, `키체인 사용`
- 파일 불러오기: `appkey.txt`, `appsecret.txt`를 브라우저 파일 선택으로 읽어 폼에 채움
- 파일 경로 문자열 입력 방식은 지원하지 않음
- 키 저장 위치: macOS Keychain만 사용 (DB/브라우저 저장소 평문 저장 금지)

### 권장 흐름
1. 처음 1회 `직접 입력` 또는 `파일 불러오기`로 키를 넣는다.
2. `키체인에 저장` 버튼으로 macOS 키체인에 저장한다.
3. 이후에는 `키체인 사용` 탭에서 `토큰 발급`으로 재입력 없이 로그인한다.

### 토큰 발급 모드
- `MANUAL`: 요청 본문에 `appKey/secretKey`를 포함해서 발급
- `KEYCHAIN`: 서버가 키체인에 저장된 키를 읽어서 발급

## App Key / Secret 재발급 안내
- 한국투자 KIS Developers 포털의 App Key/App Secret 재발급 정책을 확인하고 분실 전 키체인 저장을 권장
- 분실 시 KIS Developers 사이트에서 기존 키 폐기 후 재발급 절차를 진행
- 재발급 후에는 본 앱에서 다시 `키체인에 저장` 수행
