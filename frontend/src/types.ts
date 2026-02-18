export type ExchangeType =
  | 'KRX'
  | 'NXT'
  | 'SOR'
  | 'NASDAQ'
  | 'NYSE'
  | 'AMEX'
  | 'HKEX'
  | 'SSE'
  | 'SZSE'
  | 'TSE'
  | 'HNX'
  | 'HSX'
  | 'BOND';
export type PriceType = 'LIMIT' | 'MARKET';
export type OrderSide = 'BUY' | 'SELL';
export type CredentialMode = 'MANUAL' | 'KEYCHAIN';
export type ChartInterval = '1m' | '5m' | '15m' | '1d' | '1w' | '1mo';
export type ChartType = 'LINE' | 'CANDLE';

export interface BaseResponse {
  returnCode: number;
  returnMsg: string;
}

export interface TokenIssueResponse extends BaseResponse {
  token: string;
  tokenType: string;
  expiresAt: string;
  mockInvestment: boolean;
}

export interface TokenIssueRequest {
  mode: CredentialMode;
  appKey?: string;
  secretKey?: string;
  mockInvestment: boolean;
}

export interface CredentialStatusResponse {
  configured: boolean;
  source: 'KEYCHAIN' | 'NONE';
}

export interface CredentialSaveRequest {
  appKey: string;
  secretKey: string;
  environment: 'REAL';
}

export interface AccountSummaryResponse extends BaseResponse {
  cash: number;
  totalAsset: number;
  totalPnl: number;
  totalPnlRate: number;
}

export interface PositionSnapshot {
  symbol: string;
  name: string;
  exchange: ExchangeType;
  qty: number;
  tradableQty: number;
  avgCost: number;
  pnl: number;
  pnlRate: number;
}

export interface MarketSubscriptionRequest {
  symbol: string;
  exchange: ExchangeType;
}

export interface CandleItem {
  time: number;
  open: number;
  high: number;
  low: number;
  close: number;
  volume: number;
}

export interface ChartMeta {
  name: string | null;
  lastPrice: number | null;
  prevClose: number | null;
  change: number | null;
  changeRate: number | null;
  turnover: number | null;
  currency: string | null;
  marketState: string | null;
  hasMore: boolean | null;
  nextKey: string | null;
}

export interface ChartCandlesResponse extends BaseResponse {
  symbol: string;
  exchange: ExchangeType;
  interval: ChartInterval;
  candles: CandleItem[];
  meta: ChartMeta;
}

export interface SymbolSearchItem {
  symbol: string;
  name: string;
  exchange: ExchangeType;
  assetClass: 'DOMESTIC_STOCK' | 'OVERSEAS_STOCK' | 'BOND';
}

export interface SymbolSearchResponse extends BaseResponse {
  data: SymbolSearchItem[];
}

export interface OrderSnapshot {
  orderId: string;
  clientOrderId: string;
  symbol: string;
  side: OrderSide;
  qty: number;
  filledQty: number;
  remainQty: number;
  avgPrice: number;
  limitPrice: number | null;
  priceType: PriceType;
  exchange: ExchangeType;
  status: string;
  reason: string | null;
  orderTime: string;
}

export interface FillSnapshot {
  orderId: string;
  symbol: string;
  fillQty: number;
  fillPrice: number;
  fillTime: string;
}

export interface RiskPolicyResponse extends BaseResponse {
  maxOrderAmount: number;
  maxDailyLossPct: number;
  maxPositionPct: number;
  requireConfirm: boolean;
  killSwitch: boolean;
}

export interface ConditionItem {
  seq: string;
  name: string;
}

export interface ConditionListResponse extends BaseResponse {
  data: ConditionItem[];
}

export interface AlertItem {
  id: number;
  channel: string;
  level: string;
  message: string;
  createdAt: string;
}

export interface RealtimeMessage {
  type: string;
  name: string;
  item: string;
  values: Record<string, string | number | boolean>;
  eventTime: string;
}

export interface OrderTicketRequest {
  symbol: string;
  side: OrderSide;
  qty: number;
  priceType: PriceType;
  price?: number;
  exchange: ExchangeType;
  tif: string;
  clientOrderId: string;
  confirmAccepted: boolean;
}
