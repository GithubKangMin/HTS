# Test Scenarios

1. Token issue/revoke 정상 동작
2. Buy/Sell 주문 후 fills 반영
3. Modify/Cancel 요청 및 이벤트 반영
4. Risk policy에서 killSwitch=true 후 주문 차단
5. Condition subscribe/unsubscribe 이벤트 수신
6. WebSocket market/order/system 메시지 수신
7. Layout 저장 API 동작
8. `MANUAL` 모드 토큰 발급 기존 동작 유지
9. `KEYCHAIN` 모드에서 키체인 저장값으로 토큰 발급 성공
10. 키체인 미저장 상태에서 `KEYCHAIN` 발급 시 `1511` 반환
11. 로그인 패널 파일 불러오기(`appkey.txt`, `appsecret.txt`)로 입력칸 자동 채움
12. 키체인 저장/삭제/상태조회 버튼 동작
