package com.stockhts.backend.service;

import com.stockhts.backend.entity.enums.ExchangeType;
import com.stockhts.backend.entity.enums.OrderSide;

public final class KisApiMapping {

    private KisApiMapping() {
    }

    public static final String OAUTH_TOKEN = "/oauth2/tokenP";
    public static final String OAUTH_REVOKE = "/oauth2/revokeP";
    public static final String HASHKEY = "/uapi/hashkey";

    public static final String DOMESTIC_ORDER_CASH = "/uapi/domestic-stock/v1/trading/order-cash";
    public static final String DOMESTIC_ORDER_RVSECNCL = "/uapi/domestic-stock/v1/trading/order-rvsecncl";
    public static final String DOMESTIC_INQUIRE_BALANCE = "/uapi/domestic-stock/v1/trading/inquire-balance";
    public static final String DOMESTIC_INQUIRE_DAILY_CCLD = "/uapi/domestic-stock/v1/trading/inquire-daily-ccld";
    public static final String DOMESTIC_INQUIRE_PSBL_RVSECNCL = "/uapi/domestic-stock/v1/trading/inquire-psbl-rvsecncl";
    public static final String DOMESTIC_INQUIRE_PRICE = "/uapi/domestic-stock/v1/quotations/inquire-price";
    public static final String DOMESTIC_INQUIRE_DAILY_ITEMCHARTPRICE = "/uapi/domestic-stock/v1/quotations/inquire-daily-itemchartprice";
    public static final String DOMESTIC_INQUIRE_TIME_ITEMCHARTPRICE = "/uapi/domestic-stock/v1/quotations/inquire-time-itemchartprice";
    public static final String DOMESTIC_PSEARCH_TITLE = "/uapi/domestic-stock/v1/quotations/psearch-title";
    public static final String DOMESTIC_PSEARCH_RESULT = "/uapi/domestic-stock/v1/quotations/psearch-result";

    public static final String OVERSEAS_ORDER = "/uapi/overseas-stock/v1/trading/order";
    public static final String OVERSEAS_ORDER_RVSECNCL = "/uapi/overseas-stock/v1/trading/order-rvsecncl";
    public static final String OVERSEAS_INQUIRE_BALANCE = "/uapi/overseas-stock/v1/trading/inquire-balance";
    public static final String OVERSEAS_INQUIRE_CCNL = "/uapi/overseas-stock/v1/trading/inquire-ccnl";
    public static final String OVERSEAS_INQUIRE_NCCS = "/uapi/overseas-stock/v1/trading/inquire-nccs";
    public static final String OVERSEAS_PRICE = "/uapi/overseas-price/v1/quotations/price";
    public static final String OVERSEAS_DAILY_PRICE = "/uapi/overseas-price/v1/quotations/dailyprice";
    public static final String OVERSEAS_INQUIRE_TIME_ITEMCHARTPRICE = "/uapi/overseas-price/v1/quotations/inquire-time-itemchartprice";

    public static final String BOND_ORDER_BUY = "/uapi/domestic-bond/v1/trading/buy";
    public static final String BOND_ORDER_SELL = "/uapi/domestic-bond/v1/trading/sell";
    public static final String BOND_ORDER_RVSECNCL = "/uapi/domestic-bond/v1/trading/order-rvsecncl";
    public static final String BOND_INQUIRE_BALANCE = "/uapi/domestic-bond/v1/trading/inquire-balance";
    public static final String BOND_INQUIRE_DAILY_CCLD = "/uapi/domestic-bond/v1/trading/inquire-daily-ccld";
    public static final String BOND_INQUIRE_PRICE = "/uapi/domestic-bond/v1/quotations/inquire-price";
    public static final String BOND_INQUIRE_DAILY_ITEMCHARTPRICE = "/uapi/domestic-bond/v1/quotations/inquire-daily-itemchartprice";

    public static final String WS_URI = "";

    public static boolean isDomesticStock(ExchangeType exchange) {
        return exchange == ExchangeType.KRX || exchange == ExchangeType.NXT || exchange == ExchangeType.SOR;
    }

    public static boolean isBond(ExchangeType exchange) {
        return exchange == ExchangeType.BOND;
    }

    public static String domesticOrderTrId(OrderSide side, boolean mock) {
        if (mock) {
            return side == OrderSide.BUY ? "VTTC0012U" : "VTTC0011U";
        }
        return side == OrderSide.BUY ? "TTTC0012U" : "TTTC0011U";
    }

    public static String domesticOrderRvsecnclTrId(boolean mock) {
        return mock ? "VTTC0013U" : "TTTC0013U";
    }

    public static String domesticBalanceTrId(boolean mock) {
        return mock ? "VTTC8434R" : "TTTC8434R";
    }

    public static String domesticDailyCcldTrId(boolean mock, boolean before3Months) {
        if (before3Months) {
            return mock ? "VTSC9215R" : "CTSC9215R";
        }
        return mock ? "VTTC0081R" : "TTTC0081R";
    }

    public static String domesticPsblRvsecnclTrId() {
        return "TTTC0084R";
    }

    public static String domesticQuoteTrId() {
        return "FHKST01010100";
    }

    public static String domesticDailyItemChartTrId() {
        return "FHKST03010100";
    }

    public static String domesticTimeItemChartTrId() {
        return "FHKST03010200";
    }

    public static String domesticPsearchTitleTrId() {
        return "HHKST03900300";
    }

