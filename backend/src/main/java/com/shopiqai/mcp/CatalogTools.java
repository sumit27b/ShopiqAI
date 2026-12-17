package com.shopiqai.mcp;

import com.shopiqai.basket.BasketRequest;
import com.shopiqai.basket.BasketResult;
import com.shopiqai.basket.BasketService;
import com.shopiqai.search.ProductQueryService;
import com.shopiqai.search.ProductQueryService.Comparison;
import com.shopiqai.search.ProductQueryService.ProductDetails;
import com.shopiqai.search.SearchService;
import com.shopiqai.search.SearchService.SearchResponse;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * The four read-only catalogue tools. They are exposed over MCP and also used by the in-app
 * assistant, so the model gets facts from the same code the UI uses. None of them write data.
 *
 * <p>The tools are category-agnostic. Category keys and priority keys are data, so the sample
 * category appears only in the returned results, never in these descriptions.
 */
@Component
public class CatalogTools {

    private final SearchService search;
    private final ProductQueryService products;
    private final BasketService basket;

    public CatalogTools(SearchService search, ProductQueryService products, BasketService basket) {
        this.search = search;
        this.products = products;
        this.basket = basket;
    }

    @Tool(name = "search_products",
            description = "Search the product catalogue with a free-text request, an optional INR budget and an "
                    + "optional category. Returns ranked products with value scores, prices, source labels and timestamps.")
    public SearchResponse searchProducts(
            @ToolParam(description = "Free-text request, for example a use case or a must-have feature", required = false)
            String query,
            @ToolParam(description = "Maximum price in INR", required = false)
            BigDecimal budgetInr,
            @ToolParam(description = "Category key. Omit it to detect the category from the query, or use the default category.",
                    required = false)
            String category) {
        return search.search(query == null ? "" : query, category, budgetInr);
    }

    @Tool(name = "get_product_details",
            description = "Get one product's attributes, listings, value score breakdown and review themes.")
    public ProductDetails getProductDetails(
            @ToolParam(description = "Product id as returned by search_products")
            String productId,
            @ToolParam(description = "Optional priority keys to score by. Omit them to use the category defaults.",
                    required = false)
            List<String> priorities) {
        return products.details(productId, priorities)
                .orElseThrow(() -> new IllegalArgumentException("No product with id " + productId));
    }

    @Tool(name = "compare_products",
            description = "Compare two or three products side by side with their scores, prices and attributes.")
    public Comparison compareProducts(
            @ToolParam(description = "Two or three product ids")
            List<String> productIds,
            @ToolParam(description = "Optional budget in INR", required = false)
            BigDecimal budgetInr,
            @ToolParam(description = "Optional priority keys to score by", required = false)
            List<String> priorities) {
        return products.compare(productIds, budgetInr, priorities);
    }

    @Tool(name = "optimise_basket",
            description = "Pick the best single product within a budget using the greedy value heuristic. "
                    + "The total never exceeds the budget. Returns the item, total, remaining budget and trade-offs.")
    public BasketResult optimiseBasket(
            @ToolParam(description = "Budget in INR")
            BigDecimal budgetInr,
            @ToolParam(description = "Category key. Omit it to use the default category.", required = false)
            String category,
            @ToolParam(description = "Priority keys for ranking. Omit them to use the category defaults.", required = false)
            List<String> priorities,
            @ToolParam(description = "Requirements keyed by attribute key: true for a flag attribute the item must "
                    + "have, or a minimum number for a numeric attribute. Omit it for no requirements.", required = false)
            Map<String, Object> requirements) {
        return basket.build(new BasketRequest(category, budgetInr, priorities, requirements));
    }
}
