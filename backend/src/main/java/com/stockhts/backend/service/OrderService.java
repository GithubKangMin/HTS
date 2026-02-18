package com.stockhts.backend.service;

import com.stockhts.backend.dto.order.FillSnapshotResponse;
import com.stockhts.backend.dto.order.OrderActionResponse;
import com.stockhts.backend.dto.order.OrderCancelRequest;
import com.stockhts.backend.dto.order.OrderModifyRequest;
import com.stockhts.backend.dto.order.OrderSnapshotResponse;
import com.stockhts.backend.dto.order.OrderTicketRequest;
import com.stockhts.backend.dto.account.PositionSnapshotResponse;
import com.stockhts.backend.entity.OrderEntity;
import com.stockhts.backend.entity.OrderEventEntity;
import com.stockhts.backend.entity.RiskPolicyEntity;
import com.stockhts.backend.entity.enums.OrderSide;
import com.stockhts.backend.entity.enums.OrderStatus;
import com.stockhts.backend.entity.enums.PriceType;
import com.stockhts.backend.exception.ApiException;
import com.stockhts.backend.repository.OrderEventRepository;
import com.stockhts.backend.repository.OrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final OrderEventRepository orderEventRepository;
    private final RiskPolicyService riskPolicyService;
    private final AccountService accountService;
    private final SessionService sessionService;
    private final KisBrokerService kisBrokerService;
    private final AlertService alertService;
    private final WebSocketPublishService wsPublisher;
    private final AuditLogService auditLogService;

    public OrderService(
        OrderRepository orderRepository,
        OrderEventRepository orderEventRepository,
        RiskPolicyService riskPolicyService,
        AccountService accountService,
        SessionService sessionService,
        KisBrokerService kisBrokerService,
        AlertService alertService,
        WebSocketPublishService wsPublisher,
        AuditLogService auditLogService
    ) {
        this.orderRepository = orderRepository;
        this.orderEventRepository = orderEventRepository;
        this.riskPolicyService = riskPolicyService;
        this.accountService = accountService;
        this.sessionService = sessionService;
        this.kisBrokerService = kisBrokerService;
        this.alertService = alertService;
        this.wsPublisher = wsPublisher;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public OrderActionResponse placeOrder(OrderTicketRequest request) {
        KisSessionContext session = requireSessionContext();
        RiskPolicyEntity policy = riskPolicyService.load();
        validateRiskCommon(policy, request.confirmAccepted());

        Optional<OrderEntity> existing = orderRepository.findByClientOrderId(request.clientOrderId());
        if (existing.isPresent()) {
            OrderEntity duplicated = existing.get();
            return new OrderActionResponse(0, "Idempotent hit", duplicated.getOrderId(), duplicated.getStatus().name());
        }

        BigDecimal riskPrice = resolveRiskPrice(request.priceType(), request.price());
        double orderAmount = riskPrice.multiply(BigDecimal.valueOf(request.qty())).doubleValue();
        validateOrderAmount(policy, orderAmount);
        validatePositionLimit(policy, orderAmount);
        if (request.side() == OrderSide.SELL) {
            validateSellQuantity(request.symbol(), request.qty());
        }

        KisBrokerService.BrokerOrderResult broker = kisBrokerService.placeOrder(session, request);
        Instant now = Instant.now();

        OrderEntity order = new OrderEntity();
        order.setOrderId(broker.orderId());
        order.setClientOrderId(request.clientOrderId());
        order.setSymbol(request.symbol());
        order.setSide(request.side());
        order.setQty(request.qty());
        order.setFilledQty(0L);
        order.setRemainQty(request.qty());
        order.setAvgPrice(BigDecimal.ZERO);
        order.setLimitPrice(request.price());
        order.setPriceType(request.priceType());
        order.setExchange(request.exchange());
        order.setStatus(OrderStatus.RECEIVED);
        order.setTif(request.tif());
        order.setOrderTime(now);
        order.setReason(broker.brokerMessage());
        order.setBrokerOrgNo(broker.brokerOrgNo());
        orderRepository.save(order);

        persistOrderEvent(order, "Order accepted by broker", now);
        wsPublisher.publishOrder("ORDER_EVENT", "주문접수", order.getSymbol(), Map.of(
            "orderId", order.getOrderId(),
            "status", order.getStatus().name(),
            "filledQty", order.getFilledQty(),
            "remainQty", order.getRemainQty(),
            "avgPrice", order.getAvgPrice(),
            "side", order.getSide().name()
        ));

        alertService.push("APP", "INFO", "Order accepted: " + order.getOrderId() + " " + order.getSymbol());
        auditLogService.log("ORDER", "PLACE", order.getOrderId());

        return new OrderActionResponse(0, "Order accepted", order.getOrderId(), order.getStatus().name());
    }

    @Transactional
    public OrderActionResponse modifyOrder(OrderModifyRequest request) {
        KisSessionContext session = requireSessionContext();
        RiskPolicyEntity policy = riskPolicyService.load();
        validateRiskCommon(policy, request.confirmAccepted());

        OrderEntity order = orderRepository.findByOrderId(request.orderId())
            .orElseThrow(() -> new ApiException(1902, "Order not found"));

        KisBrokerService.BrokerOrderResult broker = kisBrokerService.modifyOrder(session, order, request);

        if (broker.orderId() != null && !broker.orderId().isBlank() && !broker.orderId().equals(order.getOrderId())) {
            order.setOrderId(broker.orderId());
        }
        order.setQty(request.qty());
        order.setLimitPrice(request.price());
        order.setStatus(OrderStatus.MODIFIED);
        order.setReason(broker.brokerMessage().isBlank() ? "Modified by user" : broker.brokerMessage());
        order.setRemainQty(Math.max(0, request.qty() - order.getFilledQty()));
        orderRepository.save(order);

        persistOrderEvent(order, "Order modified", Instant.now());
        wsPublisher.publishOrder("ORDER_EVENT", "주문정정", order.getSymbol(), Map.of(
            "orderId", order.getOrderId(),
            "status", order.getStatus().name(),
            "qty", order.getQty(),
            "price", order.getLimitPrice()
        ));

        alertService.push("APP", "WARN", "Order modified: " + order.getOrderId());
        auditLogService.log("ORDER", "MODIFY", order.getOrderId());
        return new OrderActionResponse(0, "Order modified", order.getOrderId(), order.getStatus().name());
    }

    @Transactional
    public OrderActionResponse cancelOrder(OrderCancelRequest request) {
        KisSessionContext session = requireSessionContext();
        RiskPolicyEntity policy = riskPolicyService.load();
        validateRiskCommon(policy, request.confirmAccepted());

        OrderEntity order = orderRepository.findByOrderId(request.orderId())
            .orElseThrow(() -> new ApiException(1902, "Order not found"));

        long cancelQty = request.cancelQty() == 0 ? order.getRemainQty() : request.cancelQty();
        if (cancelQty <= 0) {
            cancelQty = Math.max(1, order.getQty() - order.getFilledQty());
        }

        KisBrokerService.BrokerOrderResult broker = kisBrokerService.cancelOrder(session, order, request);

        order.setRemainQty(Math.max(0, order.getRemainQty() - cancelQty));
        order.setStatus(OrderStatus.CANCELED);
        order.setReason(broker.brokerMessage().isBlank() ? "Canceled by user" : broker.brokerMessage());
        orderRepository.save(order);

        persistOrderEvent(order, "Order canceled", Instant.now());
        wsPublisher.publishOrder("ORDER_EVENT", "주문취소", order.getSymbol(), Map.of(
            "orderId", order.getOrderId(),
            "status", order.getStatus().name(),
            "remainQty", order.getRemainQty()
        ));

        alertService.push("APP", "WARN", "Order canceled: " + order.getOrderId());
        auditLogService.log("ORDER", "CANCEL", order.getOrderId());
        return new OrderActionResponse(0, "Order canceled", order.getOrderId(), order.getStatus().name());
    }

    public List<OrderSnapshotResponse> openOrders() {
        KisSessionContext session = requireSessionContext();
        try {
            return kisBrokerService.loadOpenOrders(session);
        } catch (ApiException ex) {
            if (ex.getCode() == 1700 || ex.getCode() == 1999) {
                return orderRepository.findTop100ByStatusInOrderByOrderTimeDesc(List.of(
                    OrderStatus.RECEIVED,
                    OrderStatus.PARTIAL,
                    OrderStatus.MODIFIED
                )).stream().map(this::toOrderSnapshot).toList();
            }
            throw ex;
        }
    }

    public List<FillSnapshotResponse> fills() {
        KisSessionContext session = requireSessionContext();
        return kisBrokerService.loadFills(session);
    }

    private OrderSnapshotResponse toOrderSnapshot(OrderEntity order) {
        return new OrderSnapshotResponse(
            order.getOrderId(),
            order.getClientOrderId(),
            order.getSymbol(),
            order.getSide(),
            order.getQty(),
            order.getFilledQty(),
            order.getRemainQty(),
            order.getAvgPrice(),
            order.getLimitPrice(),
            order.getPriceType(),
            order.getExchange(),
            order.getStatus(),
            order.getReason(),
            order.getOrderTime()
        );
    }

    private void validateRiskCommon(RiskPolicyEntity policy, boolean confirmAccepted) {
        if (policy.isKillSwitch()) {
            throw new ApiException(1700, "Kill switch enabled");
        }
        if (policy.isRequireConfirm() && !confirmAccepted) {
            throw new ApiException(1511, "Order confirm is required");
        }
    }

    private void validateOrderAmount(RiskPolicyEntity policy, double orderAmount) {
        if (orderAmount > policy.getMaxOrderAmount()) {
            throw new ApiException(1700, "Order amount exceeds maxOrderAmount");
        }
    }

    private void validatePositionLimit(RiskPolicyEntity policy, double orderAmount) {
        double estimatedAsset = accountService.estimatedAsset();
        double limit = estimatedAsset * (policy.getMaxPositionPct() / 100.0);
        if (limit > 0 && orderAmount > limit) {
            throw new ApiException(1700, "Order amount exceeds maxPositionPct limit");
        }
    }

    private void validateSellQuantity(String symbol, long orderQty) {
        long tradableQty = accountService.positions().stream()
            .filter(row -> row.symbol().equals(symbol))
            .mapToLong(PositionSnapshotResponse::tradableQty)
            .findFirst()
            .orElse(0L);

        if (orderQty > tradableQty) {
            throw new ApiException(1517, "Sell quantity exceeds tradable quantity");
        }
    }

    private BigDecimal resolveRiskPrice(PriceType priceType, BigDecimal requestPrice) {
        if (priceType == PriceType.LIMIT) {
            if (requestPrice == null || requestPrice.compareTo(BigDecimal.ZERO) <= 0) {
                throw new ApiException(1511, "Limit order requires positive price");
            }
            return requestPrice;
        }
        if (requestPrice != null && requestPrice.compareTo(BigDecimal.ZERO) > 0) {
            return requestPrice;
        }
        return BigDecimal.valueOf(70_000);
    }

    private void persistOrderEvent(OrderEntity order, String reason, Instant now) {
        OrderEventEntity event = new OrderEventEntity();
        event.setOrderId(order.getOrderId());
        event.setStatus(order.getStatus());
        event.setFilledQty(order.getFilledQty());
        event.setRemainQty(order.getRemainQty());
        event.setAvgPrice(order.getAvgPrice());
        event.setReason(reason);
        event.setEventTime(now);
        orderEventRepository.save(event);
    }

    private KisSessionContext requireSessionContext() {
        return sessionService.requireSessionContext();
    }
}
