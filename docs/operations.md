# Operations Guide

## Safety Defaults
- `requireConfirm=true`
- `killSwitch=false`
- `maxDailyLossPct=1.5`
- `maxPositionPct=10`

## Credential Handling (macOS)
- 키 저장소는 macOS Keychain만 사용
- 키 평문은 DB/브라우저 로컬스토리지/sessionStorage에 저장 금지
- 키체인 서비스명
  - `com.stockhts.kis.real.appkey`
  - `com.stockhts.kis.real.secretkey`
- 키체인 미저장 상태에서 `mode=KEYCHAIN` 호출 시 `1511` 반환
- 키체인 접근 실패 시 `8103` 반환

## Failure Handling
- `1700`: 요청 제한/리스크 한도 초과 -> 백오프, 사용자 경고
- `8005`: 토큰 오류 -> 토큰 재발급 유도
- WS disconnect -> 자동 재연결 및 상태 동기화

## Alerts
- APP: DB 저장
- Telegram/Discord: 환경변수로 활성화 시 전송
