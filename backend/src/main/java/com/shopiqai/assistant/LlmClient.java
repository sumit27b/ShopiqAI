package com.shopiqai.assistant;

import org.springframework.ai.tool.ToolCallback;
import reactor.core.publisher.Flux;

import java.util.List;

/**
 * The single seam between the application and a language-model provider.
 *
 * <p>Swap providers by changing the implementation (or the Spring AI starter behind it). Nothing else
 * in the app depends on a provider SDK. The model interprets and explains; it never sets prices,
 * scores or basket totals.
 */
public interface LlmClient {

    /** {@code false} when no provider is configured, so callers can degrade gracefully. */
    boolean isConfigured();

    /**
     * Streams the reply as text chunks. Tool callbacks may be invoked during generation.
     * Errors are signalled through the returned {@link Flux}.
     */
    Flux<String> stream(List<ChatTurn> turns, List<ToolCallback> tools);

    /**
     * Blocking, non-streaming call that returns the whole reply. Used for short structured tasks such as
     * reading a shopping request into fields. Errors are thrown to the caller.
     */
    default String complete(List<ChatTurn> turns) {
        List<String> chunks = stream(turns, List.of()).collectList().block();
        return chunks == null ? "" : String.join("", chunks);
    }
}
