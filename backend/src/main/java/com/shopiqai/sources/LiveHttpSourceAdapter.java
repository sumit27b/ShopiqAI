package com.shopiqai.sources;

import com.shopiqai.config.AppProperties;
import com.shopiqai.domain.CategoryRegistry;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Optional single live product source over a plain JSON HTTP API.
 *
 * <p>Expected contract: {@code GET {baseUrl}/listings?query=...} returns a JSON array of
 * {@code {id, brand, model, title, price, currency}}. The API does not name a category, so every listing
 * is assigned to the default category. Enabled only with {@code app.live-source.enabled=true}. Timeouts come
 * from configuration; failures propagate as exceptions and the caller turns them into a warning.
 */
@Component
@ConditionalOnExpression("'${app.live-source.enabled:false}' == 'true' and '${app.live-source.provider:http}' == 'http'")
public class LiveHttpSourceAdapter implements ProductSourceAdapter {

    /** JSON shape returned by the live source. */
    public record LiveListing(String id, String brand, String model, String title, BigDecimal price, String currency) {}

    private final String name;
    private final String defaultCategory;
    private final RestClient client;

    public LiveHttpSourceAdapter(AppProperties properties, CategoryRegistry categories) {
        AppProperties.LiveSource config = properties.liveSource();
        if (config.baseUrl() == null || config.baseUrl().isBlank()) {
            throw new IllegalStateException("app.live-source.base-url must be set when the live source is enabled");
        }
        this.name = config.name();
        this.defaultCategory = categories.defaultCategory().key();
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(config.connectTimeout());
        factory.setReadTimeout(config.readTimeout());
        this.client = RestClient.builder()
                .baseUrl(config.baseUrl())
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
        LiveListing[] body = client.get()
                .uri(uri -> uri.path("/listings").queryParam("query", query == null ? "" : query).build())
                .retrieve()
                .body(LiveListing[].class);
        if (body == null) {
            return List.of();
        }
        Instant now = Instant.now();
        return Arrays.stream(body)
                .map(item -> new RawListing(item.id(), defaultCategory, item.brand(), item.model(), item.title(),
                        item.price(), item.currency(), now, Map.of()))
                .toList();
    }
}
