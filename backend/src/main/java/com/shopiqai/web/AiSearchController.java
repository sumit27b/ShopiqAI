package com.shopiqai.web;

import com.shopiqai.search.AiSearchService;
import com.shopiqai.search.AiSearchService.AiSearchResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

/** AI-assisted search: a plain-language request in, the same ranked results out, plus a short summary. */
@RestController
@RequestMapping("/api/ai")
public class AiSearchController {

    private final AiSearchService aiSearch;

    public AiSearchController(AiSearchService aiSearch) {
        this.aiSearch = aiSearch;
    }

    @GetMapping("/search")
    public AiSearchResponse search(
            @RequestParam(name = "query", defaultValue = "") String query,
            @RequestParam(name = "budget", required = false) BigDecimal budget,
            @RequestParam(name = "category", required = false) String category) {
        return aiSearch.search(query, category, budget);
    }
}
