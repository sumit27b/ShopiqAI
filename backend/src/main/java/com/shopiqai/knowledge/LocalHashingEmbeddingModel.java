package com.shopiqai.knowledge;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.AbstractEmbeddingModel;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Offline embedding model: hashed unigram and bigram features with sublinear term frequency,
 * L2-normalised so cosine similarity is a dot product.
 *
 * <p>It needs no API key, no download and no network, so retrieval and its tests run anywhere.
 * It is lexical rather than semantic, so the knowledge-base wording was written to share vocabulary
 * with the questions it should answer. Set {@code app.embedding.provider=openai} for semantic embeddings.
 */
public class LocalHashingEmbeddingModel extends AbstractEmbeddingModel {

    private static final Set<String> STOP_WORDS = Set.of(
            "a", "an", "the", "is", "are", "was", "be", "it", "its", "this", "that", "these", "those", "what",
            "which", "who", "how", "do", "does", "did", "i", "my", "me", "we", "you", "your", "they", "to", "of",
            "in", "on", "for", "with", "and", "or", "at", "as", "by", "if", "so", "about", "there", "should",
            "can", "could", "would", "will", "from", "get", "need", "want", "know", "when", "why", "any", "not");

    private final int dimensions;

    public LocalHashingEmbeddingModel(int dimensions) {
        if (dimensions < 32) {
            throw new IllegalArgumentException("dimensions must be at least 32");
        }
        this.dimensions = dimensions;
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        List<Embedding> results = new ArrayList<>();
        int index = 0;
        for (String text : request.getInstructions()) {
            results.add(new Embedding(vectorize(text), index++));
        }
        return new EmbeddingResponse(results);
    }

    @Override
    public float[] embed(Document document) {
        return vectorize(document.getText());
    }

    @Override
    public int dimensions() {
        return dimensions;
    }

    float[] vectorize(String text) {
        List<String> tokens = tokens(text);
        Map<String, Integer> counts = new HashMap<>();
        for (int i = 0; i < tokens.size(); i++) {
            counts.merge(tokens.get(i), 1, Integer::sum);
            if (i + 1 < tokens.size()) {
                counts.merge(tokens.get(i) + " " + tokens.get(i + 1), 1, Integer::sum);
            }
        }

        float[] vector = new float[dimensions];
        for (Map.Entry<String, Integer> feature : counts.entrySet()) {
            int hash = feature.getKey().hashCode();
            int bucket = Math.floorMod(hash, dimensions);
            float sign = ((hash * 31 + 7) & 1) == 0 ? 1f : -1f;
            vector[bucket] += sign * (float) (1.0 + Math.log(feature.getValue()));
        }
        return normalise(vector);
    }

    static List<String> tokens(String text) {
        List<String> tokens = new ArrayList<>();
        for (String raw : text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            if (raw.isEmpty() || STOP_WORDS.contains(raw)) {
                continue;
            }
            tokens.add(stem(raw));
        }
        return tokens;
    }

    /**
     * Minimal suffix stripping so inflections align: "headphones"/"headphone", "batteries"/"battery",
     * "clamping"/"clamp", "buying"/"buy". Deliberately simple; it is not a full stemmer.
     */
    static String stem(String word) {
        if (word.length() > 5 && word.endsWith("ing")) {
            return word.substring(0, word.length() - 3);
        }
        if (word.length() > 4 && word.endsWith("ed")) {
            return word.substring(0, word.length() - 2);
        }
        if (word.length() > 4 && word.endsWith("ies")) {
            return word.substring(0, word.length() - 3) + "y";
        }
        if (word.length() > 3 && word.endsWith("es") && !word.endsWith("ses")) {
            return word.substring(0, word.length() - 2);
        }
        if (word.length() > 3 && word.endsWith("s") && !word.endsWith("ss")) {
            return word.substring(0, word.length() - 1);
        }
        return word;
    }

    private static float[] normalise(float[] vector) {
        double norm = 0;
        for (float v : vector) {
            norm += v * v;
        }
        if (norm == 0) {
            return vector;
        }
        float scale = (float) (1.0 / Math.sqrt(norm));
        for (int i = 0; i < vector.length; i++) {
            vector[i] *= scale;
        }
        return vector;
    }
}
