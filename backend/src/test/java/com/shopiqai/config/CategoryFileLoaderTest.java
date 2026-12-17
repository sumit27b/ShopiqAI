package com.shopiqai.config;

import com.shopiqai.domain.AttributeDef;
import com.shopiqai.domain.Category;
import com.shopiqai.domain.CategoryRegistry;
import com.shopiqai.domain.Kind;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static com.shopiqai.support.Fixtures.HEADPHONES_JSON;
import static com.shopiqai.support.Fixtures.TWO_CATEGORIES_JSON;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CategoryFileLoaderTest {

    @TempDir
    Path tempDir;

    private Path write(String json) throws IOException {
        Path file = tempDir.resolve("categories.json");
        Files.writeString(file, json);
        return file;
    }

    @Test
    void theShippedFileDefinesTheHeadphonesSampleCategory() {
        CategoryRegistry registry = CategoryFileLoader.load(Path.of("../data/categories.json"));

        Category headphones = registry.defaultCategory();
        assertThat(headphones.key()).isEqualTo("headphones");
        assertThat(headphones.label()).isEqualTo("Headphones");
        assertThat(headphones.defaultPriorities()).containsExactly("battery", "comfort");
        assertThat(headphones.attributes()).extracting(AttributeDef::key).containsExactly(
                "headphone_type", "wireless", "anc", "battery_hours", "weight_grams", "foldable",
                "bluetooth_version");
        assertThat(headphones.attributes()).extracting(AttributeDef::kind).containsExactly(
                Kind.TEXT, Kind.FLAG, Kind.FLAG, Kind.NUMBER, Kind.NUMBER, Kind.FLAG, Kind.TEXT);
        assertThat(headphones.attribute("weight_grams").orElseThrow()).satisfies(weight -> {
            assertThat(weight.unit()).isEqualTo("g");
            assertThat(weight.min()).isEqualTo(200.0);
            assertThat(weight.max()).isEqualTo(350.0);
            assertThat(weight.higherIsBetter()).isFalse();
        });
        assertThat(headphones.priorityKeys()).containsExactly("battery", "comfort", "anc", "travel", "wireless");
        assertThat(headphones.priorities().get("travel").terms())
                .extracting(t -> t.attribute() + "=" + t.weight())
                .containsExactly("foldable=0.5", "weight_grams=0.3", "anc=0.2");
    }

    @Test
    void aValidFileWithTwoCategoriesMakesTheFirstOneTheDefault() throws IOException {
        CategoryRegistry registry = CategoryFileLoader.load(write(TWO_CATEGORIES_JSON));

        assertThat(registry.all()).extracting(Category::key).containsExactly("headphones", "speakers");
        assertThat(registry.defaultCategory().key()).isEqualTo("headphones");
        assertThat(registry.require("speakers").label()).isEqualTo("Speakers");
    }

    @Test
    void aMissingFileIsAStartupFailureThatNamesThePath() {
        Path missing = tempDir.resolve("nope.json");

        assertThatThrownBy(() -> CategoryFileLoader.load(missing))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Category file not found")
                .hasMessageContaining("nope.json");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidFiles")
    void anInvalidFileFailsWithAMessageThatNamesTheProblem(String name, String json, String expected)
            throws IOException {
        Path file = write(json);

        assertThatThrownBy(() -> CategoryFileLoader.load(file))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Invalid categories file")
                .hasMessageContaining(expected);
    }

    static Stream<Arguments> invalidFiles() {
        String headphones = HEADPHONES_JSON;
        return Stream.of(
                Arguments.of("not JSON", "[{", "not valid JSON"),
                Arguments.of("top level is an object", "{}", "must be a JSON array"),
                Arguments.of("empty array", "[]", "define at least one category"),
                Arguments.of("duplicate category key", twice(headphones), "Duplicate category key: headphones"),
                Arguments.of("bad category key", headphones.replace("\"key\": \"headphones\"",
                        "\"key\": \"Head-Phones\""), "must use lowercase letters"),
                Arguments.of("unknown kind", headphones.replace("\"kind\": \"FLAG\"},\n      {\"key\": \"anc\"",
                        "\"kind\": \"NUMERIC\"},\n      {\"key\": \"anc\""), "unknown kind 'NUMERIC'"),
                Arguments.of("number without min and max", headphones.replace("\"min\": 0, \"max\": 40, ", ""),
                        "needs min and max"),
                Arguments.of("number with min not below max", headphones.replace("\"min\": 0, \"max\": 40",
                        "\"min\": 40, \"max\": 40"), "needs min below max"),
                Arguments.of("number without higherIsBetter", headphones.replace(", \"higherIsBetter\": true}", "}"),
                        "needs higherIsBetter"),
                Arguments.of("misspelt attribute field", headphones.replace("\"higherIsBetter\": false",
                        "\"higherIsBeter\": false"), "higherIsBeter"),
                Arguments.of("term reads an unknown attribute", headphones.replace(
                        "{\"attribute\": \"anc\", \"weight\": 1}", "{\"attribute\": \"nope\", \"weight\": 1}"),
                        "unknown attribute 'nope'"),
                Arguments.of("term reads a TEXT attribute", headphones.replace(
                        "{\"attribute\": \"wireless\", \"weight\": 1}",
                        "{\"attribute\": \"bluetooth_version\", \"weight\": 1}"), "cannot be scored"),
                Arguments.of("zero weight", headphones.replace("{\"attribute\": \"wireless\", \"weight\": 1}",
                        "{\"attribute\": \"wireless\", \"weight\": 0}"), "weight must be a positive number"),
                Arguments.of("word in two priorities", headphones.replace(
                        "\"words\": [\"wireless\", \"bluetooth\"]", "\"words\": [\"wireless\", \"comfort\"]"),
                        "belongs to both 'comfort' and 'wireless'"),
                Arguments.of("default names an unknown priority", headphones.replace(
                        "\"defaultPriorities\": [\"battery\", \"comfort\"]", "\"defaultPriorities\": [\"sound\"]"),
                        "defaultPriorities names unknown priority 'sound'"),
                Arguments.of("no priorities", headphones.substring(0, headphones.indexOf("\"priorities\""))
                        + "\"priorities\": {}}]", "at least one priority is required"));
    }

    /** Two copies of one category, so the file repeats its key. */
    private static String twice(String json) {
        String body = json.strip();
        String inner = body.substring(1, body.length() - 1).strip();
        return "[" + inner + ",\n" + inner + "]";
    }
}
