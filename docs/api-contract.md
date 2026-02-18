# API Contract (Internal)

## Session
- `POST /api/session/token/issue`
  - `mode=MANUAL`: `{ mode, appKey, secretKey, mockInvestment }`
  - `mode=KEYCHAIN`: `{ mode, mockInvestment }`
- `POST /api/session/token/revoke`

## Credentials
- `GET /api/credentials/kis/status`
  - response: `{ configured: boolean, source: "KEYCHAIN" | "NONE" }`
- `POST /api/credentials/kis/save`
  - request: `{ appKey: string, secretKey: string, environment: "REAL" }`
- `DELETE /api/credentials/kis`

## Account
- `GET /api/account/summary`
- `GET /api/account/positions`

## Chart
- `GET /api/chart/candles`
  - query: `symbol`, `exchange`, `interval(1m|5m|15m|1d|1w|1mo)`, `limit(10~500)`

## Order
- `POST /api/order/buy`
- `POST /api/order/sell`
- `POST /api/order/modify`
- `POST /api/order/cancel`
- `GET /api/order/open`
- `GET /api/order/fills`

## Condition
- `GET /api/condition/list`
- `POST /api/condition/subscribe`
- `POST /api/condition/unsubscribe`

## Risk
- `GET /api/risk/policy`
- `PUT /api/risk/policy`

## Alerts
- `GET /api/alerts`

## Layout
- `PUT /api/layout`

## WebSocket
- `/ws/market`
- `/ws/order`
- `/ws/condition`
- `/ws/system`
