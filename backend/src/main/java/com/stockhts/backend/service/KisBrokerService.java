package com.stockhts.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.stockhts.backend.dto.account.AccountSummaryResponse;
import com.stockhts.backend.dto.account.PositionSnapshotResponse;
import com.stockhts.backend.dto.order.FillSnapshotResponse;
import com.stockhts.backend.dto.order.OrderCancelRequest;
import com.stockhts.backend.dto.order.OrderModifyRequest;
import com.stockhts.backend.dto.order.OrderSnapshotResponse;
import com.stockhts.backend.dto.order.OrderTicketRequest;
import com.stockhts.backend.entity.OrderEntity;
import com.stockhts.backend.entity.enums.ExchangeType;
import com.stockhts.backend.entity.enums.OrderSide;
import com.stockhts.backend.entity.enums.OrderStatus;
import com.stockhts.backend.entity.enums.PriceType;
import com.stockhts.backend.exception.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class KisBrokerService {

    private static final Logger log = LoggerFactory.getLogger(KisBrokerService.class);
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final KisApiClient kisApiClient;
    private final KisTradingConfig tradingConfig;

    public KisBrokerService(KisApiClient kisApiClient, KisTradingConfig tradingConfig) {
        this.kisApiClient = kisApiClient;
        this.tradingConfig = tradingConfig;
    }

    public BrokerOrderResult placeOrder(KisSessionContext session, OrderTicketRequest request) {
        String accountNo = tradingConfig.accountNo();
        String accountProductCode = tradingConfig.accountProductCode();

        if (KisApiMapping.isDomesticStock(request.exchange())) {
            return placeDomesticStockOrder(session, request, accountNo, accountProductCode);
        }
        if (KisApiMapping.isBond(request.exchange())) {
            return placeBondOrder(session, request, accountNo, accountProductCode);
        }
        return placeOverseasOrder(session, request, accountNo, accountProductCode);
    }

    public BrokerOrderResult modifyOrder(KisSessionContext session, OrderEntity existingOrder, OrderModifyRequest request) {
        String accountNo = tradingConfig.accountNo();
        String accountProductCode = tradingConfig.accountProductCode();

        if (KisApiMapping.isDomesticStock(existingOrder.getExchange())) {
            return modifyDomesticStockOrder(session, existingOrder, request, accountNo, accountProductCode);
        }
        if (KisApiMapping.isBond(existingOrder.getExchange())) {
            return modifyBondOrder(session, existingOrder, request, accountNo, accountProductCode);
        }
        return modifyOverseasOrder(session, existingOrder, request, accountNo, accountProductCode);
    }

    public BrokerOrderResult cancelOrder(KisSessionContext session, OrderEntity existingOrder, OrderCancelRequest request) {
        String accountNo = tradingConfig.accountNo();
        String accountProductCode = tradingConfig.accountProductCode();

        if (KisApiMapping.isDomesticStock(existingOrder.getExchange())) {
            return cancelDomesticStockOrder(session, existingOrder, request, accountNo, accountProductCode);
        }
        if (KisApiMapping.isBond(existingOrder.getExchange())) {
            return cancelBondOrder(session, existingOrder, request, accountNo, accountProductCode);
        }
        return cancelOverseasOrder(session, existingOrder, request, accountNo, accountProductCode);
    }

    public AccountSnapshot loadAccount(KisSessionContext session) {
        DomesticAccountSnapshot domestic = loadDomesticAccount(session);
        List<PositionSnapshotResponse> positions = new ArrayList<>(domestic.positions());

        double overseasEval = 0d;
        double overseasPnl = 0d;
        for (KisTradingConfig.OverseasTarget target : tradingConfig.overseasTargets()) {
            try {
                OverseasAccountSnapshot overseas = loadOverseasAccount(session, target.exchangeCode(), target.currencyCode());
                positions.addAll(overseas.positions());
                overseasEval += overseas.evalAmount();
                overseasPnl += overseas.pnlAmount();
            } catch (ApiException ex) {
                log.info("Skip overseas account fetch for {}:{} - {}", target.exchangeCode(), target.currencyCode(), ex.getMessage());
            }
        }

        double bondEval = 0d;
        if (!session.mockInvestment()) {
            try {
                BondAccountSnapshot bond = loadBondAccount(session);
                positions.addAll(bond.positions());
                bondEval += bond.evalAmount();
            } catch (ApiException ex) {
                log.info("Skip bond account fetch - {}", ex.getMessage());
            }
        }

        double totalAsset = domestic.totalAsset() + overseasEval + bondEval;
        double totalPnl = domestic.totalPnl() + overseasPnl;
        double totalPnlRate = totalAsset == 0 ? 0 : round((totalPnl / totalAsset) * 100);

        AccountSummaryResponse summary = new AccountSummaryResponse(
            0,
            "OK",
            domestic.cash(),
            round(totalAsset),
            round(totalPnl),
            round(totalPnlRate)
        );

        return new AccountSnapshot(summary, positions);
    }

    public List<OrderSnapshotResponse> loadOpenOrders(KisSessionContext session) {
        List<OrderSnapshotResponse> result = new ArrayList<>();

        result.addAll(loadDomesticOpenOrders(session));

        if (session.mockInvestment()) {
            result.addAll(loadOverseasOpenOrdersFromCcnl(session, ""));
        } else {
            for (KisTradingConfig.OverseasTarget target : tradingConfig.overseasTargets()) {
                try {
                    result.addAll(loadOverseasOpenOrdersFromNccs(session, target.exchangeCode()));
                } catch (ApiException ex) {
                    log.info("Skip overseas open order fetch for {} - {}", target.exchangeCode(), ex.getMessage());
                }
            }
            try {
                result.addAll(loadBondOpenOrders(session));
            } catch (ApiException ex) {
                log.info("Skip bond open order fetch - {}", ex.getMessage());
            }
        }

        return deduplicateOrders(result);
    }

    public List<FillSnapshotResponse> loadFills(KisSessionContext session) {
        List<FillSnapshotResponse> result = new ArrayList<>();

        result.addAll(loadDomesticFills(session));

        if (session.mockInvestment()) {
            result.addAll(loadOverseasFills(session, ""));
        } else {
            for (KisTradingConfig.OverseasTarget target : tradingConfig.overseasTargets()) {
                try {
                    result.addAll(loadOverseasFills(session, target.exchangeCode()));
                } catch (ApiException ex) {
                    log.info("Skip overseas fill fetch for {} - {}", target.exchangeCode(), ex.getMessage());
                }
            }
            try {
                result.addAll(loadBondFills(session));
            } catch (ApiException ex) {
                log.info("Skip bond fill fetch - {}", ex.getMessage());
            }
        }

        result.sort(Comparator.comparing(FillSnapshotResponse::fillTime).reversed());
        return result;
    }

    private BrokerOrderResult placeDomesticStockOrder(
        KisSessionContext session,
        OrderTicketRequest request,
        String accountNo,
        String accountProductCode
    ) {
        String trId = KisApiMapping.domesticOrderTrId(request.side(), session.mockInvestment());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("CANO", accountNo);
        body.put("ACNT_PRDT_CD", accountProductCode);
        body.put("PDNO", request.symbol());
        body.put("ORD_DVSN", toDomesticOrdDvsn(request.priceType(), request.tif()));
        body.put("ORD_QTY", String.valueOf(request.qty()));
        body.put("ORD_UNPR", toDomesticOrderPrice(request));
        body.put("EXCG_ID_DVSN_CD", request.exchange().name());
        body.put("SLL_TYPE", request.side() == OrderSide.SELL ? "01" : "");
        body.put("CNDT_PRIC", "");

        JsonNode json = kisApiClient.post(
            session,
            KisApiMapping.DOMESTIC_ORDER_CASH,
            trId,
            body,
            true,
            true
        );

        return parseOrderResult(json);
    }

    private BrokerOrderResult placeOverseasOrder(
        KisSessionContext session,
        OrderTicketRequest request,
        String accountNo,
        String accountProductCode
    ) {
        if (request.priceType() != PriceType.LIMIT) {
            throw new ApiException(1517, "해외주식은 현재 지정가 주문만 지원합니다.");
        }

        String trId = KisApiMapping.overseasOrderTrId(request.exchange(), request.side(), session.mockInvestment());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("CANO", accountNo);
        body.put("ACNT_PRDT_CD", accountProductCode);
        body.put("OVRS_EXCG_CD", KisApiMapping.toOverseasExchangeCode(request.exchange()));
        body.put("PDNO", request.symbol());
        body.put("ORD_QTY", String.valueOf(request.qty()));
        body.put("OVRS_ORD_UNPR", toOverseasOrderPrice(request));
        body.put("CTAC_TLNO", "");
        body.put("MGCO_APTM_ODNO", "");
        body.put("SLL_TYPE", request.side() == OrderSide.SELL ? "00" : "");
        body.put("ORD_SVR_DVSN_CD", "0");
        body.put("ORD_DVSN", "00");

        JsonNode json = kisApiClient.post(
            session,
            KisApiMapping.OVERSEAS_ORDER,
            trId,
            body,
            true,
            true
        );

        return parseOrderResult(json);
    }

    private BrokerOrderResult placeBondOrder(
        KisSessionContext session,
        OrderTicketRequest request,
        String accountNo,
        String accountProductCode
    ) {
        if (session.mockInvestment()) {
            throw new ApiException(1517, "장내채권 주문은 모의투자를 지원하지 않습니다.");
        }
        if (request.priceType() != PriceType.LIMIT) {
            throw new ApiException(1517, "장내채권은 지정가 주문만 지원합니다.");
        }

        String trId = request.side() == OrderSide.BUY
            ? KisApiMapping.bondBuyTrId()
            : KisApiMapping.bondSellTrId();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("CANO", accountNo);
        body.put("ACNT_PRDT_CD", accountProductCode);
        body.put("PDNO", request.symbol());
        body.put("ORD_QTY2", String.valueOf(request.qty()));
        body.put("BOND_ORD_UNPR", toBondOrderPrice(request));
        body.put("MGCO_APTM_ODNO", "");
        body.put("ORD_SVR_DVSN_CD", "0");
        body.put("CTAC_TLNO", "");

        String path;
        if (request.side() == OrderSide.BUY) {
            body.put("SAMT_MKET_PTCI_YN", "N");
            body.put("BOND_RTL_MKET_YN", "N");
            body.put("IDCR_STFNO", "");
            path = KisApiMapping.BOND_ORDER_BUY;
        } else {
            body.put("ORD_DVSN", "01");
            body.put("SPRX_YN", "N");
            body.put("BUY_DT", "");
            body.put("BUY_SEQ", "");
            body.put("SAMT_MKET_PTCI_YN", "N");
            body.put("SLL_AGCO_OPPS_SLL_YN", "N");
            body.put("BOND_RTL_MKET_YN", "N");
            path = KisApiMapping.BOND_ORDER_SELL;
        }

        JsonNode json = kisApiClient.post(
            session,
            path,
            trId,
            body,
            false,
            true
        );

        return parseOrderResult(json);
    }

    private BrokerOrderResult modifyDomesticStockOrder(
        KisSessionContext session,
        OrderEntity existingOrder,
        OrderModifyRequest request,
        String accountNo,
        String accountProductCode
    ) {
        if (existingOrder.getBrokerOrgNo() == null || existingOrder.getBrokerOrgNo().isBlank()) {
            throw new ApiException(1517, "원주문의 거래소 조직번호가 없어 정정이 불가능합니다.");
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("CANO", accountNo);
        body.put("ACNT_PRDT_CD", accountProductCode);
        body.put("KRX_FWDG_ORD_ORGNO", existingOrder.getBrokerOrgNo());
        body.put("ORGN_ODNO", existingOrder.getOrderId());
        body.put("ORD_DVSN", toDomesticOrdDvsn(existingOrder.getPriceType(), existingOrder.getTif()));
        body.put("RVSE_CNCL_DVSN_CD", "01");
        body.put("ORD_QTY", String.valueOf(request.qty()));
        body.put("ORD_UNPR", toPlainPrice(request.price()));
        body.put("QTY_ALL_ORD_YN", "N");
        body.put("EXCG_ID_DVSN_CD", existingOrder.getExchange().name());
        body.put("CNDT_PRIC", "");

        JsonNode json = kisApiClient.post(
            session,
            KisApiMapping.DOMESTIC_ORDER_RVSECNCL,
            KisApiMapping.domesticOrderRvsecnclTrId(session.mockInvestment()),
            body,
            true,
            true
        );
        return parseOrderResult(json);
    }

    private BrokerOrderResult modifyOverseasOrder(
        KisSessionContext session,
        OrderEntity existingOrder,
        OrderModifyRequest request,
        String accountNo,
        String accountProductCode
    ) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("CANO", accountNo);
        body.put("ACNT_PRDT_CD", accountProductCode);
        body.put("OVRS_EXCG_CD", KisApiMapping.toOverseasExchangeCode(existingOrder.getExchange()));
        body.put("PDNO", existingOrder.getSymbol());
        body.put("ORGN_ODNO", existingOrder.getOrderId());
        body.put("RVSE_CNCL_DVSN_CD", "01");
        body.put("ORD_QTY", String.valueOf(request.qty()));
        body.put("OVRS_ORD_UNPR", toPlainPrice(request.price()));
        body.put("MGCO_APTM_ODNO", "");
        body.put("ORD_SVR_DVSN_CD", "0");

        JsonNode json = kisApiClient.post(
            session,
            KisApiMapping.OVERSEAS_ORDER_RVSECNCL,
            KisApiMapping.overseasOrderRvsecnclTrId(session.mockInvestment()),
            body,
            true,
            true
        );
        return parseOrderResult(json);
    }

    private BrokerOrderResult modifyBondOrder(
        KisSessionContext session,
        OrderEntity existingOrder,
        OrderModifyRequest request,
        String accountNo,
        String accountProductCode
    ) {
        if (session.mockInvestment()) {
            throw new ApiException(1517, "장내채권 주문은 모의투자를 지원하지 않습니다.");
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("CANO", accountNo);
        body.put("ACNT_PRDT_CD", accountProductCode);
        body.put("PDNO", existingOrder.getSymbol());
        body.put("ORGN_ODNO", existingOrder.getOrderId());
        body.put("ORD_QTY2", String.valueOf(request.qty()));
        body.put("BOND_ORD_UNPR", toPlainPrice(request.price()));
        body.put("QTY_ALL_ORD_YN", "N");
        body.put("RVSE_CNCL_DVSN_CD", "01");
        body.put("MGCO_APTM_ODNO", "");
        body.put("ORD_SVR_DVSN_CD", "0");
        body.put("CTAC_TLNO", "");

        JsonNode json = kisApiClient.post(
            session,
            KisApiMapping.BOND_ORDER_RVSECNCL,
            KisApiMapping.bondOrderRvsecnclTrId(),
            body,
            false,
            true
        );
        return parseOrderResult(json);
    }

    private BrokerOrderResult cancelDomesticStockOrder(
        KisSessionContext session,
        OrderEntity existingOrder,
        OrderCancelRequest request,
        String accountNo,
        String accountProductCode
    ) {
        if (existingOrder.getBrokerOrgNo() == null || existingOrder.getBrokerOrgNo().isBlank()) {
            throw new ApiException(1517, "원주문의 거래소 조직번호가 없어 취소가 불가능합니다.");
        }

        long cancelQty = resolveCancelQty(existingOrder, request.cancelQty());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("CANO", accountNo);
        body.put("ACNT_PRDT_CD", accountProductCode);
        body.put("KRX_FWDG_ORD_ORGNO", existingOrder.getBrokerOrgNo());
        body.put("ORGN_ODNO", existingOrder.getOrderId());
        body.put("ORD_DVSN", toDomesticOrdDvsn(existingOrder.getPriceType(), existingOrder.getTif()));
        body.put("RVSE_CNCL_DVSN_CD", "02");
        body.put("ORD_QTY", String.valueOf(cancelQty));
        body.put("ORD_UNPR", "0");
        body.put("QTY_ALL_ORD_YN", request.cancelQty() <= 0 ? "Y" : "N");
        body.put("EXCG_ID_DVSN_CD", existingOrder.getExchange().name());
        body.put("CNDT_PRIC", "");

        JsonNode json = kisApiClient.post(
            session,
            KisApiMapping.DOMESTIC_ORDER_RVSECNCL,
            KisApiMapping.domesticOrderRvsecnclTrId(session.mockInvestment()),
            body,
            true,
            true
        );
        return parseOrderResult(json);
    }

    private BrokerOrderResult cancelOverseasOrder(
        KisSessionContext session,
        OrderEntity existingOrder,
        OrderCancelRequest request,
        String accountNo,
        String accountProductCode
    ) {
        long cancelQty = resolveCancelQty(existingOrder, request.cancelQty());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("CANO", accountNo);
        body.put("ACNT_PRDT_CD", accountProductCode);
        body.put("OVRS_EXCG_CD", KisApiMapping.toOverseasExchangeCode(existingOrder.getExchange()));
        body.put("PDNO", existingOrder.getSymbol());
        body.put("ORGN_ODNO", existingOrder.getOrderId());
        body.put("RVSE_CNCL_DVSN_CD", "02");
        body.put("ORD_QTY", String.valueOf(cancelQty));
        body.put("OVRS_ORD_UNPR", "0");
        body.put("MGCO_APTM_ODNO", "");
        body.put("ORD_SVR_DVSN_CD", "0");

        JsonNode json = kisApiClient.post(
            session,
            KisApiMapping.OVERSEAS_ORDER_RVSECNCL,
            KisApiMapping.overseasOrderRvsecnclTrId(session.mockInvestment()),
            body,
            true,
            true
        );
        return parseOrderResult(json);
    }

    private BrokerOrderResult cancelBondOrder(
        KisSessionContext session,
        OrderEntity existingOrder,
        OrderCancelRequest request,
        String accountNo,
        String accountProductCode
    ) {
        if (session.mockInvestment()) {
            throw new ApiException(1517, "장내채권 주문은 모의투자를 지원하지 않습니다.");
        }

        long cancelQty = resolveCancelQty(existingOrder, request.cancelQty());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("CANO", accountNo);
        body.put("ACNT_PRDT_CD", accountProductCode);
        body.put("PDNO", existingOrder.getSymbol());
        body.put("ORGN_ODNO", existingOrder.getOrderId());
        body.put("ORD_QTY2", String.valueOf(cancelQty));
        body.put("BOND_ORD_UNPR", "0");
        body.put("QTY_ALL_ORD_YN", request.cancelQty() <= 0 ? "Y" : "N");
        body.put("RVSE_CNCL_DVSN_CD", "02");
        body.put("MGCO_APTM_ODNO", "");
        body.put("ORD_SVR_DVSN_CD", "0");
        body.put("CTAC_TLNO", "");

        JsonNode json = kisApiClient.post(
            session,
            KisApiMapping.BOND_ORDER_RVSECNCL,
            KisApiMapping.bondOrderRvsecnclTrId(),
            body,
            false,
            true
        );
        return parseOrderResult(json);
    }

    private DomesticAccountSnapshot loadDomesticAccount(KisSessionContext session) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("CANO", tradingConfig.accountNo());
        query.put("ACNT_PRDT_CD", tradingConfig.accountProductCode());
        query.put("AFHR_FLPR_YN", "N");
        query.put("OFL_YN", "");
        query.put("INQR_DVSN", "01");
        query.put("UNPR_DVSN", "01");
        query.put("FUND_STTL_ICLD_YN", "N");
        query.put("FNCG_AMT_AUTO_RDPT_YN", "N");
        query.put("PRCS_DVSN", "00");
        query.put("CTX_AREA_FK100", "");
        query.put("CTX_AREA_NK100", "");

        JsonNode json = kisApiClient.get(
            session,
            KisApiMapping.DOMESTIC_INQUIRE_BALANCE,
            KisApiMapping.domesticBalanceTrId(session.mockInvestment()),
            query,
            true
        );

        List<PositionSnapshotResponse> positions = new ArrayList<>();
        JsonNode output1 = json.get("output1");
        for (JsonNode row : asArray(output1)) {
            long qty = longValue(row, "hldg_qty");
            if (qty <= 0) {
                continue;
            }
            long tradable = longValue(row, "ord_psbl_qty");
            double avgCost = doubleValue(row, "pchs_avg_pric");
            double pnl = doubleValue(row, "evlu_pfls_amt");
            double pnlRate = doubleValue(row, "evlu_pfls_rt");
            String symbol = text(row, "pdno");
            String name = text(row, "prdt_name");
            if (symbol.isBlank()) {
                continue;
            }

            positions.add(new PositionSnapshotResponse(
                symbol,
                name.isBlank() ? symbol : name,
                ExchangeType.KRX,
                qty,
                tradable,
                round(avgCost),
                round(pnl),
                round(pnlRate)
            ));
        }

        JsonNode output2 = firstNode(json.get("output2"));
        double cash = doubleValue(output2, "dnca_tot_amt");
        double totalAsset = doubleValue(output2, "tot_evlu_amt");
        double totalPnl = doubleValue(output2, "evlu_pfls_smtl_amt");

        return new DomesticAccountSnapshot(cash, totalAsset, totalPnl, positions);
    }

    private OverseasAccountSnapshot loadOverseasAccount(KisSessionContext session, String exchangeCode, String currencyCode) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("CANO", tradingConfig.accountNo());
        query.put("ACNT_PRDT_CD", tradingConfig.accountProductCode());
        query.put("OVRS_EXCG_CD", exchangeCode);
        query.put("TR_CRCY_CD", currencyCode);
        query.put("CTX_AREA_FK200", "");
        query.put("CTX_AREA_NK200", "");

        JsonNode json = kisApiClient.get(
            session,
            KisApiMapping.OVERSEAS_INQUIRE_BALANCE,
            KisApiMapping.overseasBalanceTrId(session.mockInvestment()),
            query,
            true
        );

        List<PositionSnapshotResponse> positions = new ArrayList<>();
        double evalAmount = 0d;
        double pnlAmount = 0d;

        JsonNode output1 = json.get("output1");
        for (JsonNode row : asArray(output1)) {
            long qty = longValue(row, "ovrs_cblc_qty");
            if (qty <= 0) {
                continue;
            }
            String symbol = text(row, "ovrs_pdno");
            String name = text(row, "ovrs_item_name");
            long tradable = longValue(row, "ord_psbl_qty");
            double avgCost = doubleValue(row, "pchs_avg_pric");
            double pnl = doubleValue(row, "frcr_evlu_pfls_amt");
            double pnlRate = doubleValue(row, "evlu_pfls_rt");
            double eval = doubleValue(row, "ovrs_stck_evlu_amt");
            evalAmount += eval;
            pnlAmount += pnl;

            ExchangeType exchange = KisApiMapping.fromOverseasExchangeCode(text(row, "ovrs_excg_cd", "tr_natn"));
            positions.add(new PositionSnapshotResponse(
                symbol,
                name.isBlank() ? symbol : name,
                exchange,
                qty,
                tradable,
                round(avgCost),
                round(pnl),
                round(pnlRate)
            ));
        }

        return new OverseasAccountSnapshot(positions, evalAmount, pnlAmount);
    }

    private BondAccountSnapshot loadBondAccount(KisSessionContext session) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("CANO", tradingConfig.accountNo());
        query.put("ACNT_PRDT_CD", tradingConfig.accountProductCode());
        query.put("INQR_CNDT", "00");
        query.put("PDNO", "");
        query.put("BUY_DT", "");
        query.put("CTX_AREA_FK200", "");
        query.put("CTX_AREA_NK200", "");

        JsonNode json = kisApiClient.get(
            session,
            KisApiMapping.BOND_INQUIRE_BALANCE,
            KisApiMapping.bondBalanceTrId(),
            query,
            false
        );

        List<PositionSnapshotResponse> positions = new ArrayList<>();
        double evalAmount = 0d;

        JsonNode output = json.get("output");
        for (JsonNode row : asArray(output)) {
            long qty = longValue(row, "cblc_qty");
            if (qty <= 0) {
                continue;
            }
            String symbol = text(row, "pdno");
            String name = text(row, "prdt_name");
            long tradable = longValue(row, "ord_psbl_qty");
            double avgCost = doubleValue(row, "buy_unpr");
            double pnlRate = doubleValue(row, "buy_erng_rt");
            double eval = doubleValue(row, "buy_amt");
            evalAmount += eval;

            positions.add(new PositionSnapshotResponse(
                symbol,
                name.isBlank() ? symbol : name,
                ExchangeType.BOND,
                qty,
                tradable,
                round(avgCost),
                0d,
                round(pnlRate)
            ));
        }

        return new BondAccountSnapshot(positions, evalAmount);
    }

    private List<OrderSnapshotResponse> loadDomesticOpenOrders(KisSessionContext session) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("CANO", tradingConfig.accountNo());
        query.put("ACNT_PRDT_CD", tradingConfig.accountProductCode());
        query.put("INQR_STRT_DT", todayMinusDays(7));
        query.put("INQR_END_DT", today());
        query.put("SLL_BUY_DVSN_CD", "00");
        query.put("PDNO", "");
        query.put("ORD_GNO_BRNO", "");
        query.put("ODNO", "");
        query.put("CCLD_DVSN", "02");
        query.put("INQR_DVSN", "00");
        query.put("INQR_DVSN_1", "");
        query.put("INQR_DVSN_3", "00");
        query.put("EXCG_ID_DVSN_CD", "ALL");
        query.put("CTX_AREA_FK100", "");
        query.put("CTX_AREA_NK100", "");

        JsonNode json = kisApiClient.get(
            session,
            KisApiMapping.DOMESTIC_INQUIRE_DAILY_CCLD,
            KisApiMapping.domesticDailyCcldTrId(session.mockInvestment(), false),
            query,
            true
        );

        List<OrderSnapshotResponse> rows = new ArrayList<>();
        for (JsonNode row : asArray(json.get("output1"))) {
            long qty = longValue(row, "ord_qty");
            long filledQty = longValue(row, "tot_ccld_qty");
            long remainQty = longValue(row, "rmn_qty");
            if (remainQty <= 0) {
                remainQty = Math.max(0, qty - filledQty);
            }
            if (remainQty <= 0) {
                continue;
            }

            OrderStatus status = filledQty > 0 ? OrderStatus.PARTIAL : OrderStatus.RECEIVED;
            PriceType priceType = toPriceType(text(row, "ord_dvsn_cd", "ord_dvsn"));
            ExchangeType exchange = toDomesticExchange(text(row, "excg_id_dvsn_cd", "excg_id_dvsn_Cd"));
            String orderId = text(row, "odno");
            OrderSide side = toSide(row);

            rows.add(new OrderSnapshotResponse(
                orderId,
                orderId,
                text(row, "pdno"),
                side,
                qty,
                filledQty,
                remainQty,
                decimalValue(row, "avg_prvs"),
                decimalValue(row, "ord_unpr"),
                priceType,
                exchange,
                status,
                text(row, "ccld_cndt_name", "rjct_rson_name"),
                parseOrderTime(text(row, "ord_dt"), text(row, "ord_tmd"))
            ));
        }
        return rows;
    }

    private List<OrderSnapshotResponse> loadOverseasOpenOrdersFromNccs(KisSessionContext session, String exchangeCode) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("CANO", tradingConfig.accountNo());
        query.put("ACNT_PRDT_CD", tradingConfig.accountProductCode());
        query.put("OVRS_EXCG_CD", exchangeCode);
        query.put("SORT_SQN", "DS");
        query.put("CTX_AREA_FK200", "");
        query.put("CTX_AREA_NK200", "");

        JsonNode json = kisApiClient.get(
            session,
            KisApiMapping.OVERSEAS_INQUIRE_NCCS,
            KisApiMapping.overseasNccsTrId(),
            query,
            false
        );

        List<OrderSnapshotResponse> rows = new ArrayList<>();
        for (JsonNode row : asArray(json.get("output"))) {
            long qty = longValue(row, "ft_ord_qty");
            long filledQty = longValue(row, "ft_ccld_qty");
            long remainQty = longValue(row, "nccs_qty");
            if (remainQty <= 0) {
                remainQty = Math.max(0, qty - filledQty);
            }
            if (remainQty <= 0) {
                continue;
            }
            OrderStatus status = filledQty > 0 ? OrderStatus.PARTIAL : OrderStatus.RECEIVED;
            String orderId = text(row, "odno");

            rows.add(new OrderSnapshotResponse(
                orderId,
                orderId,
                text(row, "pdno"),
                toSide(row),
                qty,
                filledQty,
                remainQty,
                decimalValue(row, "ft_ccld_unpr3"),
                decimalValue(row, "ft_ord_unpr3"),
                PriceType.LIMIT,
                KisApiMapping.fromOverseasExchangeCode(text(row, "ovrs_excg_cd")),
                status,
                text(row, "prcs_stat_name", "rjct_rson_name"),
                parseOrderTime(text(row, "ord_dt"), text(row, "ord_tmd"))
            ));
        }
        return rows;
    }

    private List<OrderSnapshotResponse> loadOverseasOpenOrdersFromCcnl(KisSessionContext session, String exchangeCode) {
        return loadOverseasOrdersFromCcnl(session, exchangeCode, "02");
    }

    private List<OrderSnapshotResponse> loadBondOpenOrders(KisSessionContext session) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("CANO", tradingConfig.accountNo());
        query.put("ACNT_PRDT_CD", tradingConfig.accountProductCode());
        query.put("INQR_STRT_DT", todayMinusDays(7));
        query.put("INQR_END_DT", today());
        query.put("SLL_BUY_DVSN_CD", "%");
        query.put("SORT_SQN_DVSN", "01");
        query.put("PDNO", "");
        query.put("NCCS_YN", "Y");
        query.put("CTX_AREA_NK200", "");
        query.put("CTX_AREA_FK200", "");

        JsonNode json = kisApiClient.get(
            session,
            KisApiMapping.BOND_INQUIRE_DAILY_CCLD,
            KisApiMapping.bondDailyCcldTrId(),
            query,
            false
        );

        List<OrderSnapshotResponse> rows = new ArrayList<>();
        for (JsonNode row : asArray(json.get("output2"))) {
            long qty = longValue(row, "ord_qty");
            long filledQty = longValue(row, "tot_ccld_qty");
            long remainQty = longValue(row, "nccs_qty");
            if (remainQty <= 0) {
                remainQty = Math.max(0, qty - filledQty);
            }
            if (remainQty <= 0) {
                continue;
            }
            OrderStatus status = filledQty > 0 ? OrderStatus.PARTIAL : OrderStatus.RECEIVED;
            String orderId = text(row, "odno");

            rows.add(new OrderSnapshotResponse(
                orderId,
                orderId,
                text(row, "shtn_pdno"),
                toSide(row),
                qty,
                filledQty,
                remainQty,
                decimalValue(row, "bond_avg_unpr"),
                decimalValue(row, "bond_ord_unpr"),
                PriceType.LIMIT,
                ExchangeType.BOND,
                status,
                text(row, "ord_dvsn_name"),
                parseOrderTime(text(row, "ord_dt"), text(row, "ord_tmd"))
            ));
        }
        return rows;
    }

    private List<FillSnapshotResponse> loadDomesticFills(KisSessionContext session) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("CANO", tradingConfig.accountNo());
        query.put("ACNT_PRDT_CD", tradingConfig.accountProductCode());
        query.put("INQR_STRT_DT", todayMinusDays(7));
        query.put("INQR_END_DT", today());
        query.put("SLL_BUY_DVSN_CD", "00");
        query.put("PDNO", "");
        query.put("ORD_GNO_BRNO", "");
        query.put("ODNO", "");
        query.put("CCLD_DVSN", "01");
        query.put("INQR_DVSN", "00");
        query.put("INQR_DVSN_1", "");
        query.put("INQR_DVSN_3", "00");
        query.put("EXCG_ID_DVSN_CD", "ALL");
        query.put("CTX_AREA_FK100", "");
        query.put("CTX_AREA_NK100", "");

        JsonNode json = kisApiClient.get(
            session,
            KisApiMapping.DOMESTIC_INQUIRE_DAILY_CCLD,
            KisApiMapping.domesticDailyCcldTrId(session.mockInvestment(), false),
            query,
            true
        );

        List<FillSnapshotResponse> rows = new ArrayList<>();
        for (JsonNode row : asArray(json.get("output1"))) {
            long fillQty = longValue(row, "tot_ccld_qty");
            if (fillQty <= 0) {
                continue;
            }
            String orderId = text(row, "odno");
            rows.add(new FillSnapshotResponse(
                orderId,
                text(row, "pdno"),
                fillQty,
                decimalValue(row, "avg_prvs", "ord_unpr"),
                parseOrderTime(text(row, "ord_dt"), text(row, "ord_tmd"))
            ));
        }
        return rows;
    }

    private List<FillSnapshotResponse> loadOverseasFills(KisSessionContext session, String exchangeCode) {
        List<OrderSnapshotResponse> source = loadOverseasOrdersFromCcnl(session, exchangeCode, "01");
        List<FillSnapshotResponse> fills = new ArrayList<>();
        for (OrderSnapshotResponse row : source) {
            if (row.filledQty() <= 0) {
                continue;
            }
            fills.add(new FillSnapshotResponse(
                row.orderId(),
                row.symbol(),
                row.filledQty(),
                row.avgPrice(),
                row.orderTime()
            ));
        }
        return fills;
    }

    private List<OrderSnapshotResponse> loadOverseasOrdersFromCcnl(
        KisSessionContext session,
        String exchangeCode,
        String ccldNccsDvsn
    ) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("CANO", tradingConfig.accountNo());
        query.put("ACNT_PRDT_CD", tradingConfig.accountProductCode());
        query.put("PDNO", session.mockInvestment() ? "" : "%");
        query.put("ORD_STRT_DT", todayMinusDays(7));
        query.put("ORD_END_DT", today());
        query.put("SLL_BUY_DVSN", "00");
        query.put("CCLD_NCCS_DVSN", ccldNccsDvsn);
        query.put("OVRS_EXCG_CD", exchangeCode);
        query.put("SORT_SQN", "DS");
        query.put("ORD_DT", "");
        query.put("ORD_GNO_BRNO", "");
        query.put("ODNO", "");
        query.put("CTX_AREA_NK200", "");
        query.put("CTX_AREA_FK200", "");

        JsonNode json = kisApiClient.get(
            session,
            KisApiMapping.OVERSEAS_INQUIRE_CCNL,
            KisApiMapping.overseasCcnlTrId(session.mockInvestment()),
            query,
            true
        );

        List<OrderSnapshotResponse> rows = new ArrayList<>();
        for (JsonNode row : asArray(json.get("output"))) {
            long qty = longValue(row, "ft_ord_qty");
            long filledQty = longValue(row, "ft_ccld_qty");
            long remainQty = longValue(row, "nccs_qty");
            if (remainQty <= 0) {
                remainQty = Math.max(0, qty - filledQty);
            }
            OrderStatus status = remainQty > 0 ? (filledQty > 0 ? OrderStatus.PARTIAL : OrderStatus.RECEIVED) : OrderStatus.FILLED;

            String orderId = text(row, "odno");
            rows.add(new OrderSnapshotResponse(
                orderId,
                orderId,
                text(row, "pdno"),
                toSide(row),
                qty,
                filledQty,
                remainQty,
                decimalValue(row, "ft_ccld_unpr3"),
                decimalValue(row, "ft_ord_unpr3"),
                PriceType.LIMIT,
                KisApiMapping.fromOverseasExchangeCode(text(row, "ovrs_excg_cd")),
                status,
                text(row, "prcs_stat_name", "rjct_rson_name"),
                parseOrderTime(text(row, "ord_dt"), text(row, "ord_tmd"))
            ));
        }
        return rows;
    }

    private List<FillSnapshotResponse> loadBondFills(KisSessionContext session) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("CANO", tradingConfig.accountNo());
        query.put("ACNT_PRDT_CD", tradingConfig.accountProductCode());
        query.put("INQR_STRT_DT", todayMinusDays(7));
        query.put("INQR_END_DT", today());
        query.put("SLL_BUY_DVSN_CD", "%");
        query.put("SORT_SQN_DVSN", "01");
        query.put("PDNO", "");
        query.put("NCCS_YN", "C");
        query.put("CTX_AREA_NK200", "");
        query.put("CTX_AREA_FK200", "");

        JsonNode json = kisApiClient.get(
            session,
            KisApiMapping.BOND_INQUIRE_DAILY_CCLD,
            KisApiMapping.bondDailyCcldTrId(),
            query,
            false
        );

        List<FillSnapshotResponse> rows = new ArrayList<>();
        for (JsonNode row : asArray(json.get("output2"))) {
            long fillQty = longValue(row, "tot_ccld_qty");
            if (fillQty <= 0) {
                continue;
            }
            rows.add(new FillSnapshotResponse(
                text(row, "odno"),
                text(row, "shtn_pdno"),
                fillQty,
                decimalValue(row, "bond_avg_unpr", "bond_ord_unpr"),
                parseOrderTime(text(row, "ord_dt"), text(row, "ord_tmd"))
            ));
        }
        return rows;
    }

    private List<OrderSnapshotResponse> deduplicateOrders(List<OrderSnapshotResponse> source) {
        Map<String, OrderSnapshotResponse> dedup = new HashMap<>();
        for (OrderSnapshotResponse row : source) {
            if (row.orderId() == null || row.orderId().isBlank()) {
                continue;
            }
            OrderSnapshotResponse prev = dedup.get(row.orderId());
            if (prev == null || row.orderTime().isAfter(prev.orderTime())) {
                dedup.put(row.orderId(), row);
            }
        }

        List<OrderSnapshotResponse> out = new ArrayList<>(dedup.values());
        out.sort(Comparator.comparing(OrderSnapshotResponse::orderTime).reversed());
        return out;
    }

    private BrokerOrderResult parseOrderResult(JsonNode json) {
        JsonNode output = firstNode(json.get("output"));
        String orderId = text(output, "ODNO", "odno", "ord_no");
        if (orderId.isBlank()) {
            orderId = text(json, "ODNO", "odno");
        }
        String brokerOrgNo = text(output, "KRX_FWDG_ORD_ORGNO", "krx_fwdg_ord_orgno");
        String message = text(json, "msg1", "message");

        if (orderId.isBlank()) {
            throw new ApiException(1517, "주문번호를 수신하지 못했습니다.");
        }

        return new BrokerOrderResult(orderId, brokerOrgNo, message);
    }

    private long resolveCancelQty(OrderEntity existingOrder, long requestedCancelQty) {
        long currentRemain = existingOrder.getRemainQty() != null && existingOrder.getRemainQty() > 0
            ? existingOrder.getRemainQty()
            : Math.max(0, existingOrder.getQty() - existingOrder.getFilledQty());

        if (requestedCancelQty <= 0) {
            if (currentRemain > 0) {
                return currentRemain;
            }
            return Math.max(1, existingOrder.getQty());
        }

        if (currentRemain > 0) {
            return Math.min(requestedCancelQty, currentRemain);
        }
        return requestedCancelQty;
    }

    private String toDomesticOrdDvsn(PriceType priceType, String tif) {
        String normalizedTif = tif == null ? "DAY" : tif.trim().toUpperCase();
        if (priceType == PriceType.LIMIT) {
            return switch (normalizedTif) {
                case "IOC" -> "11";
                case "FOK" -> "12";
                default -> "00";
            };
        }

        return switch (normalizedTif) {
            case "IOC" -> "13";
            case "FOK" -> "14";
            default -> "01";
        };
    }

    private String toDomesticOrderPrice(OrderTicketRequest request) {
        if (request.priceType() == PriceType.MARKET) {
            return "0";
        }
        if (request.price() == null || request.price().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ApiException(1511, "지정가 주문은 가격이 필요합니다.");
        }
        return toPlainPrice(request.price());
    }

    private String toOverseasOrderPrice(OrderTicketRequest request) {
        if (request.price() == null || request.price().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ApiException(1511, "해외주식 지정가 주문은 가격이 필요합니다.");
        }
        return toPlainPrice(request.price());
    }

    private String toBondOrderPrice(OrderTicketRequest request) {
        if (request.price() == null || request.price().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ApiException(1511, "장내채권 지정가 주문은 가격이 필요합니다.");
        }
        return toPlainPrice(request.price());
    }

    private String toPlainPrice(BigDecimal price) {
        return price.setScale(4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private OrderSide toSide(JsonNode row) {
        String code = text(row, "sll_buy_dvsn_cd", "SLL_BUY_DVSN_CD");
        if ("01".equals(code)) {
            return OrderSide.SELL;
        }
        if ("02".equals(code)) {
            return OrderSide.BUY;
        }

        String name = text(row, "sll_buy_dvsn_cd_name");
        if (name.contains("매도")) {
            return OrderSide.SELL;
        }
        return OrderSide.BUY;
    }

    private ExchangeType toDomesticExchange(String exchangeCode) {
        if (exchangeCode == null) {
            return ExchangeType.KRX;
        }
        return switch (exchangeCode.toUpperCase()) {
            case "NXT" -> ExchangeType.NXT;
            case "SOR" -> ExchangeType.SOR;
            default -> ExchangeType.KRX;
        };
    }

    private PriceType toPriceType(String ordDvsn) {
        if (ordDvsn == null) {
            return PriceType.LIMIT;
        }
        return switch (ordDvsn) {
            case "01", "13", "14" -> PriceType.MARKET;
            default -> PriceType.LIMIT;
        };
    }

    private Instant parseOrderTime(String yyyymmdd, String hhmmss) {
        if (yyyymmdd != null && yyyymmdd.length() == 8) {
            String timePart = hhmmss == null ? "000000" : hhmmss;
            if (timePart.length() < 6) {
                timePart = String.format("%1$-6s", timePart).replace(' ', '0');
            }
            if (timePart.length() > 6) {
                timePart = timePart.substring(0, 6);
            }

            try {
                LocalDate date = LocalDate.parse(yyyymmdd, DateTimeFormatter.BASIC_ISO_DATE);
                LocalTime time = LocalTime.parse(timePart, DateTimeFormatter.ofPattern("HHmmss"));
                return LocalDateTime.of(date, time).atZone(KST).toInstant();
            } catch (DateTimeParseException ignored) {
                // fallback below
            }
        }
        return Instant.now();
    }

    private String today() {
        return LocalDate.now(KST).format(DateTimeFormatter.BASIC_ISO_DATE);
    }

    private String todayMinusDays(int days) {
        return LocalDate.now(KST).minusDays(days).format(DateTimeFormatter.BASIC_ISO_DATE);
    }

    private List<JsonNode> asArray(JsonNode node) {
        if (node == null || node.isNull()) {
            return List.of();
        }
        if (node.isArray()) {
            List<JsonNode> rows = new ArrayList<>();
            node.forEach(rows::add);
            return rows;
        }
        return List.of(node);
    }

    private JsonNode firstNode(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isArray()) {
            return node.isEmpty() ? null : node.get(0);
        }
        return node;
    }

    private String text(JsonNode node, String... keys) {
        if (node == null || keys == null) {
            return "";
        }
        for (String key : keys) {
            if (key == null || key.isBlank()) {
                continue;
            }
            JsonNode value = node.get(key);
            if (value != null && !value.isNull()) {
                String text = value.asText("").trim();
                if (!text.isBlank()) {
                    return text;
                }
            }
        }
        return "";
    }

    private long longValue(JsonNode node, String... keys) {
        String value = text(node, keys);
        if (value.isBlank()) {
            return 0L;
        }
        String normalized = value.replaceAll("[^0-9-]", "");
        if (normalized.isBlank() || "-".equals(normalized)) {
            return 0L;
        }
        try {
            return Long.parseLong(normalized);
        } catch (NumberFormatException ignored) {
            return 0L;
        }
    }

    private double doubleValue(JsonNode node, String... keys) {
        String value = text(node, keys);
        if (value.isBlank()) {
            return 0d;
        }
        String normalized = value.replaceAll("[^0-9.-]", "");
        if (normalized.isBlank() || "-".equals(normalized) || ".".equals(normalized)) {
            return 0d;
        }
        try {
            return Double.parseDouble(normalized);
        } catch (NumberFormatException ignored) {
            return 0d;
        }
    }

    private BigDecimal decimalValue(JsonNode node, String... keys) {
        String value = text(node, keys);
        if (value.isBlank()) {
            return BigDecimal.ZERO;
        }
        String normalized = value.replaceAll("[^0-9.-]", "");
        if (normalized.isBlank() || "-".equals(normalized) || ".".equals(normalized)) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(normalized).setScale(4, RoundingMode.HALF_UP);
        } catch (NumberFormatException ignored) {
            return BigDecimal.ZERO;
        }
    }

    private double round(double value) {
        return BigDecimal.valueOf(value).setScale(4, RoundingMode.HALF_UP).doubleValue();
    }

    public record BrokerOrderResult(String orderId, String brokerOrgNo, String brokerMessage) {
    }

    public record AccountSnapshot(AccountSummaryResponse summary, List<PositionSnapshotResponse> positions) {
    }

    private record DomesticAccountSnapshot(
        double cash,
        double totalAsset,
        double totalPnl,
        List<PositionSnapshotResponse> positions
    ) {
    }

    private record OverseasAccountSnapshot(
        List<PositionSnapshotResponse> positions,
        double evalAmount,
        double pnlAmount
    ) {
    }

    private record BondAccountSnapshot(
        List<PositionSnapshotResponse> positions,
        double evalAmount
    ) {
    }
}
