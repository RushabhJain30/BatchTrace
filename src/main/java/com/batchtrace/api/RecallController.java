package com.batchtrace.api;

import com.batchtrace.service.RecallService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/recalls")
public class RecallController {
    private final RecallService recallService;

    public RecallController(RecallService recallService) {
        this.recallService = recallService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RecallView activate(@Valid @RequestBody RecallRequest request) {
        return recallService.activate(request);
    }

    @GetMapping("/{recallId}")
    public RecallView recall(@PathVariable Long recallId) {
        return recallService.getRecall(recallId);
    }

    @GetMapping("/batch/{batchCode}")
    public RecallView recallForBatch(@PathVariable String batchCode) {
        return recallService.getRecallForBatch(batchCode);
    }
}
