package com.shopiqai.config;

import com.shopiqai.domain.AttributeDef;
import com.shopiqai.domain.Category;
import com.shopiqai.domain.CategoryRegistry;
import com.shopiqai.domain.Kind;
import com.shopiqai.domain.Priority;
import com.shopiqai.domain.Term;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads {@code categories.json} into a {@link CategoryRegistry}. Any problem is reported as an
 * {@link IllegalStateException} that names the file and, where it can, the category at fault.
 *
 * <p>Plain Java with Jackson only, so it carries no Spring imports and is unit-tested directly.
 */
public final class CategoryFileLoader {

    /** Unknown fields fail the load, so a misspelt field such as "unit" is caught rather than ignored. */
    private static final JsonMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    /** JSON shape of one category, before the domain rules are applied. */
    private record CategoryDto(String key, String label, List<String> defaultPriorities,
                               List<AttributeDto> attributes, Map<String, PriorityDto> priorities) {}

    private record AttributeDto(String key, String label, String kind, String unit, Double min, Double max,
                                Boolean higherIsBetter) {}

    private record PriorityDto(String label, List<String> words, List<TermDto> terms) {}

    private record TermDto(String attribute, Double weight) {}

    private CategoryFileLoader() {}

    public static CategoryRegistry load(Path file) {
        if (!Files.isRegularFile(file)) {
            throw new IllegalStateException("Category file not found: " + file.toAbsolutePath()
                    + " (set APP_DATA_DIR to the folder that contains categories.json)");
        }
        JsonNode root;
        try {
            root = MAPPER.readTree(file.toFile());
        } catch (JacksonException e) {
            throw invalid(file, "not valid JSON: " + e.getOriginalMessage());
        }
        if (root == null || !root.isArray()) {
            throw invalid(file, "the top level must be a JSON array of categories");
        }
        if (root.isEmpty()) {
            throw invalid(file, "define at least one category");
        }

        List<Category> categories = new ArrayList<>();
        for (int i = 0; i < root.size(); i++) {
            JsonNode entry = root.get(i);
            String key = entry.path("key").asString("");
            try {
                categories.add(toCategory(entry, i + 1));
            } catch (JacksonException e) {
                throw invalid(file, categoryLabel(key, i) + e.getOriginalMessage());
            } catch (RuntimeException e) {
                // Domain rules already name the category in their message.
                throw invalid(file, e.getMessage() == null ? categoryLabel(key, i) + "invalid" : e.getMessage());
            }
        }
        try {
            return CategoryRegistry.of(categories);
        } catch (IllegalArgumentException e) {
            throw invalid(file, e.getMessage());
        }
    }

    private static Category toCategory(JsonNode entry, int position) {
        if (!entry.isObject()) {
            throw new IllegalArgumentException("entry " + position + " must be a JSON object");
        }
        CategoryDto dto = MAPPER.treeToValue(entry, CategoryDto.class);
        String where = "category '" + dto.key() + "': ";

        List<AttributeDef> attributes = new ArrayList<>();
        if (dto.attributes() != null) {
            for (AttributeDto a : dto.attributes()) {
                attributes.add(toAttribute(where, a));
            }
        }

        Map<String, Priority> priorities = new LinkedHashMap<>();
        if (dto.priorities() != null) {
            for (Map.Entry<String, PriorityDto> item : dto.priorities().entrySet()) {
                priorities.put(item.getKey(), toPriority(where, item.getKey(), item.getValue()));
            }
        }
        return new Category(dto.key(), dto.label(), dto.defaultPriorities(), attributes, priorities);
    }

    private static AttributeDef toAttribute(String where, AttributeDto a) {
        if (a == null) {
            throw new IllegalArgumentException(where + "an attribute entry is empty");
        }
        Kind kind = null;
        if (a.kind() != null) {
            try {
                kind = Kind.valueOf(a.kind());
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(where + "attribute '" + a.key() + "' has unknown kind '"
                        + a.kind() + "'; use NUMBER, FLAG or TEXT");
            }
        }
        return new AttributeDef(a.key(), a.label(), kind, a.unit(), a.min(), a.max(), a.higherIsBetter());
    }

    private static Priority toPriority(String where, String name, PriorityDto p) {
        if (p == null) {
            throw new IllegalArgumentException(where + "priority '" + name + "' has no definition");
        }
        List<Term> terms = new ArrayList<>();
        if (p.terms() != null) {
            for (TermDto t : p.terms()) {
                if (t == null || t.weight() == null) {
                    throw new IllegalArgumentException(where + "priority '" + name + "' has a term without a weight");
                }
                terms.add(new Term(t.attribute(), t.weight()));
            }
        }
        return new Priority(name, p.label(), p.words(), terms);
    }

    private static String categoryLabel(String key, int index) {
        return key == null || key.isBlank() ? "category at entry " + (index + 1) + ": " : "category '" + key + "': ";
    }

    private static IllegalStateException invalid(Path file, String problem) {
        return new IllegalStateException("Invalid categories file " + file.toAbsolutePath() + ": " + problem);
    }
}
