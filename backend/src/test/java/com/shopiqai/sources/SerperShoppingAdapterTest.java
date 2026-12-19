package com.shopiqai.sources;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopiqai.config.AppProperties;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static com.shopiqai.support.Fixtures.headphonesRegistry;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SerperShoppingAdapterTest {

    private static final Instant NOW = Instant.parse("2026-12-17T10:00:00Z");

    private static AppProperties props(String baseUrl) {
        return new AppProperties("../data", null, null, null,
                new AppProperties.LiveSource(true, "Google Shopping (Serper)", baseUrl,
                        Duration.ofSeconds(2), Duration.ofSeconds(3)),
                null, null);
    }

    private static SerperShoppingAdapter adapter() {
        return new SerperShoppingAdapter(props("https://google.serper.dev"), headphonesRegistry(), "test-key");
    }

    @Test
    void requestIsFixedToIndiaEnglishAndShopping() {
        assertThat(adapter().requestBody("headphones under 5000"))
                .containsEntry("q", "headphones under 5000")
                .containsEntry("gl", "in")
                .containsEntry("hl", "en")
                .containsEntry("type", "shopping");
    }

    @Test
    void readsRupeePricesWithIndianGrouping() {
        assertThat(SerperShoppingAdapter.parsePrice("\u20B92,199")).isEqualByComparingTo("2199");
        assertThat(SerperShoppingAdapter.parsePrice("\u20B91,11,614.95")).isEqualByComparingTo("111614.95");
        assertThat(SerperShoppingAdapter.parsePrice("\u20B954,990")).isEqualByComparingTo("54990");
    }

    @Test
    void priceWithoutDigitsIsUnreadable() {
        assertThat(SerperShoppingAdapter.parsePrice(null)).isNull();
        assertThat(SerperShoppingAdapter.parsePrice("")).isNull();
        assertThat(SerperShoppingAdapter.parsePrice("Free")).isNull();
    }

    @Test
    void mapsAShoppingItemToAListingLabelledWithTheSeller() {
        var item = new SerperShoppingAdapter.ShoppingItem(
                "boAt Rockerz 413 Wireless Headphones", "Flipkart", "\u20B91,399", "p-1");

        List<RawListing> listings = adapter().toListings(List.of(item), NOW);

        assertThat(listings).hasSize(1);
        RawListing listing = listings.get(0);
        assertThat(listing.sourceProductId()).isEqualTo("p-1");
        assertThat(listing.category()).isEqualTo("headphones");
        assertThat(listing.brand()).isEqualTo("boAt");
        assertThat(listing.model()).isEqualTo("Rockerz 413 Wireless Headphones");
        assertThat(listing.title()).isEqualTo("boAt Rockerz 413 Wireless Headphones (Flipkart)");
        assertThat(listing.price()).isEqualByComparingTo(new BigDecimal("1399"));
        assertThat(listing.currency()).isEqualTo("INR");
        assertThat(listing.retrievedAt()).isEqualTo(NOW);
        assertThat(listing.attributes()).containsEntry("wireless", true);
    }

    @Test
    void skipsHeadphoneAttributeExtractionForNonHeadphoneTitles() {
        var laptop = new SerperShoppingAdapter.ShoppingItem(
                "Lenovo Ideapad Slim 5 Intel Core Ultra 5 125h", "Amazon.in", "\u20B980,990", "p-laptop");
        var shoes = new SerperShoppingAdapter.ShoppingItem(
                "layasa Men Sneaker Shoes Wireless Comfort 12h", "Amazon.in", "\u20B9499", "p-shoes");

        List<RawListing> listings = adapter().toListings(List.of(laptop, shoes), NOW);

        assertThat(listings).hasSize(2);
        assertThat(listings.get(0).attributes()).isEmpty();
        assertThat(listings.get(1).attributes()).isEmpty();
    }

    @Test
    void dropsItemsWithoutAProductIdOrTitle() {
        var noId = new SerperShoppingAdapter.ShoppingItem("Acme Headset", "Shop", "\u20B9999", null);
        var noTitle = new SerperShoppingAdapter.ShoppingItem(" ", "Shop", "\u20B9999", "p-2");

        assertThat(adapter().toListings(List.of(noId, noTitle), NOW)).isEmpty();
    }

    @Test
    void keepsAnItemWithoutAPriceButLeavesItUnpriced() {
        var item = new SerperShoppingAdapter.ShoppingItem("Acme Headset", null, null, "p-3");

        RawListing listing = adapter().toListings(List.of(item), NOW).get(0);

        assertThat(listing.price()).isNull();
        assertThat(listing.currency()).isNull();
        assertThat(listing.title()).isEqualTo("Acme Headset");
    }

    @Test
    void parsesTheRealResponseShapeAndIgnoresFieldsTheAdapterDoesNotUse() throws Exception {
        String json = """
                {
                  "searchParameters": {"q": "headphones", "gl": "in", "type": "shopping", "num": 10},
                  "shopping": [
                    {"title": "Clairbell R47 Wireless Headphone", "source": "Flipkart",
                     "link": "https://example.test/x", "price": "\u20B9367", "delivery": "Free delivery",
                     "imageUrl": "https://example.test/i.jpg", "rating": 3.5, "ratingCount": 2,
                     "productId": "9999", "position": 1}
                  ],
                  "credits": 2
                }
                """;

        var response = new ObjectMapper().readValue(json, SerperShoppingAdapter.ShoppingResponse.class);

        assertThat(response.shopping()).hasSize(1);
        assertThat(response.shopping().get(0).productId()).isEqualTo("9999");
        assertThat(adapter().toListings(response.shopping(), NOW).get(0).price())
                .isEqualByComparingTo(new BigDecimal("367"));
    }

    @Test
    void refusesToStartWithoutAKey() {
        assertThatThrownBy(() -> new SerperShoppingAdapter(props("https://google.serper.dev"),
                headphonesRegistry(), " "))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("LIVE_SOURCE_API_KEY");
    }

    @Test
    void refusesToStartWithoutABaseUrl() {
        assertThatThrownBy(() -> new SerperShoppingAdapter(props(""), headphonesRegistry(), "test-key"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("LIVE_SOURCE_BASE_URL");
    }
}
