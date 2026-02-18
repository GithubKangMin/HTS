package com.stockhts.backend.controller;

import com.stockhts.backend.dto.order.*;
import com.stockhts.backend.entity.enums.OrderSide;
import com.stockhts.backend.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/order")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping("/buy")
    public OrderActionResponse buy(@Valid @RequestBody OrderTicketRequest request) {
        return orderService.placeOrder(new OrderTicketRequest(
            request.symbol(),
            OrderSide.BUY,
            request.qty(),
            request.priceType(),
            request.price(),
            request.exchange(),
            request.tif(),
            request.clientOrderId(),
            request.confirmAccepted()
        ));
    }

    @PostMapping("/sell")
    public OrderActionResponse sell(@Valid @RequestBody OrderTicketRequest request) {
        return orderService.placeOrder(new OrderTicketRequest(
            request.symbol(),
            OrderSide.SELL,
            request.qty(),
            request.priceType(),
            request.price(),
            request.exchange(),
            request.tif(),
            request.clientOrderId(),
            request.confirmAccepted()
        ));
    }

    @PostMapping("/modify")
    public OrderActionResponse modify(@Valid @RequestBody OrderModifyRequest request) {
        return orderService.modifyOrder(request);
    }

    @PostMapping("/cancel")
    public OrderActionResponse cancel(@Valid @RequestBody OrderCancelRequest request) {
        return orderService.cancelOrder(request);
    }

    @GetMapping("/open")
    public List<OrderSnapshotResponse> openOrders() {
        return orderService.openOrders();
    }

    @GetMapping("/fills")
    public List<FillSnapshotResponse> fills() {
        return orderService.fills();
    }
}
