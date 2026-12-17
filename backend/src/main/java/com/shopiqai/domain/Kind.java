package com.shopiqai.domain;

/** How an attribute's value is stored and whether it can be scored. */
public enum Kind {
    /** A decimal value with a range, scored by where it falls in that range. */
    NUMBER,
    /** A yes or no value. */
    FLAG,
    /** A string. It is shown to the shopper but never scored. */
    TEXT
}
