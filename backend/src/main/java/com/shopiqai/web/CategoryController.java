package com.shopiqai.web;

import com.shopiqai.domain.AttributeDef;
import com.shopiqai.domain.Category;
import com.shopiqai.domain.CategoryRegistry;
import com.shopiqai.domain.Priority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The category definitions the frontend builds its selectors, filters and tables from. */
@RestController
@RequestMapping("/api")
public class CategoryController {

    public record CategorySummary(String key, String label, List<AttributeSummary> attributes,
                                  List<PrioritySummary> priorities, List<String> defaultPriorities) {}

    public record AttributeSummary(String key, String label, String kind, String unit) {}

    public record PrioritySummary(String key, String label) {}

    private final CategoryRegistry categories;

    public CategoryController(CategoryRegistry categories) {
        this.categories = categories;
    }

    @GetMapping("/categories")
    public List<CategorySummary> categories() {
        return categories.all().stream().map(CategoryController::summarise).toList();
    }

    private static CategorySummary summarise(Category category) {
        return new CategorySummary(
                category.key(),
                category.label(),
                category.attributes().stream().map(CategoryController::attribute).toList(),
                category.priorities().values().stream().map(CategoryController::priority).toList(),
                category.defaultPriorities());
    }

    private static AttributeSummary attribute(AttributeDef attribute) {
        return new AttributeSummary(attribute.key(), attribute.label(), attribute.kind().name(), attribute.unit());
    }

    private static PrioritySummary priority(Priority priority) {
        return new PrioritySummary(priority.key(), priority.label());
    }
}
