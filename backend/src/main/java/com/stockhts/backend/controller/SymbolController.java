package com.stockhts.backend.controller;

import com.stockhts.backend.dto.symbol.SymbolSearchItemResponse;
import com.stockhts.backend.dto.symbol.SymbolSearchResponse;
import com.stockhts.backend.service.SymbolCatalogService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/symbols")
public class SymbolController {

    private final SymbolCatalogService symbolCatalogService;

    public SymbolController(SymbolCatalogService symbolCatalogService) {
        this.symbolCatalogService = symbolCatalogService;
    }

    @GetMapping("/search")
    public SymbolSearchResponse search(
        @RequestParam(defaultValue = "") String query,
        @RequestParam(required = false) String assetClass,
        @RequestParam(defaultValue = "50") @Min(1) @Max(200) int limit
    ) {
        List<SymbolSearchItemResponse> rows = symbolCatalogService.search(query, assetClass, limit);
        return new SymbolSearchResponse(0, "OK", rows);
    }
}

