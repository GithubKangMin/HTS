import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import type { LineData, UTCTimestamp } from 'lightweight-charts';
import {
  cancelOrder,
  deleteCredential,
  getChartCandles,
  getCredentialStatus,
  getAlerts,
  getConditions,
  getFills,
  getOpenOrders,
  getPositions,
  getRiskPolicy,
  getSummary,
  issueToken,
  modifyOrder,
  revokeToken,
  searchSymbols,
  saveLayout,
  saveCredential,
  subscribeMarket,
  unsubscribeMarket,
  submitBuy,
  submitSell,
  subscribeCondition,
  unsubscribeCondition,
  updateRiskPolicy,
} from './api/client';
import { Panel } from './components/Panel';
import { PriceChart } from './components/PriceChart';
import { useWebSocketFeed } from './hooks/useWebSocketFeed';
import type {
  AccountSummaryResponse,
  AlertItem,
  CandleItem,
  ChartInterval,
  ChartMeta,
  ChartType,
  CredentialMode,
  CredentialStatusResponse,
  ConditionItem,
  ExchangeType,
  FillSnapshot,
  OrderSnapshot,
  OrderTicketRequest,
  PositionSnapshot,
  RealtimeMessage,
  RiskPolicyResponse,
} from './types';
import './App.css';

interface LayoutState {
  watchlist: boolean;
  chart: boolean;
  order: boolean;
  positions: boolean;
  openOrders: boolean;
  fills: boolean;
  conditions: boolean;
  alerts: boolean;
  risk: boolean;
}

const DEFAULT_LAYOUT: LayoutState = {
  watchlist: true,
  chart: true,
  order: true,
  positions: true,
  openOrders: true,
  fills: true,
  conditions: true,
  alerts: true,
  risk: true,
};

const PANEL_LABELS: Record<keyof LayoutState, string> = {
  watchlist: '관심 종목',
  chart: '실시간 차트',
  order: '주문 패널',
  positions: '보유 종목',
  openOrders: '미체결',
  fills: '체결 내역',
  conditions: '조건 검색',
  alerts: '알림 센터',
  risk: '리스크 정책',
};

type CredentialTab = 'DIRECT' | 'FILE' | 'KEYCHAIN';
type AssetClass = 'DOMESTIC_STOCK' | 'OVERSEAS_STOCK' | 'BOND';

interface WatchlistItem {
  symbol: string;
  name: string;
  exchange: ExchangeType;
}

const ASSET_CLASS_LABELS: Record<AssetClass, string> = {
  DOMESTIC_STOCK: '국내주식',
  OVERSEAS_STOCK: '해외주식',
  BOND: '장내채권',
};

const ASSET_CLASS_OPTIONS: AssetClass[] = ['DOMESTIC_STOCK', 'OVERSEAS_STOCK', 'BOND'];

const WATCHLIST_BY_ASSET: Record<AssetClass, WatchlistItem[]> = {
  DOMESTIC_STOCK: [
    { symbol: '005930', name: '삼성전자', exchange: 'KRX' },
    { symbol: '000660', name: 'SK하이닉스', exchange: 'KRX' },
    { symbol: '035420', name: 'NAVER', exchange: 'KRX' },
    { symbol: '105560', name: 'KB금융', exchange: 'NXT' },
    { symbol: '068270', name: '셀트리온', exchange: 'SOR' },
  ],
  OVERSEAS_STOCK: [
    { symbol: 'AAPL', name: 'Apple', exchange: 'NASDAQ' },
    { symbol: 'MSFT', name: 'Microsoft', exchange: 'NASDAQ' },
    { symbol: 'TSLA', name: 'Tesla', exchange: 'NASDAQ' },
    { symbol: 'NVDA', name: 'NVIDIA', exchange: 'NASDAQ' },
    { symbol: '00700', name: 'Tencent', exchange: 'HKEX' },
  ],
  BOND: [
    { symbol: 'KR103501GCC0', name: '국고채 3년', exchange: 'BOND' },
    { symbol: 'KR103502GCC8', name: '국고채 5년', exchange: 'BOND' },
    { symbol: 'KR103503GCC6', name: '국고채 10년', exchange: 'BOND' },
    { symbol: 'KR6060313D84', name: '회사채 A', exchange: 'BOND' },
    { symbol: 'KR6091082A26', name: '회사채 B', exchange: 'BOND' },
  ],
};

const EXCHANGES_BY_ASSET: Record<AssetClass, ExchangeType[]> = {
  DOMESTIC_STOCK: ['KRX', 'NXT', 'SOR'],
  OVERSEAS_STOCK: ['NASDAQ', 'NYSE', 'AMEX', 'HKEX', 'SSE', 'SZSE', 'TSE', 'HNX', 'HSX'],
  BOND: ['BOND'],
};

const CHART_INTERVALS_BY_ASSET: Record<AssetClass, ChartInterval[]> = {
  DOMESTIC_STOCK: ['1m', '5m', '15m', '1d', '1w', '1mo'],
  OVERSEAS_STOCK: ['1m', '5m', '15m', '1d', '1w', '1mo'],
  BOND: ['1d', '1w', '1mo'],
};

const DEFAULT_CHART_INTERVAL_BY_ASSET: Record<AssetClass, ChartInterval> = {
  DOMESTIC_STOCK: '1m',
  OVERSEAS_STOCK: '1m',
  BOND: '1d',
};

const CHART_INTERVAL_LABELS: Record<ChartInterval, string> = {
  '1m': '1분',
  '5m': '5분',
  '15m': '15분',
  '1d': '일',
  '1w': '주',
  '1mo': '월',
};

const KST_OFFSET_SECONDS = 9 * 60 * 60;

function exchangeLabel(exchange: ExchangeType) {
  switch (exchange) {
    case 'KRX':
      return 'KRX';
    case 'NXT':
      return 'NXT';
    case 'SOR':
      return 'SOR';
    case 'NASDAQ':
      return 'NASDAQ';
    case 'NYSE':
      return 'NYSE';
    case 'AMEX':
      return 'AMEX';
    case 'HKEX':
      return 'HKEX';
    case 'SSE':
      return 'SSE';
    case 'SZSE':
      return 'SZSE';
    case 'TSE':
      return 'TSE';
    case 'HNX':
      return 'HNX';
    case 'HSX':
      return 'HSX';
    case 'BOND':
      return '장내채권';
    default:
      return exchange;
  }
}

