package com.shopiqai.web;

import com.shopiqai.knowledge.KnowledgeIngestionService;
import com.shopiqai.knowledge.KnowledgeIngestionService.IngestResult;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Knowledge-base ingestion (FR-12). There is no login in this single-user local app; the endpoint is
 * intended for localhost only, so do not expose the port beyond your machine.
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final KnowledgeIngestionService ingestion;

    public AdminController(KnowledgeIngestionService ingestion) {
        this.ingestion = ingestion;
    }

    @PostMapping("/ingest")
    public IngestResult ingest() {
        return ingestion.ingestAll();
    }
}
