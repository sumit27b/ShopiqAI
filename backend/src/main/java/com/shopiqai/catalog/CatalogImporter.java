package com.shopiqai.catalog;

import com.shopiqai.catalog.entity.ListingEntity;
import com.shopiqai.catalog.entity.MatchFlagEntity;
import com.shopiqai.catalog.entity.ProductEntity;
import com.shopiqai.catalog.entity.ReviewEntity;
import com.shopiqai.catalog.repository.MatchFlagRepository;
import com.shopiqai.catalog.repository.ProductRepository;
import com.shopiqai.domain.Listing;
import com.shopiqai.matching.ProductMatcher;
import com.shopiqai.matching.ProductMatcher.Decision;
import com.shopiqai.matching.ProductMatcher.Identity;
import com.shopiqai.sources.RawListing;
import com.shopiqai.sources.SampleCatalogAdapter.SampleReview;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Writes sample listings and reviews into the catalogue, grouping listings into canonical products
 * with {@link ProductMatcher}. Runs only against an empty catalogue, so restarts are idempotent.
 */
@Service
public class CatalogImporter {

    private static final Logger log = LoggerFactory.getLogger(CatalogImporter.class);

    public record ImportSummary(int products, int listings, int reviews, int flags, boolean skipped) {}

    private final ProductRepository products;
    private final MatchFlagRepository flags;
    private final ProductMatcher matcher;

    public CatalogImporter(ProductRepository products, MatchFlagRepository flags, ProductMatcher matcher) {
        this.products = products;
        this.flags = flags;
        this.matcher = matcher;
    }

    @Transactional
    public ImportSummary importSample(List<RawListing> rows, List<SampleReview> reviews) {
        if (products.count() > 0) {
            return new ImportSummary(0, 0, 0, 0, true);
        }

        List<ProductEntity> created = new ArrayList<>();
        int flagCount = 0;
        for (RawListing row : rows) {
            Identity incoming = new Identity(row.brand(), row.model(), row.title());
            ProductEntity target = null;
            ProductEntity reviewPartner = null;
            String reviewReason = null;

            // Products are only ever matched within their own category.
            for (ProductEntity existing : created) {
                if (!existing.getCategory().equals(row.category())) {
                    continue;
                }
                ProductMatcher.MatchResult result = matcher.decide(identityOf(existing), incoming);
                if (result.decision() == Decision.MERGE) {
                    target = existing;
                    break;
                }
                if (result.decision() == Decision.REVIEW && reviewPartner == null) {
                    reviewPartner = existing;
                    reviewReason = result.reason();
                }
            }

            if (target == null) {
                target = new ProductEntity(row.category(), row.brand(), row.model(),
                        row.brand() + " " + row.model(), ProductMatcher.key(row.brand()),
                        ProductMatcher.key(row.model()));
                target.fillAttributesFrom(row.attributes());
                products.save(target);
                created.add(target);
                if (reviewPartner != null) {
                    flags.save(new MatchFlagEntity(target, reviewPartner, reviewReason));
                    flagCount++;
                }
            } else {
                target.fillAttributesFrom(row.attributes());
            }

            target.addListing(new ListingEntity(Listing.SAMPLE_SOURCE, row.sourceProductId(), row.title(),
                    row.price(), row.currency(), row.retrievedAt()));
        }

        int reviewCount = 0;
        for (SampleReview review : reviews) {
            Optional<ProductEntity> product = created.stream()
                    .filter(p -> p.getBrandKey().equals(ProductMatcher.key(review.brand()))
                            && p.getModelKey().equals(ProductMatcher.key(review.model())))
                    .findFirst();
            if (product.isEmpty()) {
                log.warn("Review for unknown product {} {} skipped", review.brand(), review.model());
                continue;
            }
            product.get().addReview(new ReviewEntity(Listing.SAMPLE_SOURCE, review.rating(), review.body()));
            reviewCount++;
        }

        products.flush();
        log.info("Imported {} products, {} listings, {} reviews, {} flags",
                created.size(), rows.size(), reviewCount, flagCount);
        return new ImportSummary(created.size(), rows.size(), reviewCount, flagCount, false);
    }

    private static Identity identityOf(ProductEntity product) {
        return new Identity(product.getBrand(), product.getModel(), product.getDisplayName());
    }
}
