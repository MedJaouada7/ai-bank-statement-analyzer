package com.medj.ai_bank_statement_analyzer.ingestion.adapter.in.web;

import com.medj.ai_bank_statement_analyzer.governance.CurrentUser;
import com.medj.ai_bank_statement_analyzer.ingestion.application.StatementImportService;
import com.medj.ai_bank_statement_analyzer.ingestion.domain.ImportReport;
import com.medj.ai_bank_statement_analyzer.shared.error.BusinessRuleException;
import java.io.IOException;
import java.nio.file.Paths;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Controller for handling statement import requests. */
@RestController
@RequestMapping("/api/v1/accounts/{accountId}/statements")
class StatementController {

    private final StatementImportService service;
    private final CurrentUser currentUser;

    StatementController(StatementImportService service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ResponseEntity<ImportReport> upload(
            @PathVariable long accountId, @RequestParam("file") MultipartFile file)
            throws IOException {
        if (file.isEmpty()) {
            throw new BusinessRuleException("The uploaded file is empty");
        }
        String name =
                Paths.get(Objects.requireNonNullElse(file.getOriginalFilename(), "statement.pdf"))
                        .getFileName()
                        .toString();
        ImportReport report =
                service.importPdf(
                        currentUser.id(),
                        accountId,
                        name.substring(0, Math.min(255, name.length())),
                        file.getBytes());
        return ResponseEntity.status(
                        "COMPLETED".equals(report.status())
                                ? HttpStatus.CREATED
                                : HttpStatusCode.valueOf(422))
                .body(report);
    }
}
