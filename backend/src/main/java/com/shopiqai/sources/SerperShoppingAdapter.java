package com.shopiqai.sources;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.shopiqai.config.AppProperties;
import com.shopiqai.domain.CategoryRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Optional live product source backed by the Serper Google Shopping API.
 *
 * <p>Enabled only with {@code app.live-source.enabled=true} and {@code app.live-source.provider=serper}. The key comes
 * from {@code app.live-source.api-key} (environment variable {@code LIVE_SOURCE_API_KEY}) and is sent only in the
 * {@code X-API-KEY} header; it is never logged. Each search makes one request, and results are not stored.
 *
 * <p>Serper describes its data as web-scraped from public pages and gives no rule for non-commercial use, so the
 * results are for local use. Do not publish them. See the project README.
 */
@Component
@ConditionalOnExpression("'${app.live-source.enabled:false}' == 'true' and '${app.live-source.provider:http}' == 'serper'")
public class SerperShoppingAdapter implements ProductSourceAdapter {

    /** Indian rupee sign, written as an escape so the source stays ASCII. */
    static final String RUPEE = "\u20B9";
    static final String CURRENCY = "INR";
    /** Ten results per request keeps the cost to the 2 credits Serper reported. */
    static final int RESULTS_PER_QUERY = 10;
    /** Fixed search settings: India, English and shopping results. Not configurable. */
    static final String COUNTRY = "in";
    static final String LANGUAGE = "en";
    static final String SEARCH_TYPE = "shopping";
    /** Brand is the first word of the title, and the model is the rest, capped to keep rows readable. */
    static final int MAX_MODEL_CHARS = 120;
    private static final int MAX_CACHED_QUERIES = 50;
    private static final Duration CACHE_TTL = Duration.ofMinutes(5);
    private static final Pattern BATTERY_HOURS_PATTERN = Pattern.compile("\\b(\\d{1,3})\\s*(?:h|hr|hrs|hour|hours)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern HEADPHONE_TITLE_PATTERN = Pattern.compile(
            "\\b(?:headphone|headphones|headset|headsets|earphone|earphones|earbud|earbuds|airpod|airpods|neckband|tws|over-ear|on-ear|in-ear)\\b",
            Pattern.CASE_INSENSITIVE);

    private record CachedResult(List<RawListing> listings, Instant expiresAt) {}