function createClientOrderId() {
  return `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
}

function asNumber(input: string) {
  const parsed = Number(input);
  return Number.isFinite(parsed) ? parsed : 0;
}

function formatNumber(value: number | undefined) {
  if (value === undefined) {
    return '-';
  }
  return value.toLocaleString('ko-KR');
}

function formatPercent(value: number | null | undefined) {
  if (value === null || value === undefined || !Number.isFinite(value)) {
    return '-';
  }
  return `${value.toFixed(2)}%`;
}

function formatSignedNumber(value: number | null | undefined, fractionDigits = 2) {
  if (value === null || value === undefined || !Number.isFinite(value)) {
    return '-';
  }
  const sign = value > 0 ? '+' : '';
  return `${sign}${value.toLocaleString('ko-KR', {
    minimumFractionDigits: fractionDigits,
    maximumFractionDigits: fractionDigits,
  })}`;
}

function formatPriceByCurrency(value: number | null | undefined, currency: string | null | undefined) {
  if (value === null || value === undefined || !Number.isFinite(value)) {
    return '-';
  }
  const normalized = currency?.trim().toUpperCase();
  const fractionDigits = normalized === 'KRW' ? 0 : 2;
  const suffix = normalized ? (normalized === 'KRW' ? '원' : normalized) : '';
  const text = value.toLocaleString('ko-KR', {
    minimumFractionDigits: fractionDigits,
    maximumFractionDigits: fractionDigits,
  });
  return suffix ? `${text} ${suffix}` : text;
}

function buildSma(candles: CandleItem[], period: number): LineData[] {
  if (candles.length < period) {
    return [];
  }
  const points: LineData[] = [];
  let rolling = 0;
  for (let i = 0; i < candles.length; i += 1) {
    rolling += candles[i].close;
    if (i >= period) {
      rolling -= candles[i - period].close;
    }
    if (i >= period - 1) {
      points.push({
        time: candles[i].time as UTCTimestamp,
        value: rolling / period,
      });
    }
  }
  return points;
}

function buildEma(candles: CandleItem[], period: number): LineData[] {
  if (candles.length < period) {
    return [];
  }
  const points: LineData[] = [];
  const multiplier = 2 / (period + 1);
  let ema = 0;
  for (let i = 0; i < candles.length; i += 1) {
    const close = candles[i].close;
    if (i < period - 1) {
      ema += close;
      continue;
    }
    if (i === period - 1) {
      ema = (ema + close) / period;
    } else {
      ema = (close - ema) * multiplier + ema;
    }
    points.push({
      time: candles[i].time as UTCTimestamp,
      value: ema,
    });
  }
  return points;
}

function bucketStartEpoch(epochSeconds: number, interval: ChartInterval) {
  if (interval === '1m' || interval === '5m' || interval === '15m') {
    const step = interval === '1m' ? 60 : interval === '5m' ? 300 : 900;
    return Math.floor(epochSeconds / step) * step;
  }

  const shifted = epochSeconds + KST_OFFSET_SECONDS;
  const shiftedDate = new Date(shifted * 1000);
  const year = shiftedDate.getUTCFullYear();
  const month = shiftedDate.getUTCMonth();
  const day = shiftedDate.getUTCDate();

  if (interval === '1d') {
    return Math.floor(shifted / 86400) * 86400 - KST_OFFSET_SECONDS;
  }

  if (interval === '1w') {
    const dayOfWeek = new Date(Date.UTC(year, month, day)).getUTCDay(); // 0(Sun)~6(Sat)
    const shift = dayOfWeek === 0 ? 6 : dayOfWeek - 1; // Monday start
    return Math.floor(Date.UTC(year, month, day - shift) / 1000) - KST_OFFSET_SECONDS;
  }

  return Math.floor(Date.UTC(year, month, 1) / 1000) - KST_OFFSET_SECONDS;
}

function upsertRealtimeCandle(
  candles: CandleItem[],
  interval: ChartInterval,
  epochSeconds: number,
  price: number,
  volume: number,
) {
  const bucket = bucketStartEpoch(epochSeconds, interval);
  const normalizedVolume = Number.isFinite(volume) && volume > 0 ? Math.floor(volume) : 0;
  if (candles.length === 0) {
    return [
      {
        time: bucket,
        open: price,
        high: price,
        low: price,
        close: price,
        volume: normalizedVolume,
      },
    ];
  }

  const next = [...candles];
  const last = next[next.length - 1];
  if (last.time === bucket) {
    next[next.length - 1] = {
      ...last,
      high: Math.max(last.high, price),
      low: Math.min(last.low, price),
      close: price,
      volume: Math.max(last.volume, normalizedVolume),
    };
    return next;
  }

  if (last.time > bucket) {
    return next;
  }

  next.push({
    time: bucket,
    open: price,
    high: price,
    low: price,
    close: price,
    volume: normalizedVolume,
  });
  return next.slice(-500);
}

export default function App() {
  const [appKey, setAppKey] = useState('');
  const [secretKey, setSecretKey] = useState('');
  const [credentialTab, setCredentialTab] = useState<CredentialTab>('DIRECT');
  const [credentialStatus, setCredentialStatus] = useState<CredentialStatusResponse | null>(null);
  const [mockInvestment, setMockInvestment] = useState(false);
  const [appKeyFileName, setAppKeyFileName] = useState('');
  const [secretKeyFileName, setSecretKeyFileName] = useState('');
  const [token, setToken] = useState('');
  const [tokenExpires, setTokenExpires] = useState('');
  const [message, setMessage] = useState('대기 중');
  const [selectedAssetClass, setSelectedAssetClass] = useState<AssetClass>('DOMESTIC_STOCK');
  const [selectedExchange, setSelectedExchange] = useState<ExchangeType>('KRX');
  const [selectedSymbol, setSelectedSymbol] = useState(WATCHLIST_BY_ASSET.DOMESTIC_STOCK[0]?.symbol ?? '005930');
  const [symbolQuery, setSymbolQuery] = useState('');
  const [symbolSearchLoading, setSymbolSearchLoading] = useState(false);
  const [symbolSearchError, setSymbolSearchError] = useState('');
  const [symbolSearchResults, setSymbolSearchResults] = useState<WatchlistItem[]>(WATCHLIST_BY_ASSET.DOMESTIC_STOCK);
  const [summary, setSummary] = useState<AccountSummaryResponse | null>(null);
  const [positions, setPositions] = useState<PositionSnapshot[]>([]);
  const [openOrders, setOpenOrders] = useState<OrderSnapshot[]>([]);
  const [fills, setFills] = useState<FillSnapshot[]>([]);
  const [alerts, setAlerts] = useState<AlertItem[]>([]);
  const [conditions, setConditions] = useState<ConditionItem[]>([]);
  const [riskPolicy, setRiskPolicy] = useState<RiskPolicyResponse | null>(null);
  const [layout, setLayout] = useState<LayoutState>(DEFAULT_LAYOUT);
  const [chartType, setChartType] = useState<ChartType>('CANDLE');
  const [chartInterval, setChartInterval] = useState<ChartInterval>('1m');
  const [candleData, setCandleData] = useState<CandleItem[]>([]);
  const [chartMeta, setChartMeta] = useState<ChartMeta | null>(null);
  const [showSma20, setShowSma20] = useState(true);
  const [showSma60, setShowSma60] = useState(false);
  const [showEma20, setShowEma20] = useState(true);
  const [chartError, setChartError] = useState('');
  const [lastPrice, setLastPrice] = useState(0);

  const [orderSide, setOrderSide] = useState<'BUY' | 'SELL'>('BUY');
  const [orderQty, setOrderQty] = useState('1');
  const [orderPriceType, setOrderPriceType] = useState<'LIMIT' | 'MARKET'>('LIMIT');
  const [orderPrice, setOrderPrice] = useState('70000');
  const [orderTif, setOrderTif] = useState('DAY');
  const [orderConfirm, setOrderConfirm] = useState(true);

  const [modifyOrderId, setModifyOrderId] = useState('');
  const [modifyQty, setModifyQty] = useState('1');
  const [modifyPrice, setModifyPrice] = useState('70000');
  const [cancelOrderId, setCancelOrderId] = useState('');
  const marketSubscriptionRef = useRef<{ symbol: string; exchange: ExchangeType } | null>(null);

  const refresh = useCallback(async () => {
    try {
      const [summaryData, positionData, openData, fillData, alertData, riskData] = await Promise.all([
        getSummary(),
        getPositions(),
        getOpenOrders(),
        getFills(),
        getAlerts(),
        getRiskPolicy(),
      ]);
      setSummary(summaryData);
      setPositions(positionData);
      setOpenOrders(openData);
      setFills(fillData);
      setAlerts(alertData);
      setRiskPolicy(riskData);
    } catch (error) {
      setMessage(error instanceof Error ? error.message : '데이터 갱신 중 오류가 발생했습니다.');
    }
  }, []);

  const refreshCredentialStatus = useCallback(async () => {
    try {
      const status = await getCredentialStatus();
      setCredentialStatus(status);
    } catch (error) {
      setCredentialStatus(null);
      setMessage(error instanceof Error ? error.message : '키체인 상태를 확인하지 못했습니다.');
    }
  }, []);

  const loadCandles = useCallback(async () => {
    if (!token) {
      setCandleData([]);
      setChartMeta(null);
      setChartError('');
      setLastPrice(0);
      return;
    }
    try {
      const response = await getChartCandles(selectedSymbol, selectedExchange, chartInterval, 240);
      setCandleData(response.candles);
      setChartMeta(response.meta);
      setChartError('');
      const latest = response.candles[response.candles.length - 1];
      setLastPrice(response.meta?.lastPrice ?? latest?.close ?? 0);
    } catch (error) {
      setCandleData([]);
      setChartMeta(null);
      setLastPrice(0);
      const baseMessage = error instanceof Error ? error.message : '차트 데이터 조회에 실패했습니다.';
      const friendlyMessage = baseMessage.includes('모의투자')
        ? '해외주식/장내채권 차트는 실전투자 모드에서 조회하세요.'
        : baseMessage;
      setChartError(friendlyMessage);
      setMessage(friendlyMessage);
    }
  }, [chartInterval, selectedExchange, selectedSymbol, token]);

  useEffect(() => {
    let active = true;

    const bootstrap = async () => {
      await refresh();
      await refreshCredentialStatus();
      try {
        const response = await getConditions();
        if (active) {
          setConditions(response.data);
        }
      } catch {
        // ignore
      }
    };

    void bootstrap();

    return () => {
      active = false;
    };
  }, [refresh, refreshCredentialStatus]);

  useEffect(() => {
    void loadCandles();
  }, [loadCandles]);

  useWebSocketFeed('/ws/market', (payload) => {
    const msg = payload as RealtimeMessage;
    if (!msg?.values) {
      return;
    }

    if (msg.item !== selectedSymbol) {
      return;
    }

    const incomingExchange = String(msg.values['exchange'] ?? '').toUpperCase();
    if (incomingExchange && incomingExchange !== selectedExchange) {
      return;
    }

    const price = asNumber(String(msg.values['10'] ?? msg.values['last'] ?? msg.values['price'] ?? 0));
    if (price <= 0) {
      return;
    }
    const tickTime = String(msg.values['tickTime'] ?? '');
    const parsedTick = tickTime ? Math.floor(new Date(tickTime).getTime() / 1000) : 0;
    const epochSeconds = (parsedTick > 0 ? parsedTick : Math.floor(Date.now() / 1000)) as UTCTimestamp;
    const volume = asNumber(String(msg.values['13'] ?? msg.values['volume'] ?? 0));
    setLastPrice(price);
    setCandleData((prev) => upsertRealtimeCandle(prev, chartInterval, epochSeconds, price, volume));
    setChartMeta((prev) => {
      if (!prev) {
        return prev;
      }
      let nextChange = prev.change;
      let nextRate = prev.changeRate;
      if (prev.prevClose !== null && prev.prevClose !== 0) {
        nextChange = price - prev.prevClose;
        nextRate = (nextChange / prev.prevClose) * 100;
      }
      return {
        ...prev,
        lastPrice: price,
        change: nextChange,
        changeRate: nextRate,
      };
    });
  });

  useWebSocketFeed('/ws/order', () => {
    void refresh();
  });

  useWebSocketFeed('/ws/condition', () => {
    void refresh();
  });

  useWebSocketFeed('/ws/system', (payload) => {
    const msg = payload as RealtimeMessage;
    if (msg?.name) {
      const name = String(msg.name).toLowerCase();
      if (name === 'heartbeat') {
        return;
      }
      setMessage(`시스템 상태: ${msg.name}`);
    }
  });

  useEffect(() => {
    setCandleData([]);
    setChartMeta(null);
    setChartError('');
    setLastPrice(0);
  }, [selectedSymbol, selectedExchange, chartInterval]);

  useEffect(() => {
    const symbol = selectedSymbol.trim();
    if (!symbol) {
      return;
    }

    let active = true;
    const syncSubscription = async () => {
      try {
        const normalized = symbol.toUpperCase();
        const previous = marketSubscriptionRef.current;
        if (previous && (previous.symbol !== normalized || previous.exchange !== selectedExchange)) {
          await unsubscribeMarket(previous);
        }

        const next = { symbol: normalized, exchange: selectedExchange };
        await subscribeMarket(next);
        if (active) {
          marketSubscriptionRef.current = next;
        }
      } catch (error) {
        if (active) {
          setMessage(error instanceof Error ? error.message : '실시간 구독 등록에 실패했습니다.');
        }
      }
    };

    void syncSubscription();
    return () => {
      active = false;
    };
  }, [selectedSymbol, selectedExchange]);

  const totalPositionValue = useMemo(
    () => positions.reduce((sum, row) => sum + row.qty * row.avgCost, 0),
    [positions],
  );
  const lineData = useMemo<LineData[]>(
    () => candleData.map((row) => ({ time: row.time as UTCTimestamp, value: row.close })),
    [candleData],
  );
  const sma20Data = useMemo<LineData[]>(() => buildSma(candleData, 20), [candleData]);
  const sma60Data = useMemo<LineData[]>(() => buildSma(candleData, 60), [candleData]);
  const ema20Data = useMemo<LineData[]>(() => buildEma(candleData, 20), [candleData]);

  const hiddenPanels = useMemo(
    () => (Object.keys(layout) as (keyof LayoutState)[]).filter((key) => !layout[key]),
    [layout],
  );

  const selectedAssetLabel = ASSET_CLASS_LABELS[selectedAssetClass];
  const defaultWatchlist = useMemo(() => WATCHLIST_BY_ASSET[selectedAssetClass], [selectedAssetClass]);
  const exchangeOptions = useMemo(() => EXCHANGES_BY_ASSET[selectedAssetClass], [selectedAssetClass]);
  const chartIntervalOptions = useMemo(() => CHART_INTERVALS_BY_ASSET[selectedAssetClass], [selectedAssetClass]);
  const selectedWatchItem = useMemo(
    () => [...symbolSearchResults, ...defaultWatchlist].find((item) => item.symbol === selectedSymbol && item.exchange === selectedExchange),
    [defaultWatchlist, selectedExchange, selectedSymbol, symbolSearchResults],
  );
  const priceCurrency = chartMeta?.currency ?? (selectedAssetClass === 'OVERSEAS_STOCK' ? null : 'KRW');
  const currentPrice = chartMeta?.lastPrice ?? (lastPrice > 0 ? lastPrice : null);
  const changeValue = chartMeta?.change ?? null;
  const changeClassName = changeValue === null ? '' : changeValue >= 0 ? 'up' : 'down';

  useEffect(() => {
    if (!symbolQuery.trim()) {
      setSymbolSearchResults(defaultWatchlist);
      setSymbolSearchError('');
      setSymbolSearchLoading(false);
    }
  }, [defaultWatchlist, symbolQuery]);

  useEffect(() => {
    const query = symbolQuery.trim();
    if (!query) {
      return;
    }

    let active = true;
    setSymbolSearchLoading(true);
    const timer = window.setTimeout(async () => {
      try {
        const response = await searchSymbols(query, selectedAssetClass, 80);
        if (!active) {
          return;
        }
        const mapped = response.data.map((row) => ({
          symbol: row.symbol,
          name: row.name,
          exchange: row.exchange,
        }));
        setSymbolSearchResults(mapped);
        setSymbolSearchError(mapped.length === 0 ? '검색 결과가 없습니다.' : '');
      } catch (error) {
        if (!active) {
          return;
        }
        setSymbolSearchError(error instanceof Error ? error.message : '종목 검색에 실패했습니다.');
      } finally {
        if (active) {
          setSymbolSearchLoading(false);
        }
      }
    }, 250);

    return () => {
      active = false;
      window.clearTimeout(timer);
    };
  }, [selectedAssetClass, symbolQuery]);

  function applyAssetClass(assetClass: AssetClass) {
    setSelectedAssetClass(assetClass);
    setSymbolQuery('');
    setSymbolSearchError('');
    setSymbolSearchLoading(false);
    setSymbolSearchResults(WATCHLIST_BY_ASSET[assetClass]);
    const first = WATCHLIST_BY_ASSET[assetClass][0];
    if (first) {
      setSelectedSymbol(first.symbol);
      setSelectedExchange(first.exchange);
    }
    setChartInterval(DEFAULT_CHART_INTERVAL_BY_ASSET[assetClass]);
    setCandleData([]);
    setChartMeta(null);
    setLastPrice(0);
    setOrderPriceType('LIMIT');
    if (assetClass === 'OVERSEAS_STOCK') {
      setOrderPrice('200');
    } else if (assetClass === 'BOND') {
      setOrderPrice('10000');
    } else {
      setOrderPrice('70000');
    }
  }

  async function onIssueToken() {
    try {
      const mode: CredentialMode = credentialTab === 'KEYCHAIN' ? 'KEYCHAIN' : 'MANUAL';
      const response = await issueToken({
        mode,
        appKey: mode === 'MANUAL' ? appKey : undefined,
        secretKey: mode === 'MANUAL' ? secretKey : undefined,
        mockInvestment,
      });
      setToken(response.token);
      setTokenExpires(response.expiresAt);
      setMessage(`토큰 발급 완료 (${response.mockInvestment ? '모의투자' : '실전'})`);
      if (mode === 'MANUAL') {
        setSecretKey('');
      }
    } catch (error) {
      setMessage(error instanceof Error ? error.message : '토큰 발급에 실패했습니다.');
    }
  }

  async function onSaveToKeychain() {
    if (!appKey.trim() || !secretKey.trim()) {
      setMessage('앱 키와 시크릿 키를 입력(또는 파일 불러오기)한 뒤 저장하세요.');
      return;
    }

    try {
      await saveCredential({
        appKey: appKey.trim(),
        secretKey: secretKey.trim(),
        environment: 'REAL',
      });
      setAppKey('');
      setSecretKey('');
      setAppKeyFileName('');
      setSecretKeyFileName('');
      await refreshCredentialStatus();
      setMessage('키체인에 저장했습니다.');
    } catch (error) {
      setMessage(error instanceof Error ? error.message : '키체인 저장에 실패했습니다.');
    }
  }

  async function onDeleteKeychain() {
    try {
      await deleteCredential();
      await refreshCredentialStatus();
      setMessage('키체인 값을 삭제했습니다.');
    } catch (error) {
      setMessage(error instanceof Error ? error.message : '키체인 삭제에 실패했습니다.');
    }
  }

  async function onLoadAppKeyFile(file: File | null) {
    if (!file) {
      return;
    }
    try {
      const text = (await file.text()).trim();
      setAppKey(text);
      setAppKeyFileName(file.name);
      setMessage('App Key 파일을 불러왔습니다.');
    } catch {
      setMessage('App Key 파일 읽기에 실패했습니다.');
    }
  }

  async function onLoadSecretKeyFile(file: File | null) {
    if (!file) {
      return;
    }
    try {
      const text = (await file.text()).trim();
      setSecretKey(text);
      setSecretKeyFileName(file.name);
      setMessage('Secret Key 파일을 불러왔습니다.');
    } catch {
      setMessage('Secret Key 파일 읽기에 실패했습니다.');
    }
  }

  async function onRevokeToken() {
    if (!token) {
      setMessage('폐기할 토큰이 없습니다.');
      return;
    }
    try {
      await revokeToken(token);
      setToken('');
      setTokenExpires('');
      setMessage('토큰이 폐기되었습니다.');
    } catch (error) {
      setMessage(error instanceof Error ? error.message : '토큰 폐기에 실패했습니다.');
    }
  }

  async function onSubmitOrder() {
    const payload: OrderTicketRequest = {
      symbol: selectedSymbol,
      side: orderSide,
      qty: Math.max(1, Number(orderQty) || 1),
      priceType: orderPriceType,
      price: orderPriceType === 'LIMIT' ? Math.max(1, Number(orderPrice) || 0) : Number(orderPrice) || undefined,
      exchange: selectedExchange,
      tif: orderTif,
      clientOrderId: createClientOrderId(),
      confirmAccepted: orderConfirm,
    };

    try {
      if (orderSide === 'BUY') {
        await submitBuy(payload);
      } else {
        await submitSell(payload);
      }
      setMessage(`${selectedAssetLabel} ${exchangeLabel(selectedExchange)} ${orderSide === 'BUY' ? '매수' : '매도'} 주문을 접수했습니다.`);
      await refresh();
    } catch (error) {
      setMessage(error instanceof Error ? error.message : '주문 처리에 실패했습니다.');
    }
  }

  async function onModifyOrder() {
    if (!modifyOrderId) {
      setMessage('정정할 주문번호를 입력하세요.');
      return;
    }

    try {
      await modifyOrder(
        modifyOrderId,
        createClientOrderId(),
        Math.max(1, Number(modifyQty) || 1),
        Math.max(1, Number(modifyPrice) || 1),
        orderConfirm,
      );
      setMessage('정정 주문을 접수했습니다.');
      await refresh();
    } catch (error) {
      setMessage(error instanceof Error ? error.message : '정정 주문에 실패했습니다.');
    }
  }

  async function onCancelOrder(orderIdArg?: string) {
    const targetOrderId = orderIdArg ?? cancelOrderId;
    if (!targetOrderId) {
      setMessage('취소할 주문번호를 입력하세요.');
      return;
    }

    try {
      await cancelOrder(targetOrderId, createClientOrderId(), 0, orderConfirm);
      setMessage('취소 주문을 접수했습니다.');
      await refresh();
    } catch (error) {
      setMessage(error instanceof Error ? error.message : '취소 주문에 실패했습니다.');
    }
  }

  async function onSaveLayout() {
    try {
      await saveLayout('default', JSON.stringify(layout));
      setMessage('레이아웃을 저장했습니다.');
    } catch (error) {
      setMessage(error instanceof Error ? error.message : '레이아웃 저장에 실패했습니다.');
    }
  }

  async function onUpdateRisk() {
    if (!riskPolicy) {
      return;
    }

    try {
      const updated = await updateRiskPolicy({
        maxOrderAmount: riskPolicy.maxOrderAmount,
        maxDailyLossPct: riskPolicy.maxDailyLossPct,
        maxPositionPct: riskPolicy.maxPositionPct,
        requireConfirm: riskPolicy.requireConfirm,
        killSwitch: riskPolicy.killSwitch,
      });
      setRiskPolicy(updated);
      setMessage('리스크 정책을 업데이트했습니다.');
    } catch (error) {
      setMessage(error instanceof Error ? error.message : '리스크 정책 저장에 실패했습니다.');
    }
  }

  async function onSubscribe(seq: string) {
    try {
      await subscribeCondition(seq);
      setMessage(`조건식 ${seq}를 실시간 등록했습니다.`);
    } catch (error) {
      setMessage(error instanceof Error ? error.message : '조건식 등록에 실패했습니다.');
    }
  }

  async function onUnsubscribe(seq: string) {
    try {
      await unsubscribeCondition(seq);
      setMessage(`조건식 ${seq}를 해제했습니다.`);
    } catch (error) {
      setMessage(error instanceof Error ? error.message : '조건식 해제에 실패했습니다.');
    }
  }

  function onSelectWatchItem(item: WatchlistItem) {
    setSelectedSymbol(item.symbol);
    setSelectedExchange(item.exchange);
  }

  function showPanel(key: keyof LayoutState) {
    setLayout((prev) => ({ ...prev, [key]: true }));
  }

  function hidePanel(key: keyof LayoutState) {
    setLayout((prev) => ({ ...prev, [key]: false }));
  }

  return (
    <div className="app">
      <header className="topbar">
        <div className="brand-wrap">
          <span className="brand-badge">MAC 웹 HTS (KIS)</span>
          <h1>KoreaInvestHTS 트레이딩 스튜디오</h1>
          <p>실시간 시세, 주문, 리스크 관리, 알림을 한 화면에서 운영합니다.</p>
        </div>
        <div className="status-card">
          <span className="status-label">실시간 상태</span>
          <strong>{message}</strong>
          <span className="status-sub">토큰 만료: {tokenExpires ? new Date(tokenExpires).toLocaleString('ko-KR') : '-'}</span>
        </div>
      </header>

      <section className="auth-bar">
        <div className="auth-card auth-card-wide">
          <div className="auth-tab-row">
            <button
              className={credentialTab === 'DIRECT' ? 'active' : ''}
              onClick={() => setCredentialTab('DIRECT')}
            >
              직접 입력
            </button>
            <button
              className={credentialTab === 'FILE' ? 'active' : ''}
              onClick={() => setCredentialTab('FILE')}
            >
              파일 불러오기
            </button>
            <button
              className={credentialTab === 'KEYCHAIN' ? 'active' : ''}
              onClick={() => setCredentialTab('KEYCHAIN')}
            >
              키체인 사용
            </button>
          </div>

          {credentialTab !== 'KEYCHAIN' && (
            <div className="credential-fields">
              <input value={appKey} onChange={(e) => setAppKey(e.target.value)} placeholder="앱 키" />
              <input value={secretKey} onChange={(e) => setSecretKey(e.target.value)} placeholder="시크릿 키" type="password" />
            </div>
          )}

          {credentialTab === 'FILE' && (
            <div className="file-input-row">
              <label>
                App Key 파일
                <input
                  type="file"
                  accept=".txt"
                  onChange={(e) => void onLoadAppKeyFile(e.target.files?.[0] ?? null)}
                />
              </label>
              <label>
                Secret Key 파일
                <input
                  type="file"
                  accept=".txt"
                  onChange={(e) => void onLoadSecretKeyFile(e.target.files?.[0] ?? null)}
                />
              </label>
              <div className="file-meta">
                <span>App Key: {appKeyFileName || '-'}</span>
                <span>Secret Key: {secretKeyFileName || '-'}</span>
              </div>
            </div>
          )}
        </div>

        <div className="auth-card">
          <div className="switch-row">
            <label className="toggle-line">
              <input type="checkbox" checked={mockInvestment} onChange={(e) => setMockInvestment(e.target.checked)} />
              <span>{mockInvestment ? '모의투자 모드' : '실전투자 모드'}</span>
            </label>
          </div>
          <div className="auth-action-row">
            <button className="primary" onClick={onIssueToken}>토큰 발급</button>
            <button onClick={onRevokeToken}>토큰 폐기</button>
            <button onClick={() => void refresh()}>데이터 새로고침</button>
          </div>
          <span className="token-chip">토큰: {token ? `${token.slice(0, 10)}...` : '없음'}</span>
        </div>

        <div className="auth-card">
          <div className="keychain-status">
            <strong>키체인 상태</strong>
            <span>
              {credentialStatus
                ? credentialStatus.configured
                  ? `저장됨 (${credentialStatus.source})`
                  : '미저장'
                : '확인 전'}
            </span>
          </div>
          <div className="auth-action-row">
            <button onClick={onSaveToKeychain}>키체인에 저장</button>
            <button onClick={onDeleteKeychain}>키체인 삭제</button>
            <button onClick={() => void refreshCredentialStatus()}>저장 상태 확인</button>
          </div>
        </div>
      </section>

      <section className="summary-strip">
        <article className="summary-card">
          <span>예수금</span>
          <strong>{summary ? `${formatNumber(summary.cash)} 원` : '-'}</strong>
        </article>
        <article className="summary-card">
          <span>총자산</span>
          <strong>{summary ? `${formatNumber(summary.totalAsset)} 원` : '-'}</strong>
        </article>
        <article className="summary-card">
          <span>총손익</span>
          <strong className={(summary?.totalPnl ?? 0) >= 0 ? 'up' : 'down'}>
            {summary ? `${formatNumber(summary.totalPnl)} 원` : '-'}
          </strong>
        </article>
        <article className="summary-card">
          <span>수익률</span>
          <strong className={(summary?.totalPnlRate ?? 0) >= 0 ? 'up' : 'down'}>
            {summary ? `${summary.totalPnlRate.toFixed(2)} %` : '-'}
          </strong>
        </article>
      </section>

      {hiddenPanels.length > 0 && (
        <section className="layout-restore">
          <span>숨긴 패널</span>
          <div>
            {hiddenPanels.map((key) => (
              <button key={key} onClick={() => showPanel(key)}>{PANEL_LABELS[key]} 열기</button>
            ))}
          </div>
        </section>
      )}

      <main className="main-grid">
        {layout.watchlist && (
          <Panel
            className="span-3"
            title={`관심 종목 (${selectedAssetLabel})`}
            actions={<button onClick={() => hidePanel('watchlist')}>숨기기</button>}
          >
            <div className="market-tab-row">
              {ASSET_CLASS_OPTIONS.map((assetClass) => (
                <button
                  key={assetClass}
                  className={selectedAssetClass === assetClass ? 'active' : ''}
                  onClick={() => applyAssetClass(assetClass)}
                >
                  {ASSET_CLASS_LABELS[assetClass]}
                </button>
              ))}
            </div>
            <div className="symbol-search-row">
              <input
                value={symbolQuery}
                onChange={(e) => setSymbolQuery(e.target.value)}
                placeholder="종목코드/종목명 검색 (예: 삼성전자, AAPL, 국고채)"
              />
              {symbolSearchLoading && <span className="symbol-search-hint">검색중...</span>}
              {!symbolSearchLoading && symbolSearchError && <span className="symbol-search-hint">{symbolSearchError}</span>}
            </div>
            <ul className="watchlist">
              {symbolSearchResults.map((item) => {
                const selected = item.symbol === selectedSymbol && item.exchange === selectedExchange;
                return (
                <li key={`${item.exchange}-${item.symbol}`}>
                  <button
                    className={selected ? 'active' : ''}
                    onClick={() => onSelectWatchItem(item)}
                  >
                    <span className="watch-item-main">
                      <strong>{item.symbol}</strong>
                      <small>{item.name}</small>
                    </span>
                    <span className="watch-item-meta">
                      <span className="exchange-badge">{exchangeLabel(item.exchange)}</span>
                      {selected && <em>선택됨</em>}
                    </span>
                  </button>
                </li>
              )})}
            </ul>
            <button onClick={onSaveLayout}>현재 레이아웃 저장</button>
          </Panel>
        )}

        {layout.chart && (
          <Panel
            className="span-9"
            title={`실시간 차트 (${selectedAssetLabel} · ${selectedSymbol})`}
            actions={<button onClick={() => hidePanel('chart')}>숨기기</button>}
          >
            <div className="chart-toolbar">
              <div className="chart-toggle-group">
                {chartIntervalOptions.map((interval) => (
                  <button
                    key={interval}
                    className={chartInterval === interval ? 'active' : ''}
                    onClick={() => setChartInterval(interval)}
                  >
                    {CHART_INTERVAL_LABELS[interval]}
                  </button>
                ))}
              </div>
              <div className="chart-toggle-group">
                <button
                  className={chartType === 'CANDLE' ? 'active' : ''}
                  onClick={() => setChartType('CANDLE')}
                >
                  캔들
                </button>
                <button
                  className={chartType === 'LINE' ? 'active' : ''}
                  onClick={() => setChartType('LINE')}
                  >
                    선
                  </button>
                </div>
              <div className="chart-toggle-group">
                <button
                  className={showSma20 ? 'active' : ''}
                  onClick={() => setShowSma20((prev) => !prev)}
                >
                  SMA20
                </button>
                <button
                  className={showSma60 ? 'active' : ''}
                  onClick={() => setShowSma60((prev) => !prev)}
                >
                  SMA60
                </button>
                <button
                  className={showEma20 ? 'active' : ''}
                  onClick={() => setShowEma20((prev) => !prev)}
                >
                  EMA20
                </button>
              </div>
            </div>
            <div className="price-row">
              <span>현재가</span>
              <strong>{formatPriceByCurrency(currentPrice, priceCurrency)}</strong>
              <span className={changeClassName}>
                {changeValue === null
                  ? '-'
                  : `${formatSignedNumber(changeValue, 2)} (${formatPercent(chartMeta?.changeRate)})`}
              </span>
            </div>
            {chartError && <p className="chart-error">{chartError}</p>}
            <div className="chart-meta-grid">
              <article className="chart-meta-card">
                <span>종목명</span>
                <strong>{chartMeta?.name || selectedWatchItem?.name || '-'}</strong>
              </article>
              <article className="chart-meta-card">
                <span>전일종가</span>
                <strong>{formatPriceByCurrency(chartMeta?.prevClose ?? null, priceCurrency)}</strong>
              </article>
              <article className="chart-meta-card">
                <span>거래대금</span>
                <strong>
                  {chartMeta?.turnover === null || chartMeta?.turnover === undefined
                    ? '-'
                    : formatNumber(Math.round(chartMeta.turnover))}
                </strong>
              </article>
              <article className="chart-meta-card">
                <span>통화</span>
                <strong>{priceCurrency ?? '-'}</strong>
              </article>
              <article className="chart-meta-card">
                <span>장 상태</span>
                <strong>{chartMeta?.marketState || '-'}</strong>
              </article>
              <article className="chart-meta-card">
                <span>추가 데이터</span>
                <strong>{chartMeta?.hasMore === null || chartMeta?.hasMore === undefined ? '-' : chartMeta.hasMore ? '있음' : '없음'}</strong>
              </article>
            </div>
            <PriceChart
              chartType={chartType}
              linePoints={lineData}
              candlePoints={candleData}
              sma20={sma20Data}
              sma60={sma60Data}
              ema20={ema20Data}
              showSma20={showSma20}
              showSma60={showSma60}
              showEma20={showEma20}
            />
          </Panel>
        )}

        {layout.order && (
          <Panel
            className="span-4"
            title={`주문 패널 (${selectedAssetLabel})`}
            actions={<button onClick={() => hidePanel('order')}>숨기기</button>}
          >
            <div className="form-grid">
              <label>상품군</label>
              <select value={selectedAssetClass} onChange={(e) => applyAssetClass(e.target.value as AssetClass)}>
                <option value="DOMESTIC_STOCK">국내주식</option>
                <option value="OVERSEAS_STOCK">해외주식</option>
                <option value="BOND">장내채권</option>
              </select>

              <label>거래소</label>
              <select value={selectedExchange} onChange={(e) => setSelectedExchange(e.target.value as ExchangeType)}>
                {exchangeOptions.map((exchange) => (
                  <option key={exchange} value={exchange}>{exchangeLabel(exchange)}</option>
                ))}
              </select>

              <label>종목코드</label>
              <input value={selectedSymbol} onChange={(e) => setSelectedSymbol(e.target.value)} />

              <label>매매구분</label>
              <select value={orderSide} onChange={(e) => setOrderSide(e.target.value as 'BUY' | 'SELL')}>
                <option value="BUY">매수</option>
                <option value="SELL">매도</option>
              </select>

              <label>수량</label>
              <input value={orderQty} onChange={(e) => setOrderQty(e.target.value)} />

              <label>가격유형</label>
              <select value={orderPriceType} onChange={(e) => setOrderPriceType(e.target.value as 'LIMIT' | 'MARKET')}>
                <option value="LIMIT">지정가</option>
                <option value="MARKET">시장가</option>
              </select>

              <label>주문가격</label>
              <input value={orderPrice} onChange={(e) => setOrderPrice(e.target.value)} />

              <label>주문유형(TIF)</label>
              <select value={orderTif} onChange={(e) => setOrderTif(e.target.value)}>
                <option value="DAY">DAY</option>
                <option value="IOC">IOC</option>
                <option value="FOK">FOK</option>
              </select>

              <label>주문 확인</label>
              <input type="checkbox" checked={orderConfirm} onChange={(e) => setOrderConfirm(e.target.checked)} />
            </div>
            <p className="order-hint">
              {selectedAssetClass === 'DOMESTIC_STOCK'
                ? '국내주식 주문/계좌 API 기준 입력폼입니다. KRX/NXT/SOR 선택이 가능합니다.'
                : selectedAssetClass === 'OVERSEAS_STOCK'
                  ? '해외주식 주문 시 국가/거래소별 허용 주문유형이 다를 수 있으니 API 문서 기준으로 확인하세요.'
                  : '장내채권은 모의투자 미지원 항목이 많으므로 실전 계좌 권한 확인 후 주문하세요.'}
            </p>
            <button className="primary" onClick={onSubmitOrder}>주문 전송</button>

            <hr />
            <h4>정정 주문</h4>
            <div className="inline-row">
              <input placeholder="주문번호" value={modifyOrderId} onChange={(e) => setModifyOrderId(e.target.value)} />
              <input placeholder="수량" value={modifyQty} onChange={(e) => setModifyQty(e.target.value)} />
              <input placeholder="가격" value={modifyPrice} onChange={(e) => setModifyPrice(e.target.value)} />
              <button onClick={onModifyOrder}>정정</button>
            </div>

            <h4>취소 주문</h4>
            <div className="inline-row">
              <input placeholder="주문번호" value={cancelOrderId} onChange={(e) => setCancelOrderId(e.target.value)} />
              <button onClick={() => onCancelOrder()}>취소</button>
            </div>
          </Panel>
        )}

        {layout.positions && (
          <Panel
            className="span-8"
            title="보유 종목"
            actions={<button onClick={() => hidePanel('positions')}>숨기기</button>}
          >
            <div className="metric-row">
              <span>평가금액 합계</span>
              <strong>{`${formatNumber(Math.round(totalPositionValue))} 원`}</strong>
            </div>
            <table>
              <thead>
                <tr>
                  <th>거래소</th>
                  <th>종목</th>
                  <th>종목명</th>
                  <th>수량</th>
                  <th>주문가능</th>
                  <th>평균단가</th>
                  <th>평가손익</th>
                </tr>
              </thead>
              <tbody>
                {positions.map((row) => (
                  <tr key={`${row.exchange}-${row.symbol}-${row.qty}`}>
                    <td>{exchangeLabel(row.exchange)}</td>
                    <td>{row.symbol}</td>
                    <td>{row.name}</td>
                    <td>{row.qty}</td>
                    <td>{row.tradableQty}</td>
                    <td>{row.avgCost.toFixed(2)}</td>
                    <td className={row.pnl >= 0 ? 'up' : 'down'}>{row.pnl.toFixed(2)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Panel>
        )}

        {layout.openOrders && (
          <Panel
            className="span-6"
            title="미체결 주문"
            actions={<button onClick={() => hidePanel('openOrders')}>숨기기</button>}
          >
            <table>
              <thead>
                <tr>
                  <th>주문번호</th>
                  <th>종목</th>
                  <th>거래소</th>
                  <th>구분</th>
                  <th>수량</th>
                  <th>상태</th>
                  <th>작업</th>
                </tr>
              </thead>
              <tbody>
                {openOrders.map((row) => (
                  <tr key={row.orderId}>
                    <td className="mono">{row.orderId}</td>
                    <td>{row.symbol}</td>
                    <td>{exchangeLabel(row.exchange)}</td>
                    <td>{row.side === 'BUY' ? '매수' : '매도'}</td>
                    <td>{row.qty}</td>
                    <td>{row.status}</td>
                    <td>
                      <button onClick={() => onCancelOrder(row.orderId)}>취소</button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Panel>
        )}

        {layout.fills && (
          <Panel
            className="span-6"
            title="체결 내역"
            actions={<button onClick={() => hidePanel('fills')}>숨기기</button>}
          >
            <table>
              <thead>
                <tr>
                  <th>주문번호</th>
                  <th>종목</th>
                  <th>체결수량</th>
                  <th>체결가격</th>
                  <th>체결시간</th>
                </tr>
              </thead>
              <tbody>
                {fills.map((row) => (
                  <tr key={`${row.orderId}-${row.fillTime}`}>
                    <td className="mono">{row.orderId}</td>
                    <td>{row.symbol}</td>
                    <td>{row.fillQty}</td>
                    <td>{row.fillPrice}</td>
                    <td>{new Date(row.fillTime).toLocaleTimeString('ko-KR')}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Panel>
        )}

        {layout.conditions && (
          <Panel
            className="span-4"
            title="조건 검색"
            actions={<button onClick={() => hidePanel('conditions')}>숨기기</button>}
          >
            <table>
              <thead>
                <tr>
                  <th>번호</th>
                  <th>조건명</th>
                  <th>실시간</th>
                </tr>
              </thead>
              <tbody>
                {conditions.map((row) => (
                  <tr key={row.seq}>
                    <td>{row.seq}</td>
                    <td>{row.name}</td>
                    <td>
                      <button onClick={() => onSubscribe(row.seq)}>등록</button>
                      <button onClick={() => onUnsubscribe(row.seq)}>해제</button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Panel>
        )}

        {layout.alerts && (
          <Panel
            className="span-8"
            title="알림 센터"
            actions={<button onClick={() => hidePanel('alerts')}>숨기기</button>}
          >
            <table>
              <thead>
                <tr>
                  <th>시간</th>
                  <th>레벨</th>
                  <th>메시지</th>
                </tr>
              </thead>
              <tbody>
                {alerts.map((row) => (
                  <tr key={row.id}>
                    <td>{new Date(row.createdAt).toLocaleTimeString('ko-KR')}</td>
                    <td>{row.level}</td>
                    <td>{row.message}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Panel>
        )}

        {layout.risk && riskPolicy && (
          <Panel
            className="span-12"
            title="리스크 정책"
            actions={<button onClick={() => hidePanel('risk')}>숨기기</button>}
          >
            <div className="risk-grid">
              <label>1회 최대 주문금액</label>
              <input
                value={riskPolicy.maxOrderAmount}
                onChange={(e) => setRiskPolicy((prev) => (prev ? { ...prev, maxOrderAmount: Number(e.target.value) } : prev))}
              />

              <label>일 손실 한도(%)</label>
              <input
                value={riskPolicy.maxDailyLossPct}
                onChange={(e) => setRiskPolicy((prev) => (prev ? { ...prev, maxDailyLossPct: Number(e.target.value) } : prev))}
              />

              <label>종목 비중 한도(%)</label>
              <input
                value={riskPolicy.maxPositionPct}
                onChange={(e) => setRiskPolicy((prev) => (prev ? { ...prev, maxPositionPct: Number(e.target.value) } : prev))}
              />

              <label>주문 전 확인</label>
              <input
                type="checkbox"
                checked={riskPolicy.requireConfirm}
                onChange={(e) => setRiskPolicy((prev) => (prev ? { ...prev, requireConfirm: e.target.checked } : prev))}
              />

              <label>킬 스위치(신규 주문 차단)</label>
              <input
                type="checkbox"
                checked={riskPolicy.killSwitch}
                onChange={(e) => setRiskPolicy((prev) => (prev ? { ...prev, killSwitch: e.target.checked } : prev))}
              />
            </div>
            <button className="danger" onClick={onUpdateRisk}>리스크 정책 저장</button>
          </Panel>
        )}
      </main>

      <footer className="footer">
        <div>예수금: {summary ? `${formatNumber(summary.cash)} 원` : '-'}</div>
        <div>총자산: {summary ? `${formatNumber(summary.totalAsset)} 원` : '-'}</div>
        <div>평가손익: {summary ? `${formatNumber(summary.totalPnl)} 원` : '-'}</div>
        <div>수익률: {summary ? `${summary.totalPnlRate.toFixed(2)}%` : '-'}</div>
      </footer>
    </div>
  );
}
