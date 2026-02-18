package com.stockhts.backend.controller;

import com.stockhts.backend.dto.condition.ConditionActionResponse;
import com.stockhts.backend.dto.condition.ConditionListResponse;
import com.stockhts.backend.dto.condition.ConditionSubscribeRequest;
import com.stockhts.backend.service.ConditionService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/condition")
public class ConditionController {

    private final ConditionService conditionService;

    public ConditionController(ConditionService conditionService) {
        this.conditionService = conditionService;
    }

    @GetMapping("/list")
    public ConditionListResponse list() {
        return conditionService.list();
    }

    @PostMapping("/subscribe")
    public ConditionActionResponse subscribe(@Valid @RequestBody ConditionSubscribeRequest request) {
        return conditionService.subscribe(request.seq());
    }

    @PostMapping("/unsubscribe")
    public ConditionActionResponse unsubscribe(@Valid @RequestBody ConditionSubscribeRequest request) {
        return conditionService.unsubscribe(request.seq());
    }
}
