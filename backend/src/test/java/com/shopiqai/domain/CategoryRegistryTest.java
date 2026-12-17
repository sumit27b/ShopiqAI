package com.shopiqai.domain;

import com.shopiqai.config.CategoryFileLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static com.shopiqai.support.Fixtures.TWO_CATEGORIES_JSON;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CategoryRegistryTest {

    @TempDir
    Path tempDir;

    private CategoryRegistry twoCategories() throws IOException {
        Path file = tempDir.resolve("categories.json");
        Files.writeString(file, TWO_CATEGORIES_JSON);
        return CategoryFileLoader.load(file);
    }

    @Test
    void aLabelOrKeyAsAWholeWordSelectsItsCategory() throws IOException {
        CategoryRegistry registry = twoCategories();

        assertThat(registry.detect("headphones under 5000").orElseThrow().key()).isEqualTo("headphones");
        assertThat(registry.detect("loud speakers for the patio").orElseThrow().key()).isEqualTo("speakers");
        assertThat(registry.detect("SPEAKERS please").orElseThrow().key()).isEqualTo("speakers");
    }

    @Test
    void aWordThatOnlyContainsACategoryNameIsNotAMatch() throws IOException {
        CategoryRegistry registry = twoCategories();

        assertThat(registry.detect("speakerscape or headphonesx")).isEmpty();
        assertThat(registry.detect("   ")).isEmpty();
        assertThat(registry.detect(null)).isEmpty();
    }

    @Test
    void searchUsesAnExplicitKeyFirstThenTextThenTheDefault() throws IOException {
        CategoryRegistry registry = twoCategories();

        assertThat(registry.resolveForSearch("speakers", "headphones").key()).isEqualTo("speakers");
        assertThat(registry.resolveForSearch(null, "speakers under 3000").key()).isEqualTo("speakers");
        assertThat(registry.resolveForSearch("", "something else").key()).isEqualTo("headphones");
    }

    @Test
    void anUnknownCategoryIsRejectedWithTheValidKeys() throws IOException {
        CategoryRegistry registry = twoCategories();

        assertThatThrownBy(() -> registry.require("soundbars"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unknown category: soundbars. Use one of: headphones, speakers.");
    }

    @Test
    void duplicateCategoryKeysAreRefused() throws IOException {
        Category headphones = twoCategories().defaultCategory();

        assertThatThrownBy(() -> CategoryRegistry.of(java.util.List.of(headphones, headphones)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Duplicate category key: headphones");
    }

    @Test
    void resolvingPrioritiesDefaultsWhenNoneAreGivenAndRejectsUnknownOnes() throws IOException {
        Category headphones = twoCategories().defaultCategory();

        assertThat(headphones.resolvePriorityKeys(null)).containsExactly("battery", "comfort");
        assertThat(headphones.resolvePriorityKeys(java.util.List.of(" Travel ", "", "anc")))
                .containsExactly("travel", "anc");
        assertThatThrownBy(() -> headphones.resolvePriorityKeys(java.util.List.of("battery", "sound")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unknown priority: sound. Use one of: battery, comfort, anc, travel, wireless.");
    }
}
