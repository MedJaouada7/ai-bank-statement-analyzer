package com.medj.ai_bank_statement_analyzer.enrichment.adapter.out.ledger;

import com.medj.ai_bank_statement_analyzer.enrichment.domain.DescriptorNormalizer;
import com.medj.ai_bank_statement_analyzer.ledger.DescriptionNormalizerPort;
import org.springframework.stereotype.Component;

@Component
class EnrichmentDescriptionNormalizer implements DescriptionNormalizerPort {

    private final DescriptorNormalizer normalizer = new DescriptorNormalizer();

    @Override
    public String normalize(String rawDescription) {
        return normalizer.normalize(rawDescription).key();
    }

    @Override
    public int version() {
        return DescriptorNormalizer.VERSION;
    }
}
