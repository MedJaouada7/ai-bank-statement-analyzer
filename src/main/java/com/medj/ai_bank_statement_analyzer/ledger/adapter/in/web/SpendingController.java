package com.medj.ai_bank_statement_analyzer.ledger.adapter.in.web;

import com.medj.ai_bank_statement_analyzer.governance.CurrentUser;
import com.medj.ai_bank_statement_analyzer.ledger.SpendingApi;
import com.medj.ai_bank_statement_analyzer.ledger.SpendingApi.PeriodComparison;
import com.medj.ai_bank_statement_analyzer.ledger.SpendingApi.SpendingSummary;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/accounts/{accountId}/spending")
class SpendingController {

    private final SpendingApi spending;
    private final CurrentUser currentUser;

    SpendingController(SpendingApi spending, CurrentUser currentUser) {
        this.spending = spending;
        this.currentUser = currentUser;
    }

    @GetMapping("/summary")
    SpendingSummary summary(
            @PathVariable long accountId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                    LocalDate to) {
        return spending.summarize(currentUser.id(), accountId, from, to);
    }

    @GetMapping("/compare")
    PeriodComparison compare(
            @PathVariable long accountId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromA,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toA,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromB,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toB) {
        return spending.compare(currentUser.id(), accountId, fromA, toA, fromB, toB);
    }
}
