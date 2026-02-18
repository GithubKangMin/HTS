import {
  CandlestickSeries,
  createChart,
  HistogramSeries,
  LineSeries,
  type CandlestickData,
  type HistogramData,
  type IChartApi,
  type ISeriesApi,
  type LineData,
  type UTCTimestamp,
} from 'lightweight-charts';
import { useEffect, useRef } from 'react';
import type { CandleItem, ChartType } from '../types';

interface PriceChartProps {
  chartType: ChartType;
  linePoints: LineData[];
  candlePoints: CandleItem[];
  sma20: LineData[];
  sma60: LineData[];
  ema20: LineData[];
  showSma20: boolean;
  showSma60: boolean;
  showEma20: boolean;
}

export function PriceChart({
  chartType,
  linePoints,
  candlePoints,
  sma20,
  sma60,
  ema20,
  showSma20,
  showSma60,
  showEma20,
}: PriceChartProps) {
  const containerRef = useRef<HTMLDivElement>(null);
  const chartRef = useRef<IChartApi | null>(null);
  const lineSeriesRef = useRef<ISeriesApi<'Line'> | null>(null);
  const candleSeriesRef = useRef<ISeriesApi<'Candlestick'> | null>(null);
  const volumeSeriesRef = useRef<ISeriesApi<'Histogram'> | null>(null);
  const sma20Ref = useRef<ISeriesApi<'Line'> | null>(null);
  const sma60Ref = useRef<ISeriesApi<'Line'> | null>(null);
  const ema20Ref = useRef<ISeriesApi<'Line'> | null>(null);

  useEffect(() => {
    if (!containerRef.current) {
      return;
    }

    const chart = createChart(containerRef.current, {
      autoSize: true,
      layout: {
        background: { color: '#f7fbff' },
        textColor: '#26344d',
      },
      grid: {
        vertLines: { color: '#e4edf8' },
        horzLines: { color: '#e4edf8' },
      },
      crosshair: {
        mode: 0,
      },
      rightPriceScale: {
        borderColor: '#cad7ec',
      },
      timeScale: {
        borderColor: '#cad7ec',
        timeVisible: true,
      },
    });

    const candleSeries = chart.addSeries(CandlestickSeries, {
      upColor: '#0f9d5d',
      downColor: '#d63939',
      wickUpColor: '#0f9d5d',
      wickDownColor: '#d63939',
      borderVisible: false,
      priceLineVisible: false,
    });

    const lineSeries = chart.addSeries(LineSeries, {
      color: '#0ea5e9',
      lineWidth: 2,
      priceLineVisible: false,
    });

    const sma20Series = chart.addSeries(LineSeries, {
      color: '#f97316',
      lineWidth: 1,
      priceLineVisible: false,
    });
    const sma60Series = chart.addSeries(LineSeries, {
      color: '#9333ea',
      lineWidth: 1,
      priceLineVisible: false,
    });
    const ema20Series = chart.addSeries(LineSeries, {
      color: '#0ea5e9',
      lineWidth: 1,
      lineStyle: 2,
      priceLineVisible: false,
    });

    const volumeSeries = chart.addSeries(HistogramSeries, {
      priceScaleId: '',
      priceLineVisible: false,
      lastValueVisible: false,
      base: 0,
    });
    chart.priceScale('').applyOptions({
      scaleMargins: {
        top: 0.82,
        bottom: 0,
      },
    });

    chartRef.current = chart;
    candleSeriesRef.current = candleSeries;
    lineSeriesRef.current = lineSeries;
    volumeSeriesRef.current = volumeSeries;
    sma20Ref.current = sma20Series;
    sma60Ref.current = sma60Series;
    ema20Ref.current = ema20Series;

    return () => {
      chart.remove();
      chartRef.current = null;
      candleSeriesRef.current = null;
      lineSeriesRef.current = null;
      volumeSeriesRef.current = null;
      sma20Ref.current = null;
      sma60Ref.current = null;
      ema20Ref.current = null;
    };
  }, []);

  useEffect(() => {
    if (
      !candleSeriesRef.current ||
      !lineSeriesRef.current ||
      !volumeSeriesRef.current ||
      !sma20Ref.current ||
      !sma60Ref.current ||
      !ema20Ref.current
    ) {
      return;
    }

    const candleData: CandlestickData[] = candlePoints.map((candle) => ({
      time: candle.time as UTCTimestamp,
      open: candle.open,
      high: candle.high,
      low: candle.low,
      close: candle.close,
    }));
    candleSeriesRef.current.setData(candleData);
    candleSeriesRef.current.applyOptions({ visible: chartType === 'CANDLE' });

    lineSeriesRef.current.setData(linePoints);
    lineSeriesRef.current.applyOptions({ visible: chartType === 'LINE' });

    sma20Ref.current.setData(sma20);
    sma20Ref.current.applyOptions({ visible: showSma20 });
    sma60Ref.current.setData(sma60);
    sma60Ref.current.applyOptions({ visible: showSma60 });
    ema20Ref.current.setData(ema20);
    ema20Ref.current.applyOptions({ visible: showEma20 });

    const volumeData: HistogramData[] = candlePoints.map((candle) => ({
      time: candle.time as UTCTimestamp,
      value: candle.volume,
      color: candle.close >= candle.open ? 'rgba(15, 157, 93, 0.34)' : 'rgba(214, 57, 57, 0.34)',
    }));
    volumeSeriesRef.current.setData(volumeData);
    chartRef.current?.timeScale().fitContent();
  }, [candlePoints, chartType, ema20, linePoints, showEma20, showSma20, showSma60, sma20, sma60]);

  return <div ref={containerRef} className="chart-container" />;
}
