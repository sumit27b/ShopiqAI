package com.shopiqai.sources;

import com.shopiqai.config.AppProperties;
import com.shopiqai.domain.AttributeDef;
import com.shopiqai.domain.Category;
import com.shopiqai.domain.CategoryRegistry;
import com.shopiqai.domain.Kind;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.Reader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Reads the curated sample catalogue from {@code data/products.csv} and {@code data/reviews.csv}.
 * Every row it returns is labelled "Sample data" downstream.
 *
 * <p>Columns: the fixed ones below, an optional {@code category} (blank or absent means the default
 * category), and any header equal to an attribute key of the row's category, parsed by that attribute's
 * kind. Other headers are logged once as unknown and ignored.
 */
@Component
public class SampleCatalogAdapter implements ProductSourceAdapter {

    private static final Logger log = LoggerFactory.getLogger(SampleCatalogAdapter.class);

    public static final String NAME = "sample";
    static final String CURRENCY = "INR";

    /** Headers that are not attributes. Anything else must be an attribute of the row's category. */
    static final Set<String> FIXED_COLUMNS = Set.of(
            "source_product_id", "category", "brand", "model", "title", "price_inr", "retrieved_at");

    /** A review row from {@code reviews.csv}, keyed by brand and model. */
    public record SampleReview(String brand, String model, int rating, String body) {}

    private final Path dataDir;
    private final CategoryRegistry categories;

    public SampleCatalogAdapter(AppProperties properties, CategoryRegistry categories) {
        this.dataDir = Path.of(properties.dataDir());
        this.categories = categories;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean isLive() {
        return false;
    }

    @Override
    public List<RawListing> fetch(String query) {
        Path file = dataDir.resolve("products.csv");
        List<RawListing> listings = new ArrayList<>();
        Set<String> unknownHeaders = new TreeSet<>();
        try (CSVParser parser = open(file)) {
            for (CSVRecord row : parser) {
                Category category = categoryOf(row);
                for (String header : parser.getHeaderNames()) {
                    if (!FIXED_COLUMNS.contains(header) && category.attribute(header).isEmpty()) {
                        unknownHeaders.add(header);
                    }
                }
                listings.add(new RawListing(
                        required(row, "source_product_id"),
                        category.key(),
                        required(row, "brand"),
                        required(row, "model"),
                        required(row, "title"),
                        new BigDecimal(required(row, "price_inr")),
                        CURRENCY,
                        Instant.parse(required(row, "retrieved_at")),
                        attributesOf(row, category)));
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read sample catalogue " + file, e);
        }
        if (!unknownHeaders.isEmpty()) {
            log.warn("Ignoring unknown columns in {}: {}", file.getFileName(), String.join(", ", unknownHeaders));
        }
        return listings;
    }

    /** Reads the sample reviews. Rows whose rating is outside 1 to 5 fail the whole load, on purpose. */
    public List<SampleReview> readReviews() {
        Path file = dataDir.resolve("reviews.csv");
        List<SampleReview> reviews = new ArrayList<>();
        try (CSVParser parser = open(file)) {
            for (CSVRecord row : parser) {
                reviews.add(new SampleReview(
                        required(row, "brand"),
                        required(row, "model"),
                        Integer.parseInt(required(row, "rating")),
                        required(row, "body")));
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read sample reviews " + file, e);
        }
        return reviews;
    }

    private Category categoryOf(CSVRecord row) {
        String key = blankToNull(value(row, "category"));
        if (key == null) {
            return categories.defaultCategory();
        }
        return categories.find(key.toLowerCase(Locale.ROOT)).orElseThrow(() -> new IllegalStateException(
                "Row " + row.getRecordNumber() + " has unknown category '" + key + "'"));
    }

    /** Parses each attribute column of the row's category. A column that is absent or blank means no value. */
    private static Map<String, Object> attributesOf(CSVRecord row, Category category) {
        Map<String, Object> values = new LinkedHashMap<>();
        for (AttributeDef attribute : category.attributes()) {
            String raw = blankToNull(value(row, attribute.key()));
            if (raw == null) {
                continue;
            }
            values.put(attribute.key(), parse(row, attribute, raw));
        }
        return values;
    }

    private static Object parse(CSVRecord row, AttributeDef attribute, String raw) {
        if (attribute.kind() == Kind.NUMBER) {
            try {
                return new BigDecimal(raw).doubleValue();
            } catch (NumberFormatException e) {
                throw new IllegalStateException("Row " + row.getRecordNumber() + ": " + attribute.key()
                        + " must be a decimal number, got '" + raw + "'");
            }
        }
        if (attribute.kind() == Kind.FLAG) {
            return switch (raw.toLowerCase(Locale.ROOT)) {
                case "yes", "true", "1" -> Boolean.TRUE;
                case "no", "false", "0" -> Boolean.FALSE;
                default -> throw new IllegalStateException("Row " + row.getRecordNumber()
                        + ": bad boolean in " + attribute.key());
            };
        }
        return raw;
    }

    private CSVParser open(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            throw new IllegalStateException("Sample data file not found: " + file.toAbsolutePath()
                    + " (set APP_DATA_DIR to the folder that contains products.csv)");
        }
        Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8);
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreSurroundingSpaces(true)
                .setTrim(true)
                .get();
        return new CSVParser(reader, format);
    }

    private static String required(CSVRecord row, String column) {
        String value = row.get(column);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Row " + row.getRecordNumber() + " is missing column " + column);
        }
        return value;
    }

    /** The column's value, or {@code null} when the file has no such column. */
    private static String value(CSVRecord row, String column) {
        return row.isMapped(column) ? row.get(column) : null;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
