package com.shopiqai.web;

import com.shopiqai.basket.BasketRequest;
import com.shopiqai.basket.BasketResult;
import com.shopiqai.basket.BasketService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/basket")
public class BasketController {

    private final BasketService basket;

    public BasketController(BasketService basket) {
        this.basket = basket;
    }

    @PostMapping
    public BasketResult build(@Valid @RequestBody BasketRequest request) {
        return basket.build(request);
    }
}
