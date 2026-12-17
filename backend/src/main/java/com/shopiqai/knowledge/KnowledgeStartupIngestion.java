package com.shopiqai.knowledge;

import com.shopiqai.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Ingests the knowledge base at startup when enabled. A failure is logged rather than stopping the
 * app, so catalogue search still works while the assistant's evidence is missing.
 */
@Component
public class KnowledgeStartupIngestion implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(KnowledgeStartupIngestion.class);

    private final AppProperties properties;
    private final KnowledgeIngestionService ingestion;

    public KnowledgeStartupIngestion(AppProperties properties, KnowledgeIngestionService ingestion) {
        this.properties = properties;
        this.ingestion = ingestion;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.knowledge().ingestOnStartup()) {
            return;
        }
        try {
            ingestion.ingestAll();
        } catch (RuntimeException e) {
            log.error("Knowledge base ingestion failed; the assistant will have no evidence until it succeeds: {}",
                    e.getMessage());
        }
    }
}
