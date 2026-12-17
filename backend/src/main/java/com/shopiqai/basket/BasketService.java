package com.shopiqai.basket;

import com.shopiqai.domain.Category;
import com.shopiqai.domain.CategoryRegistry;
import com.shopiqai.domain.Product;
import com.shopiqai.scoring.ProductScorer;
import com.shopiqai.scoring.ScoredProduct;
import com.shopiqai.search.CandidateBuilder;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;

/** Builds a basket: gathers candidates in one category, scores them within the budget, then applies the optimiser. */
@Service
public class BasketService {

    private final CategoryRegistry categories;
    private final CandidateBuilder candidates;
    private final ProductScorer scorer;
    private final BasketOptimizer optimizer;

    public BasketService(CategoryRegistry categories, CandidateBuilder candidates, ProductScorer scorer,
                         BasketOptimizer optimizer) {
        this.categories = categories;
        this.candidates = candidates;
        this.scorer = scorer;
        this.optimizer = optimizer;
    }

    /**
     * @throws IllegalArgumentException for an unknown category, priority or requirement
     */
    public BasketResult build(BasketRequest request) {
        Category category = categories.orDefault(request.category());
        List<String> priorities = category.resolvePriorityKeys(request.priorities());
        BasketConstraints constraints = BasketConstraints.from(category, request.requirements());

        List<Product> products = candidates.build(category, category.key()).products();

        List<ScoredProduct> affordable = scorer.score(products, request.budget(), priorities);
        ScoredProduct cheapestOverall = affordable.isEmpty()
                ? scorer.score(products, null, priorities).stream()
                        .min(Comparator.comparing(ScoredProduct::price))
                        .orElse(null)
                : null;

        return optimizer.optimise(request.budget(), affordable, constraints, cheapestOverall);
    }
}
