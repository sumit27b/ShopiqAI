package com.shopiqai.web;

import com.shopiqai.search.ProductQueryService;
import com.shopiqai.search.ProductQueryService.Comparison;
import com.shopiqai.search.ProductQueryService.ProductDetails;
import com.shopiqai.search.SearchService;
import com.shopiqai.search.SearchService.SearchResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api")
public class ProductController {

    private final SearchService search;
    private final ProductQueryService products;

    public ProductController(SearchService search, ProductQueryService products) {
        this.search = search;
        this.products = products;
    }

    @GetMapping("/search")
    public SearchResponse search(
            @RequestParam(name = "query", defaultValue = "") String query,
            @RequestParam(name = "budget", required = false) BigDecimal budget,
            @RequestParam(name = "category", required = false) String category) {
        return search.search(query, category, budget);
    }

    @GetMapping("/products/{id}")
    public ProductDetails details(
            @PathVariable String id,
            @RequestParam(name = "priorities", required = false) List<String> priorities) {
        return products.details(id, priorities)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No product with id " + id));
    }

    @GetMapping("/compare")
    public Comparison compare(
            @RequestParam(name = "ids") List<String> ids,
            @RequestParam(name = "budget", required = false) BigDecimal budget,
            @RequestParam(name = "priorities", required = false) List<String> priorities) {
        return products.compare(ids, budget, priorities);
    }
}
