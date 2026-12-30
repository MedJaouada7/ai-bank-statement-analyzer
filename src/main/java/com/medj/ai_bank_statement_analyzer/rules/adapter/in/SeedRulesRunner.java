package com.medj.ai_bank_statement_analyzer.rules.adapter.in;

import com.medj.ai_bank_statement_analyzer.rules.application.SeedRuleService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(10)
class SeedRulesRunner implements ApplicationRunner {

    private final SeedRuleService seedRules;

    SeedRulesRunner(SeedRuleService seedRules) {
        this.seedRules = seedRules;
    }

    @Override
    public void run(ApplicationArguments args) {
        seedRules.loadFromClasspath();
    }
}
