package com.stockhts.backend.controller;

import com.stockhts.backend.dto.BaseResponse;
import com.stockhts.backend.dto.market.MarketSubscriptionRequest;
import com.stockhts.backend.dto.market.MarketSubscriptionResponse;
import com.stockhts.backend.service.MarketSubscriptionService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/market")
public class MarketController {

    private final MarketSubscriptionService marketSubscriptionService;

    public MarketController(MarketSubscriptionService marketSubscriptionService) {
        this.marketSubscriptionService = marketSubscriptionService;
    }

    @PostMapping("/subscribe")
    public BaseResponse subscribe(@Valid @RequestBody MarketSubscriptionRequest request) {
        marketSubscriptionService.subscribe(request.symbol(), request.exchange());
        return BaseResponse.ok("실시간 구독 등록 완료");
    }

    @PostMapping("/unsubscribe")
    public BaseResponse unsubscribe(@Valid @RequestBody MarketSubscriptionRequest request) {
        marketSubscriptionService.unsubscribe(request.symbol(), request.exchange());
        return BaseResponse.ok("실시간 구독 해제 완료");
    }

    @GetMapping("/subscriptions")
    public List<MarketSubscriptionResponse> subscriptions() {
        return marketSubscriptionService.list();
    }
}
