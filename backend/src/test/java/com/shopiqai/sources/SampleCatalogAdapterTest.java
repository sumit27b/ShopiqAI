package com.shopiqai.sources;

import com.shopiqai.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static com.shopiqai.support.Fixtures.headphonesRegistry;
import static com.shopiqai.support.Fixtures.twoCategoryRegistry;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SampleCatalogAdapterTest {

    private static final String HEADER = "source_product_id,category,brand,model,title,price_inr,headphone_type,"
            + "wireless,anc,battery_hours,weight_grams,foldable,bluetooth_version,"
            + "power_watts,bluetooth,waterproof,finish,colour,retrieved_at";

    @TempDir
    Path tempDir;

    private SampleCatalogAdapter adapter(String... rows) throws Exception {
        Files.writeString(tempDir.resolve("products.csv"), HEADER + "\n" + String.join("\n", rows) + "\n");
        return new SampleCatalogAdapter(new AppProperties(tempDir.toString(), null, null, null, null, null, null),
                twoCategoryRegistry());
    }

    @Test
    void eachAttributeIsParsedByItsKindAndTheCategoryDecidesWhichColumnsApply() throws Exception {
        var adapter = adapter(
                "SP-001,,Sonaro,Pulse X3,Sonaro Pulse X3,4999,over-ear,yes,yes,40.5,245,yes,5.3,"
                        + ",,,,red,2026-12-15T08:00:00Z",
                "SK-001,speakers,Echo,Boom 60,Echo Boom 60,6999,,,,,900,,,60,yes,yes,matte,,2026-12-15T08:00:00Z");

        List<RawListing> rows = adapter.fetch("");

        RawListing headphones = rows.get(0);
        assertThat(headphones.category()).isEqualTo("headphones");
        assertThat(headphones.attributes())
                .containsEntry("headphone_type", "over-ear")
                .containsEntry("wireless", true)
                .containsEntry("anc", true)
                .containsEntry("battery_hours", 40.5)
                .containsEntry("weight_grams", 245.0)
                .containsEntry("bluetooth_version", "5.3")
                .doesNotContainKeys("power_watts", "finish", "colour");

        RawListing speaker = rows.get(1);
        assertThat(speaker.category()).isEqualTo("speakers");
        assertThat(speaker.attributes())
                .containsEntry("power_watts", 60.0)
                .containsEntry("bluetooth", true)
                .containsEntry("waterproof", true)
                .containsEntry("weight_grams", 900.0)
                .containsEntry("finish", "matte")
                .doesNotContainKeys("battery_hours", "anc");
    }

    @Test
    void flagsAcceptYesNoOneAndZeroInAnyCase() throws Exception {
        var adapter = adapter(
                "SP-002,headphones,Sonaro,Pulse X4,Sonaro Pulse X4,5999,over-ear,1,NO,30,250,0,5.2,"
                        + ",,,,,2026-12-15T08:00:00Z");

        assertThat(adapter.fetch("").get(0).attributes())
                .containsEntry("wireless", true)
                .containsEntry("anc", false)
                .containsEntry("foldable", false);
    }

    @Test
    void aBlankCellMeansNoValueAndIsLeftOutOfTheMap() throws Exception {
        var adapter = adapter(
                "SP-003,headphones,Sonaro,Pulse Mini,Sonaro Pulse Mini,1999,,,,,,,,,,,,,2026-12-15T08:00:00Z");

        assertThat(adapter.fetch("").get(0).attributes()).isEmpty();
    }

    @Test
    void anUnknownCategoryFailsTheWholeLoad() throws Exception {
        var adapter = adapter(
                "SB-001,soundbars,Echo,Bar 1,Echo Bar 1,9999,,,,,,,,,,,,,2026-12-15T08:00:00Z");

        assertThatThrownBy(() -> adapter.fetch(""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("unknown category 'soundbars'");
    }

    @Test
    void aBadFlagValueFailsTheWholeLoad() throws Exception {
        var adapter = adapter(
                "SP-004,headphones,Sonaro,Pulse X5,Sonaro Pulse X5,5999,over-ear,yes,maybe,30,250,yes,5.2,"
                        + ",,,,,2026-12-15T08:00:00Z");

        assertThatThrownBy(() -> adapter.fetch(""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("bad boolean in anc");
    }

    @Test
    void aBadNumberValueFailsTheWholeLoad() throws Exception {
        var adapter = adapter(
                "SP-005,headphones,Sonaro,Pulse X6,Sonaro Pulse X6,5999,over-ear,yes,yes,forty,250,yes,5.2,"
                        + ",,,,,2026-12-15T08:00:00Z");

        assertThatThrownBy(() -> adapter.fetch(""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("battery_hours must be a decimal number");
    }

    @Test
    void theShippedSampleFileUsesOnlyTheHeadphonesCategory() {
        var adapter = new SampleCatalogAdapter(
                new AppProperties("../data", null, null, null, null, null, null), headphonesRegistry());

        assertThat(adapter.fetch("")).allSatisfy(row -> assertThat(row.category()).isEqualTo("headphones"));
    }
}
