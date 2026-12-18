package com.medj.ai_bank_statement_analyzer.rules.application;

import com.medj.ai_bank_statement_analyzer.rules.application.port.out.RuleStorePort;
import com.medj.ai_bank_statement_analyzer.rules.domain.SeedRule;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SeedRuleService {

    static final String LOCATION = "rules/seed-rules-fr.yml";

    private static final Logger log = LoggerFactory.getLogger(SeedRuleService.class);

    private final RuleStorePort store;

    SeedRuleService(RuleStorePort store) {
        this.store = store;
    }

    /**
     * Idempotent: running it twice changes nothing. Rules removed from the file are not deleted.
     */
    @Transactional
    public void loadFromClasspath() {
        try (InputStream in = new ClassPathResource(LOCATION).getInputStream()) {
            List<SeedRule> rules = SeedRuleParser.parse(in);
            rules.forEach(store::upsertGlobal);
            log.info("Loaded {} seed categorization rules", rules.size());
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + LOCATION, e);
        }
    }
}
