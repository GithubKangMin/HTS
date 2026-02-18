import type {
  AccountSummaryResponse,
  AlertItem,
  BaseResponse,
  ChartCandlesResponse,
  ChartInterval,
  CredentialSaveRequest,
  CredentialStatusResponse,
  ConditionListResponse,
  ExchangeType,
  FillSnapshot,
  MarketSubscriptionRequest,
  OrderSnapshot,
  OrderTicketRequest,
  PositionSnapshot,
  RiskPolicyResponse,
  SymbolSearchResponse,
  TokenIssueRequest,
  TokenIssueResponse,
} from '../types';

const API_BASE = import.meta.env.VITE_API_BASE ?? '';

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(`${API_BASE}${path}`, {
    headers: {
      'Content-Type': 'application/json',
      ...(init?.headers ?? {}),
    },
    ...init,
  });

  const data = await response.json();
  if (!response.ok) {
    throw new Error(data?.returnMsg ?? `Request failed: ${response.status}`);
  }
  return data as T;
}

export function issueToken(payload: TokenIssueRequest) {
  return request<TokenIssueResponse>('/api/session/token/issue', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function revokeToken(token: string) {
  return request<BaseResponse>('/api/session/token/revoke', {
    method: 'POST',
    body: JSON.stringify({ token }),
  });
}

export function getCredentialStatus() {
  return request<CredentialStatusResponse>('/api/credentials/kis/status');
}

export function saveCredential(payload: CredentialSaveRequest) {
  return request<BaseResponse>('/api/credentials/kis/save', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function deleteCredential() {
  return request<BaseResponse>('/api/credentials/kis', {
    method: 'DELETE',
  });
}

export function getSummary() {
  return request<AccountSummaryResponse>('/api/account/summary');
}

export function subscribeMarket(payload: MarketSubscriptionRequest) {
  return request<BaseResponse>('/api/market/subscribe', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function unsubscribeMarket(payload: MarketSubscriptionRequest) {
  return request<BaseResponse>('/api/market/unsubscribe', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}

export function getChartCandles(symbol: string, exchange: ExchangeType, interval: ChartInterval, limit = 200) {
  const params = new URLSearchParams({
    symbol,
    exchange,
    interval,
    limit: String(limit),
  });
  return request<ChartCandlesResponse>(`/api/chart/candles?${params.toString()}`);
}

export function searchSymbols(query: string, assetClass?: string, limit = 60) {
  const params = new URLSearchParams({
    query,
    limit: String(limit),
  });
  if (assetClass) {
    params.set('assetClass', assetClass);
  }
  return request<SymbolSearchResponse>(`/api/symbols/search?${params.toString()}`);
}

export function getPositions() {
  return request<PositionSnapshot[]>('/api/account/positions');
}

export function getOpenOrders() {
  return request<OrderSnapshot[]>('/api/order/open');
}

export function getFills() {
  return request<FillSnapshot[]>('/api/order/fills');
}

export function submitBuy(order: OrderTicketRequest) {
  return request<BaseResponse>('/api/order/buy', {
    method: 'POST',
    body: JSON.stringify(order),
  });
}

export function submitSell(order: OrderTicketRequest) {
  return request<BaseResponse>('/api/order/sell', {
    method: 'POST',
    body: JSON.stringify(order),
  });
}

export function cancelOrder(orderId: string, clientOrderId: string, cancelQty: number, confirmAccepted: boolean) {
  return request<BaseResponse>('/api/order/cancel', {
    method: 'POST',
    body: JSON.stringify({ orderId, clientOrderId, cancelQty, confirmAccepted }),
  });
}

export function modifyOrder(orderId: string, clientOrderId: string, qty: number, price: number, confirmAccepted: boolean) {
  return request<BaseResponse>('/api/order/modify', {
    method: 'POST',
    body: JSON.stringify({ orderId, clientOrderId, qty, price, confirmAccepted }),
  });
}

export function getConditions() {
  return request<ConditionListResponse>('/api/condition/list');
}

export function subscribeCondition(seq: string) {
  return request<BaseResponse>('/api/condition/subscribe', {
    method: 'POST',
    body: JSON.stringify({ seq }),
  });
}

export function unsubscribeCondition(seq: string) {
  return request<BaseResponse>('/api/condition/unsubscribe', {
    method: 'POST',
    body: JSON.stringify({ seq }),
  });
}

export function getRiskPolicy() {
  return request<RiskPolicyResponse>('/api/risk/policy');
}

export function updateRiskPolicy(policy: Omit<RiskPolicyResponse, 'returnCode' | 'returnMsg'>) {
  return request<RiskPolicyResponse>('/api/risk/policy', {
    method: 'PUT',
    body: JSON.stringify(policy),
  });
}

export function getAlerts() {
  return request<AlertItem[]>('/api/alerts');
}

export function saveLayout(profileName: string, layoutJson: string) {
  return request<BaseResponse>('/api/layout', {
    method: 'PUT',
    body: JSON.stringify({ profileName, layoutJson }),
  });
}
