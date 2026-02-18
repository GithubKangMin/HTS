package com.stockhts.backend.controller;

import com.stockhts.backend.dto.layout.LayoutProfileRequest;
import com.stockhts.backend.dto.layout.LayoutProfileResponse;
import com.stockhts.backend.service.LayoutService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/layout")
public class LayoutController {

    private final LayoutService layoutService;

    public LayoutController(LayoutService layoutService) {
        this.layoutService = layoutService;
    }

    @PutMapping
    public LayoutProfileResponse upsert(@Valid @RequestBody LayoutProfileRequest request) {
        return layoutService.upsert(request);
    }
}
