package com.shopiqai.catalog;

import com.shopiqai.catalog.CatalogImporter.ImportSummary;
import com.shopiqai.config.AppProperties;
import com.shopiqai.sources.SampleCatalogAdapter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Loads the sample catalogue at startup when {@code app.catalog.seed-on-startup} is enabled. */
@Component
public class CatalogSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CatalogSeeder.class);

    private final AppProperties properties;
    private final SampleCatalogAdapter sampleSource;
    private final CatalogImporter importer;

    public CatalogSeeder(AppProperties properties, SampleCatalogAdapter sampleSource, CatalogImporter importer) {
        this.properties = properties;
        this.sampleSource = sampleSource;
        this.importer = importer;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!properties.catalog().seedOnStartup()) {
            log.info("Catalogue seeding disabled (app.catalog.seed-on-startup=false)");
            return;
        }
        ImportSummary summary = importer.importSample(
                sampleSource.fetch(""),
                sampleSource.readReviews());
        if (summary.skipped()) {
            log.info("Catalogue already populated; skipping sample import");
        }
    }
}
