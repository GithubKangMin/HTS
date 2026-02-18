package com.stockhts.backend.service;

import com.stockhts.backend.dto.account.AccountSummaryResponse;
import com.stockhts.backend.dto.account.PositionSnapshotResponse;
import com.stockhts.backend.entity.BalanceSnapshotEntity;
import com.stockhts.backend.entity.PositionSnapshotEntity;
import com.stockhts.backend.entity.enums.ExchangeType;
import com.stockhts.backend.repository.BalanceSnapshotRepository;
import com.stockhts.backend.repository.PositionSnapshotRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class AccountService {

    private static final Duration REMOTE_CACHE_TTL = Duration.ofSeconds(2);

    private final BalanceSnapshotRepository balanceRepository;
    private final PositionSnapshotRepository positionRepository;
    private final SessionService sessionService;
    private final KisBrokerService kisBrokerService;

    private final AtomicReference<CachedAccount> accountCache = new AtomicReference<>(null);

    public AccountService(
        BalanceSnapshotRepository balanceRepository,
        PositionSnapshotRepository positionRepository,
        SessionService sessionService,
        KisBrokerService kisBrokerService
    ) {
        this.balanceRepository = balanceRepository;
        this.positionRepository = positionRepository;
        this.sessionService = sessionService;
        this.kisBrokerService = kisBrokerService;
    }

    @PostConstruct
    public void seed() {
        if (balanceRepository.count() == 0) {
            BalanceSnapshotEntity balance = new BalanceSnapshotEntity();
            balance.setCash(120_000_000d);
            balance.setTotalAsset(120_000_000d);
            balance.setTotalPnl(0d);
            balance.setCreatedAt(Instant.now());
            balanceRepository.save(balance);
        }
    }

    @Transactional
    public AccountSummaryResponse summary() {
        if (!sessionService.isTokenActive()) {
            return summaryFromLocal();
        }

        KisBrokerService.AccountSnapshot snapshot = loadRemoteAccountCached();
        persistSnapshot(snapshot);
        return snapshot.summary();
    }

    @Transactional
    public List<PositionSnapshotResponse> positions() {
        if (!sessionService.isTokenActive()) {
            return positionsFromLocal();
        }

        KisBrokerService.AccountSnapshot snapshot = loadRemoteAccountCached();
        persistSnapshot(snapshot);
        return snapshot.positions();
    }

    public double estimatedAsset() {
        if (!sessionService.isTokenActive()) {
            return balanceRepository.findTopByOrderByCreatedAtDesc()
                .map(BalanceSnapshotEntity::getTotalAsset)
                .orElse(0d);
        }

        return loadRemoteAccountCached().summary().totalAsset();
    }

    private KisBrokerService.AccountSnapshot loadRemoteAccountCached() {
        CachedAccount cached = accountCache.get();
        Instant now = Instant.now();
        if (cached != null && cached.fetchedAt().plus(REMOTE_CACHE_TTL).isAfter(now)) {
            return cached.snapshot();
        }

        KisBrokerService.AccountSnapshot fresh = kisBrokerService.loadAccount(sessionService.requireSessionContext());
        accountCache.set(new CachedAccount(now, fresh));
        return fresh;
    }

    private AccountSummaryResponse summaryFromLocal() {
        BalanceSnapshotEntity balance = balanceRepository.findTopByOrderByCreatedAtDesc().orElseThrow();
        double rate = balance.getTotalAsset() == 0 ? 0 : (balance.getTotalPnl() / balance.getTotalAsset()) * 100;
        return new AccountSummaryResponse(0, "OK", balance.getCash(), balance.getTotalAsset(), balance.getTotalPnl(), rate);
    }

    private List<PositionSnapshotResponse> positionsFromLocal() {
        List<PositionSnapshotEntity> rows = positionRepository.findTop200ByOrderByCreatedAtDesc();
        if (rows.isEmpty()) {
            return List.of();
        }
        Instant latest = rows.get(0).getCreatedAt();
        return positionRepository.findByCreatedAtEqualsOrderBySymbolAsc(latest).stream()
            .map(p -> new PositionSnapshotResponse(
                p.getSymbol(),
                p.getName(),
                p.getExchange() == null ? ExchangeType.KRX : p.getExchange(),
                p.getQty(),
                p.getTradableQty(),
                p.getAvgCost(),
                p.getPnl(),
                p.getPnlRate()
            )).toList();
    }

    private void persistSnapshot(KisBrokerService.AccountSnapshot snapshot) {
        Instant now = Instant.now();

        BalanceSnapshotEntity balance = new BalanceSnapshotEntity();
        balance.setCash(snapshot.summary().cash());
        balance.setTotalAsset(snapshot.summary().totalAsset());
        balance.setTotalPnl(snapshot.summary().totalPnl());
        balance.setCreatedAt(now);
        balanceRepository.save(balance);

        List<PositionSnapshotEntity> entities = new ArrayList<>();
        for (PositionSnapshotResponse row : snapshot.positions()) {
            PositionSnapshotEntity entity = new PositionSnapshotEntity();
            entity.setSymbol(row.symbol());
            entity.setName(row.name());
            entity.setExchange(row.exchange());
            entity.setQty(row.qty());
            entity.setTradableQty(row.tradableQty());
            entity.setAvgCost(row.avgCost());
            entity.setPnl(row.pnl());
            entity.setPnlRate(row.pnlRate());
            entity.setCreatedAt(now);
            entities.add(entity);
        }
        if (!entities.isEmpty()) {
            positionRepository.saveAll(entities);
        }
    }

    private record CachedAccount(Instant fetchedAt, KisBrokerService.AccountSnapshot snapshot) {
    }
}
