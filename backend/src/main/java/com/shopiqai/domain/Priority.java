package com.shopiqai.domain;

import java.util.List;

/**
 * A buying priority a shopper can ask for, such as battery life or comfort.
 *
 * @param key   the name a shopper uses in requests, e.g. {@code battery}
 * @param label shown to the shopper
 * @param words phrases that select this priority from free text, matched as whole words
 * @param terms the attributes that make up the priority's score
 */
public record Priority(String key, String label, List<String> words, List<Term> terms) {

    public Priority {
        words = words == null ? List.of() : List.copyOf(words);
        terms = terms == null ? List.of() : List.copyOf(terms);
    }
}