    public static String domesticPsearchResultTrId() {
        return "HHKST03900400";
    }

    public static String overseasBalanceTrId(boolean mock) {
        return mock ? "VTTS3012R" : "TTTS3012R";
    }

    public static String overseasCcnlTrId(boolean mock) {
        return mock ? "VTTS3035R" : "TTTS3035R";
    }

    public static String overseasNccsTrId() {
        return "TTTS3018R";
    }

    public static String overseasQuoteTrId() {
        return "HHDFS00000300";
    }

    public static String overseasDailyPriceTrId() {
        return "HHDFS76240000";
    }

    public static String overseasTimeItemChartTrId() {
        return "HHDFS76950200";
    }

    public static String overseasOrderRvsecnclTrId(boolean mock) {
        return mock ? "VTTT1004U" : "TTTT1004U";
    }

    public static String overseasOrderTrId(ExchangeType exchange, OrderSide side, boolean mock) {
        String realTrId;
        if (side == OrderSide.BUY) {
            if (exchange == ExchangeType.NASDAQ || exchange == ExchangeType.NYSE || exchange == ExchangeType.AMEX) {
                realTrId = "TTTT1002U";
            } else if (exchange == ExchangeType.HKEX) {
                realTrId = "TTTS1002U";
            } else if (exchange == ExchangeType.SSE) {
                realTrId = "TTTS0202U";
            } else if (exchange == ExchangeType.SZSE) {
                realTrId = "TTTS0305U";
            } else if (exchange == ExchangeType.TSE) {
                realTrId = "TTTS0308U";
            } else if (exchange == ExchangeType.HNX || exchange == ExchangeType.HSX) {
                realTrId = "TTTS0311U";
            } else {
                throw new IllegalArgumentException("Unsupported overseas exchange: " + exchange);
            }
        } else {
            if (exchange == ExchangeType.NASDAQ || exchange == ExchangeType.NYSE || exchange == ExchangeType.AMEX) {
                realTrId = "TTTT1006U";
            } else if (exchange == ExchangeType.HKEX) {
                realTrId = "TTTS1001U";
            } else if (exchange == ExchangeType.SSE) {
                realTrId = "TTTS1005U";
            } else if (exchange == ExchangeType.SZSE) {
                realTrId = "TTTS0304U";
            } else if (exchange == ExchangeType.TSE) {
                realTrId = "TTTS0307U";
            } else if (exchange == ExchangeType.HNX || exchange == ExchangeType.HSX) {
                realTrId = "TTTS0310U";
            } else {
                throw new IllegalArgumentException("Unsupported overseas exchange: " + exchange);
            }
        }

        if (!mock) {
            return realTrId;
        }
        return "V" + realTrId.substring(1);
    }

    public static String bondBuyTrId() {
        return "TTTC0952U";
    }

    public static String bondSellTrId() {
        return "TTTC0958U";
    }

    public static String bondOrderRvsecnclTrId() {
        return "TTTC0953U";
    }

    public static String bondBalanceTrId() {
        return "CTSC8407R";
    }

    public static String bondDailyCcldTrId() {
        return "CTSC8013R";
    }

    public static String bondQuoteTrId() {
        return "FHKBJ773400C0";
    }

    public static String bondDailyItemChartTrId() {
        return "FHKBJ773701C0";
    }

    public static String toDomesticMarketDivCode(ExchangeType exchange) {
        if (exchange == null) {
            return "J";
        }
        return switch (exchange) {
            case NXT -> "NX";
            case SOR -> "UN";
            default -> "J";
        };
    }

    public static String toOverseasExchangeCode(ExchangeType exchange) {
        return switch (exchange) {
            case NASDAQ -> "NASD";
            case NYSE -> "NYSE";
            case AMEX -> "AMEX";
            case HKEX -> "SEHK";
            case SSE -> "SHAA";
            case SZSE -> "SZAA";
            case TSE -> "TKSE";
            case HNX -> "HASE";
            case HSX -> "VNSE";
            default -> throw new IllegalArgumentException("Not an overseas exchange: " + exchange);
        };
    }

    public static String toOverseasPriceExchangeCode(ExchangeType exchange) {
        return switch (exchange) {
            case NASDAQ -> "NAS";
            case NYSE -> "NYS";
            case AMEX -> "AMS";
            case HKEX -> "HKS";
            case SSE -> "SHS";
            case SZSE -> "SZS";
            case TSE -> "TSE";
            case HNX -> "HNX";
            case HSX -> "HSX";
            default -> throw new IllegalArgumentException("Not an overseas exchange: " + exchange);
        };
    }

    public static ExchangeType fromOverseasExchangeCode(String exchangeCode) {
        if (exchangeCode == null) {
            return ExchangeType.NASDAQ;
        }
        return switch (exchangeCode.toUpperCase()) {
            case "NASD", "NAS" -> ExchangeType.NASDAQ;
            case "NYSE", "NYS" -> ExchangeType.NYSE;
            case "AMEX", "AMS" -> ExchangeType.AMEX;
            case "SEHK", "HKS" -> ExchangeType.HKEX;
            case "SHAA", "SHS" -> ExchangeType.SSE;
            case "SZAA", "SZS" -> ExchangeType.SZSE;
            case "TKSE" -> ExchangeType.TSE;
            case "HASE" -> ExchangeType.HNX;
            case "VNSE" -> ExchangeType.HSX;
            default -> ExchangeType.NASDAQ;
        };
    }
}