    private final Map<String, CachedResult> queryCache = Collections.synchronizedMap(
            new LinkedHashMap<>(MAX_CACHED_QUERIES, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, CachedResult> eldest) {
                    return size() > MAX_CACHED_QUERIES;
                }
            });

    /** One item from the {@code shopping} array. Unknown fields are ignored. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ShoppingItem(String title, String source, String price, String productId, String imageUrl, String link) {
        public ShoppingItem(String title, String source, String price, String productId) {
            this(title, source, price, productId, null, null);
        }
    }

    /** The response body. Other fields, such as credits and search parameters, are ignored. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ShoppingResponse(List<ShoppingItem> shopping) {}

    private final String name;
    private final String defaultCategory;
    private final RestClient client;

    public SerperShoppingAdapter(AppProperties properties, CategoryRegistry categories,
                                 @Value("${app.live-source.api-key:}") String apiKey) {
        AppProperties.LiveSource config = properties.liveSource();
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("LIVE_SOURCE_API_KEY must be set when the Serper live source is enabled");
        }
        if (config.baseUrl() == null || config.baseUrl().isBlank()) {
            throw new IllegalStateException("LIVE_SOURCE_BASE_URL must be set when the Serper live source is enabled");
        }
        this.name = config.name();
        this.defaultCategory = categories.defaultCategory().key();
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(config.connectTimeout());
        factory.setReadTimeout(config.readTimeout());
        this.client = RestClient.builder()
                .baseUrl(config.baseUrl())
                .defaultHeader("X-API-KEY", apiKey)
                .requestFactory(factory)
                .build();
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public boolean isLive() {
        return true;
    }

    @Override
    public List<RawListing> fetch(String query) {
        String text = query == null || query.isBlank() ? "headphones" : query.trim();
        String cacheKey = text.toLowerCase(Locale.ROOT);
        Instant now = Instant.now();
        CachedResult cached = queryCache.get(cacheKey);
        if (cached != null && now.isBefore(cached.expiresAt())) {
            return cached.listings();
        }
        ShoppingResponse body = client.post()
                .uri("/shopping")
                .contentType(MediaType.APPLICATION_JSON)
                .body(requestBody(text))
                .retrieve()
                .body(ShoppingResponse.class);
        if (body == null || body.shopping() == null) {
            return List.of();
        }
        List<RawListing> listings = toListings(body.shopping(), now);
        queryCache.put(cacheKey, new CachedResult(listings, now.plus(CACHE_TTL)));
        return listings;
    }

    /** The fixed request body: India, English, shopping results, ten per query. */
    Map<String, Object> requestBody(String text) {
        return Map.of("q", text, "gl", COUNTRY, "hl", LANGUAGE, "type", SEARCH_TYPE, "num", RESULTS_PER_QUERY);
    }

    /** Maps items to listings. Items without a title, product id or readable price are dropped. */
    List<RawListing> toListings(List<ShoppingItem> items, Instant retrievedAt) {
        return items.stream()
                .map(item -> toListing(item, retrievedAt))
                .filter(Objects::nonNull)
                .toList();
    }

    RawListing toListing(ShoppingItem item, Instant retrievedAt) {
        if (item == null || isBlank(item.title()) || isBlank(item.productId())) {
            return null;
        }
        String title = item.title().trim();
        String[] words = title.split("\\s+");
        String brand = words[0];
        String model = words.length > 1 ? title.substring(brand.length()).trim() : brand;
        if (model.length() > MAX_MODEL_CHARS) {
            model = model.substring(0, MAX_MODEL_CHARS).trim();
        }
        String displayTitle = isBlank(item.source()) ? title : title + " (" + item.source().trim() + ")";
        BigDecimal price = parsePrice(item.price());
        String currency = item.price() != null && item.price().contains(RUPEE) ? CURRENCY : null;
        String imageUrl = isBlank(item.imageUrl()) ? null : item.imageUrl().trim();
        String productUrl = isBlank(item.link()) ? null : item.link().trim();
        return new RawListing(item.productId(), defaultCategory, brand, model, displayTitle, price, currency,
                retrievedAt, extractAttributes(title), imageUrl, productUrl);
    }

    /** Extracts basic headphone attributes from the product title only when the title describes headphones/earphones. */
    static Map<String, Object> extractAttributes(String title) {
        if (title == null || title.isBlank() || !HEADPHONE_TITLE_PATTERN.matcher(title).find()) {
            return Map.of();
        }
        String lower = title.toLowerCase(Locale.ROOT);
        Map<String, Object> attrs = new HashMap<>();
        if (lower.contains("wireless") || lower.contains("bluetooth") || lower.contains(" bt ") || lower.endsWith(" bt")) {
            attrs.put("wireless", true);
        }
        if (lower.contains("anc") || lower.contains("noise cancel") || lower.contains("noise-cancel")) {
            attrs.put("anc", true);
        }
        if (lower.contains("foldable")) {
            attrs.put("foldable", true);
        }
        Matcher battery = BATTERY_HOURS_PATTERN.matcher(title);
        if (battery.find()) {
            try {
                double hours = Double.parseDouble(battery.group(1));
                if (hours > 0 && hours <= 200) {
                    attrs.put("battery_hours", hours);
                }
            } catch (NumberFormatException ignored) {
                // ignore unparseable battery number
            }
        }
        return Map.copyOf(attrs);
    }

    /** Reads "₹1,11,614.95" as 111614.95. Returns null when there are no digits. */
    static BigDecimal parsePrice(String raw) {
        if (raw == null) {
            return null;
        }
        String digits = raw.replaceAll("[^0-9.]", "");
        if (digits.isEmpty() || digits.equals(".")) {
            return null;
        }
        try {
            return new BigDecimal(digits);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
