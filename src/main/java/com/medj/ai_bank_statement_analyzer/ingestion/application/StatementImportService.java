package com.medj.ai_bank_statement_analyzer.ingestion.application;

import com.medj.ai_bank_statement_analyzer.ingestion.application.port.out.PdfTextExtractorPort;
import com.medj.ai_bank_statement_analyzer.ingestion.domain.ImportReport;
import com.medj.ai_bank_statement_analyzer.ingestion.domain.ParsedStatement;
import com.medj.ai_bank_statement_analyzer.ingestion.domain.Reconciler;
import com.medj.ai_bank_statement_analyzer.ingestion.domain.StatementLayoutProfile;
import com.medj.ai_bank_statement_analyzer.ingestion.domain.StatementTableParser;
import com.medj.ai_bank_statement_analyzer.ledger.LedgerApi;
import com.medj.ai_bank_statement_analyzer.ledger.NewTransaction;
import com.medj.ai_bank_statement_analyzer.ledger.StatementImport;
import com.medj.ai_bank_statement_analyzer.ledger.StatementImportResult;
import com.medj.ai_bank_statement_analyzer.shared.error.ConflictException;
import com.medj.ai_bank_statement_analyzer.shared.identity.UserId;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import org.springframework.stereotype.Service;

/** Service for importing bank statement PDFs. */
@Service
public class StatementImportService {

    private final LedgerApi ledger;
    private final PdfTextExtractorPort extractor;
    private final StatementTableParser parser =
            new StatementTableParser(StatementLayoutProfile.FRENCH_STANDARD);

    StatementImportService(LedgerApi ledger, PdfTextExtractorPort extractor) {
        this.ledger = ledger;
        this.extractor = extractor;
    }

    public ImportReport importPdf(UserId owner, long accountId, String fileName, byte[] content) {
        ledger.getAccount(owner, accountId); // NotFoundException if not the owner's
        String hash = sha256(content);
        ledger.findStatementByHash(owner, accountId, hash)
                .ifPresent(
                        existing -> {
                            throw new ConflictException(
                                    "This file was already imported as statement %d"
                                            .formatted(existing.id()));
                        });

        ParsedStatement parsed = parser.parse(extractor.extract(content));

        if (!parsed.issues().isEmpty()) {
            long id =
                    ledger.recordFailedStatement(
                            owner, accountId, fileName, hash, null, parsed.issues().size());
            return new ImportReport(
                    id, "FAILED", null, null, 0, 0, parsed.issues().size(), parsed.issues());
        }
        Reconciler.Result check = Reconciler.reconcile(parsed);
        if (!check.verified()) {
            long id = ledger.recordFailedStatement(owner, accountId, fileName, hash, "MISMATCH", 0);
            return new ImportReport(
                    id, "FAILED", "MISMATCH", check.difference(), 0, 0, 0, List.of());
        }
        StatementImportResult result =
                ledger.importStatement(
                        owner,
                        accountId,
                        new StatementImport(
                                fileName,
                                hash,
                                parsed.periodStart(),
                                parsed.periodEnd(),
                                parsed.openingBalance(),
                                parsed.closingBalance(),
                                "VERIFIED",
                                parsed.transactions().stream()
                                        .map(
                                                t ->
                                                        new NewTransaction(
                                                                t.date(),
                                                                t.amount(),
                                                                t.description()))
                                        .toList()));
        return new ImportReport(
                result.statementId(),
                "COMPLETED",
                "VERIFIED",
                BigDecimal.ZERO,
                result.imported(),
                result.duplicates(),
                0,
                List.of());
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
