package com.shopiqai.sources;

import java.util.List;

/**
 * A place listings can be read from. Implementations must respect their own timeouts and throw
 * on failure; callers turn failures into warnings so search still works.
 */
public interface ProductSourceAdapter {

    /** Short stable name, e.g. {@code sample} or the configured live source name. */
    String name();

    /** {@code true} for sources that are fetched at request time and may be unavailable. */
    boolean isLive();

    /** Returns the listings this source offers for the query. The sample source ignores the query. */
    List<RawListing> fetch(String query);
}
