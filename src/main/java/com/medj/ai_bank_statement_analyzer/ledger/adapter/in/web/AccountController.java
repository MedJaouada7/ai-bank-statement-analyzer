package com.medj.ai_bank_statement_analyzer.ledger.adapter.in.web;

import com.medj.ai_bank_statement_analyzer.governance.CurrentUser;
import com.medj.ai_bank_statement_analyzer.ledger.AccountView;
import com.medj.ai_bank_statement_analyzer.ledger.LedgerApi;
import com.medj.ai_bank_statement_analyzer.ledger.TransactionView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Controller for managing accounts. */
@RestController
@RequestMapping("/api/v1/accounts")
class AccountController {

    record CreateAccountRequest(
            @NotBlank @Size(max = 100) String bankName,
            @NotBlank @Pattern(regexp = "[A-Za-z]{3}") String currency) {}

    private final LedgerApi ledger;
    private final CurrentUser currentUser;

    AccountController(LedgerApi ledger, CurrentUser currentUser) {
        this.ledger = ledger;
        this.currentUser = currentUser;
    }

    /** Creates a new account. */
    @PostMapping
    ResponseEntity<AccountView> create(@Valid @RequestBody CreateAccountRequest request) {
        AccountView created =
                ledger.createAccount(currentUser.id(), request.bankName(), request.currency());
        return ResponseEntity.created(URI.create("/api/v1/accounts/" + created.id())).body(created);
    }

    /** Lists all accounts for the current user. */
    @GetMapping
    List<AccountView> list() {
        return ledger.listAccounts(currentUser.id());
    }

    /** Lists transactions of a specific account. */
    @GetMapping("/{accountId}/transactions")
    List<TransactionView> transactions(
            @PathVariable long accountId, @RequestParam(defaultValue = "50") int limit) {
        return ledger.listTransactions(currentUser.id(), accountId, limit);
    }
}
