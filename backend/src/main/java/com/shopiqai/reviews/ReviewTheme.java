package com.shopiqai.reviews;

import java.util.List;

/** Themes reviews are grouped into, with the keywords that signal each theme. */
public enum ReviewTheme {
    BATTERY("Battery", List.of("battery", "charge", "charging", "playtime", "hours")),
    COMFORT("Comfort", List.of("comfort", "comfortable", "ear", "ears", "fit", "pressure", "headband", "clamp")),
    SOUND("Sound", List.of("sound", "bass", "treble", "audio", "clarity", "music", "vocals")),
    BUILD_QUALITY("Build quality", List.of("build", "sturdy", "flimsy", "durable", "hinge", "creak", "creaks",
            "plastic", "quality")),
    CONNECTIVITY("Connectivity", List.of("bluetooth", "connection", "connect", "pairing", "drops", "dropped",
            "disconnects", "wired", "multipoint", "latency"));

    private final String label;
    private final List<String> keywords;

    ReviewTheme(String label, List<String> keywords) {
        this.label = label;
        this.keywords = keywords;
    }

    public String label() {
        return label;
    }

    public List<String> keywords() {
        return keywords;
    }
}
