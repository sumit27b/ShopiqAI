package com.shopiqai.catalog;

import com.shopiqai.catalog.entity.ListingEntity;
import com.shopiqai.catalog.entity.MatchFlagEntity;
import com.shopiqai.catalog.entity.ProductEntity;
import com.shopiqai.catalog.repository.MatchFlagRepository;
import com.shopiqai.catalog.repository.ProductRepository;
import com.shopiqai.config.AppProperties;
import com.shopiqai.config.CategoryFileLoader;
import com.shopiqai.domain.CategoryRegistry;
import com.shopiqai.matching.ProductMatcher;
import com.shopiqai.sources.RawListing;
import com.shopiqai.sources.SampleCatalogAdapter;
import com.shopiqai.sources.SampleCatalogAdapter.SampleReview;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.shopiqai.support.Fixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CatalogImporterTest {

    @Mock ProductRepository products;
    @Mock MatchFlagRepository flags;

    private final List<ProductEntity> saved = new ArrayList<>();

    private CatalogImporter importer() {
        when(products.count()).thenReturn(0L);
        when(products.save(any(ProductEntity.class))).thenAnswer(invocation -> {
            ProductEntity p = invocation.getArgument(0);
            saved.add(p);
            return p;
        });
        return new CatalogImporter(products, flags, new ProductMatcher(0.5));
    }

    private static RawListing row(String id, String brand, String model, String title, String price) {
        return inCategory("headphones", id, brand, model, title, price);
    }

    private static RawListing inCategory(String category, String id, String brand, String model, String title,
                                         String price) {
        return new RawListing(id, category, brand, model, title, new BigDecimal(price), "INR", NOW, Map.of());
    }

    @Test
    void duplicateListingsOfOneModelBecomeOneProductWithTwoListings() {
        var importer = importer();

        importer.importSample(List.of(
                row("SP-001", "Sonaro", "Pulse X3", "Sonaro Pulse X3 Wireless ANC Headphones", "4999"),
                row("SP-002", "Sonaro", "Pulse X3", "Sonaro Pulse X3 Bluetooth Over-Ear Headset", "5299")),
                List.of());

        assertThat(saved).hasSize(1);
        assertThat(saved.get(0).getListings()).hasSize(2);
        assertThat(saved.get(0).getCategory()).isEqualTo("headphones");
    }

    @Test
    void similarTitleButDifferentModelStaysAsSeparateProductsWithAFlag() {
        var importer = importer();

        var summary = importer.importSample(List.of(
                row("SP-001", "Sonaro", "Pulse X3", "Sonaro Pulse X3 Wireless Headphones", "4999"),
                row("SP-003", "Sonaro", "Pulse X4", "Sonaro Pulse X4 Wireless Headphones", "6999")),
                List.of());

        assertThat(saved).hasSize(2);
        assertThat(summary.flags()).isEqualTo(1);
        ArgumentCaptor<MatchFlagEntity> flag = ArgumentCaptor.forClass(MatchFlagEntity.class);
        verify(flags).save(flag.capture());
        assertThat(flag.getValue().getReason()).contains("kept separate");
    }

    @Test
    void sameBrandAndModelInTwoCategoriesIsNeverMerged() {
        var importer = importer();

        importer.importSample(List.of(
                row("SP-001", "Sonaro", "Pulse X3", "Sonaro Pulse X3 Wireless ANC Headphones", "4999"),
                inCategory("speakers", "SK-001", "Sonaro", "Pulse X3", "Sonaro Pulse X3 Speaker", "2999")),
                List.of());

        assertThat(saved).hasSize(2);
        assertThat(saved).extracting(ProductEntity::getCategory).containsExactly("headphones", "speakers");
    }

    @Test
    void reviewsAttachToTheMatchingProductByBrandAndModel() {
        var importer = importer();

        importer.importSample(
                List.of(row("TK-301", "Trekka", "Commute ANC", "Trekka Commute ANC Wireless Headphones", "3999")),
                List.of(new SampleReview("Trekka", "Commute ANC", 5, "Great battery.")));

        assertThat(saved.get(0).getReviews()).hasSize(1);
    }

    @Test
    void nonEmptyCatalogIsNotReimported() {
        when(products.count()).thenReturn(12L);
        var importer = new CatalogImporter(products, flags, new ProductMatcher(0.5));

        var summary = importer.importSample(
                List.of(row("X", "Sonaro", "Pulse X3", "Sonaro Pulse X3", "1000")), List.of());

        assertThat(summary.skipped()).isTrue();
        verify(products, never()).save(any());
    }

    @Test
    void sampleDataFilesLoadAndMatchTheDocumentedShape() {
        var props = new AppProperties("../data", null, null, null, null, null, null);
        CategoryRegistry categories = CategoryFileLoader.load(Path.of("../data/categories.json"));
        var adapter = new SampleCatalogAdapter(props, categories);

        List<RawListing> rows = adapter.fetch("");
        List<SampleReview> reviews = adapter.readReviews();

        assertThat(rows).isNotEmpty();
        assertThat(rows).allSatisfy(r -> assertThat(r.currency()).isEqualTo("INR"));
        assertThat(rows).allSatisfy(r -> assertThat(r.category()).isEqualTo("headphones"));
        assertThat(rows.get(0).attributes()).containsEntry("battery_hours", 40.0).containsEntry("anc", true);
        assertThat(reviews).isNotEmpty();
        assertThat(reviews).allSatisfy(r -> assertThat(r.rating()).isBetween(1, 5));
    }

    @Test
    void listingEntityCarriesProvenance() {
        var listing = new ListingEntity("sample", "SP-001", "Title", new BigDecimal("4999.00"), "INR", NOW);

        assertThat(listing.getSource()).isEqualTo("sample");
        assertThat(listing.getRetrievedAt()).isEqualTo(NOW);
    }
}
