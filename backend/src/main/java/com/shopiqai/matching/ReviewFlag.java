package com.shopiqai.matching;

/**
 * Two products that look related but were not merged. Shown to the user so they know the matcher
 * was uncertain; it never changes the product list.
 */
public record ReviewFlag(String productIdA, String productIdB, String reason) {}
