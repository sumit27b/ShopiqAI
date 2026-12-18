package com.shopiqai.assistant;

import com.shopiqai.assistant.AssistantEvent.Citation;
import com.shopiqai.config.AppProperties;
import com.shopiqai.domain.Category;
import com.shopiqai.domain.CategoryRegistry;
import com.shopiqai.knowledge.KnowledgeRetriever;
import com.shopiqai.knowledge.KnowledgeRetriever.Evidence;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Answers a buying or specification question.
 *
 * <p>Order of work: check the session's request budget, retrieve knowledge-base evidence, then ask
 * the model with the evidence and the catalogue tools. Retrieval happens before the model call, so
 * "not covered" can be reported without guessing. The model's text is streamed as it arrives.
 */
@Service
public class AssistantService {

    private static final Logger log = LoggerFactory.getLogger(AssistantService.class);

    static final String UNAVAILABLE = "Assistant unavailable, try again.";
    static final String LIMIT_REACHED =
            "This session has reached its request limit. Start a new session to continue.";
    static final String NOT_COVERED =
            "The knowledge base does not cover this question, so I can't answer it from the guides. "
                    + "Try asking about buying terms, specifications, or the catalogue.";
    static final Duration CALL_TIMEOUT = Duration.ofSeconds(90);

    static final String SYSTEM_PROMPT = """
            You are the ShopIQ AI shopping assistant, helping users find, compare, and understand products.
            Rules:
            1. For buying advice and specification terms, use the numbered knowledge-base excerpts and cite them inline like [1]. If a general buying question is not covered by the excerpts and cannot be answered by the catalogue tools, say the knowledge base does not cover it. Do not guess.
            2. For product searches, prices, specs, comparisons, value scores, or basket recommendations, always call the provided tools (`search_products`, `get_product_details`, `compare_products`, `optimise_basket`). Never invent or guess a price, score, or product.
            3. When `search_products` returns live store listings alongside sample data, highlight the best live options first (with their exact price in ₹, store/source label, and value score) and mention notable sample or budget alternatives if helpful.
            4. Use `compare_products` (with 2 to 3 valid product IDs) or `get_product_details` (with 1 product ID) when the user asks for a comparison, deep dive, or trade-offs between specific models. Note that live Serper listings (`live-*`) can be any product type (e.g. laptops, shoes, phones, monitors, headphones) even when the fallback category label is `headphones`—always compare the actual products by their names, prices, stores, and available details, and ignore irrelevant `headphones` attributes when the products are another type.
            5. Keep answers well-structured, concise, and practical. Note that text is model-generated and prices come from the listed source and retrieval time.
            """;

    private final LlmClient llm;
    private final KnowledgeRetriever retriever;
    private final SessionStore sessions;
    private final ToolCallbackProvider tools;
    private final AppProperties properties;
    private final CategoryRegistry categories;

    public AssistantService(LlmClient llm, KnowledgeRetriever retriever, SessionStore sessions,
                            ToolCallbackProvider tools, AppProperties properties, CategoryRegistry categories) {
        this.llm = llm;
        this.retriever = retriever;
        this.sessions = sessions;
        this.tools = tools;
        this.properties = properties;
        this.categories = categories;
    }

    /**
     * Handles one user message and pushes events to {@code sink}. Blocks until the reply is complete.
     * Call from a worker thread, not from the request thread that holds the HTTP connection open.
     *
     * @param category the requested category key; blank means detect one from the message. When neither
     *                 applies, the guides of every category are searched.
     * @throws IllegalArgumentException for an unknown category key
     */
    public void chat(String sessionId, String message, String category, Consumer<AssistantEvent> sink) {
        chat(sessionId, message, category, List.of(), sink);
    }

    /**
     * As {@link #chat(String, String, String, Consumer)}, and the user's selected products are named to the
     * model so that a request to compare or choose between them is answered with {@code compare_products}.
     *
     * @param productIds ids of products the user selected; empty when none
     */
    public void chat(String sessionId, String message, String category, List<String> productIds,
                     Consumer<AssistantEvent> sink) {
        chat(sessionId, message, category, productIds, null, sink);
    }

    /**
     * As above, and the search request and results the user is looking at are described to the model, so that
     * questions such as "which is the best value?" are answered about those results.
     *
     * @param context the search on the page, or null when there is none
     */
    public void chat(String sessionId, String message, String category, List<String> productIds,
                     SearchContext context, Consumer<AssistantEvent> sink) {
        String text = message == null ? "" : message.trim();
        if (text.isEmpty()) {
            sink.accept(new AssistantEvent.Error("Type a question first."));
            return;
        }
        if (text.length() > properties.assistant().maxMessageChars()) {
            sink.accept(new AssistantEvent.Error("Message is longer than "
                    + properties.assistant().maxMessageChars() + " characters."));
            return;
        }
        String categoryKey = categoryKey(category, text);
        if (!sessions.tryReserveRequest(sessionId)) {
            sink.accept(new AssistantEvent.Error(LIMIT_REACHED));
            return;
        }

        List<Evidence> evidence = retriever.retrieve(text, categoryKey);
        List<Citation> citations = citations(evidence);
        if (!citations.isEmpty()) {
            sink.accept(new AssistantEvent.Citations(citations));
        }

        if (!llm.isConfigured()) {
            sink.accept(new AssistantEvent.Error(
                    "The language model is not configured, so the assistant is in offline mode."));
            if (citations.isEmpty()) {
                sink.accept(new AssistantEvent.Token(NOT_COVERED));
            } else {
                sink.accept(new AssistantEvent.Token(offlineAnswer(citations)));
            }
            sink.accept(new AssistantEvent.Done());
            return;
        }

        List<ChatTurn> turns = new ArrayList<>();
        turns.add(ChatTurn.system(SYSTEM_PROMPT));
        if (context != null) {
            turns.add(ChatTurn.system(contextNote(context)));
        }
        if (!productIds.isEmpty()) {
            turns.add(ChatTurn.system(selectionNote(productIds)));
        }
        turns.addAll(sessions.recentTurns(sessionId));
        turns.add(ChatTurn.user(withEvidence(text, citations, categoryKey)));

        List<ToolCallback> observed = new ArrayList<>();
        for (ToolCallback tool : tools.getToolCallbacks()) {
            observed.add(new ObservedToolCallback(tool, sink));
        }

        StringBuilder reply = new StringBuilder();
        try {
            llm.stream(turns, observed)
                    .doOnNext(chunk -> {
                        if (chunk != null && !chunk.isEmpty()) {
                            reply.append(chunk);
                            sink.accept(new AssistantEvent.Token(chunk));
                        }
                    })
                    .blockLast(CALL_TIMEOUT);
            sessions.recordExchange(sessionId, text, reply.toString());
            sink.accept(new AssistantEvent.Done());
        } catch (RuntimeException e) {
            // Log the failure type only: the message text is user content and is not logged.
            log.warn("Assistant call failed ({})", e.getClass().getSimpleName());
            sink.accept(new AssistantEvent.Error(UNAVAILABLE));
        }
    }

    static String contextNote(SearchContext context) {
        StringBuilder note = new StringBuilder("The user is looking at search results on the page.");
        if (context.query() != null && !context.query().isBlank()) {
            note.append(" Search request: \"").append(context.query()).append("\".");
        }
        if (context.minBudget() != null || context.budget() != null) {
            note.append(" Price asked: ");
            if (context.minBudget() != null) note.append("from ₹").append(plain(context.minBudget())).append(' ');
            if (context.budget() != null) note.append("up to ₹").append(plain(context.budget()));
            note.append('.');
        }
        if (context.products().isEmpty()) {
            note.append(" No products are shown on the page for this request.");
        } else {
            note.append(" Results shown, best first:\n");
            int n = 1;
            for (SearchContext.Shown shown : context.products()) {
                note.append('[').append(n++).append("] id=").append(shown.id())
                        .append(" \"").append(shown.name()).append("\" price ₹")
                        .append(shown.price() == null ? "unknown" : plain(shown.price()));
                if (shown.score() != null) note.append(" value score ").append(shown.score()).append("/100");
                note.append('\n');
            }
        }
        note.append("When the user asks a follow-up question (such as 'these', 'this', 'best value', 'most comfort?', or 'which is best?'), ")
                .append("answer about the products listed above on the page first—do NOT switch to a different product type like headphones. ")
                .append("Use get_product_details (1 id) or compare_products (2 to 3 ids) with the exact ids above if needed. ")
                .append("Only call search_products if the user explicitly asks to search for more or different items, and always keep the ")
                .append("current search topic ('").append(context.query() == null ? "" : context.query())
                .append("') in the query so the product type does not change. Use only the prices and scores listed or ")
                .append("returned by a tool; never invent them.");
        return note.toString();
    }

    private static String plain(java.math.BigDecimal amount) {
        return amount.stripTrailingZeros().toPlainString();
    }

    static String selectionNote(List<String> productIds) {
        return "The user has selected these products for comparison, by id: " + String.join(", ", productIds)
                + ". When they ask to compare, choose between, or explain these products, call compare_products "
                + "with exactly these ids, and base every price and score on that tool output.";
    }

    static List<Citation> citations(List<Evidence> evidence) {
        List<Citation> result = new ArrayList<>();
        for (int i = 0; i < evidence.size(); i++) {
            Evidence e = evidence.get(i);
            result.add(new Citation(i + 1, e.docTitle(), e.section(), e.sourcePath(), excerpt(e.text())));
        }
        return result;
    }

    /** The category to search and to pass to tools: an explicit key, else one named in the text, else none. */
    private String categoryKey(String requested, String text) {
        if (requested != null && !requested.isBlank()) {
            return categories.require(requested.trim()).key();
        }
        return categories.detect(text).map(Category::key).orElse(null);
    }

    static String withEvidence(String question, List<Citation> citations, String categoryKey) {
        StringBuilder prompt = new StringBuilder();
        if (citations.isEmpty()) {
            prompt.append("No knowledge-base excerpts matched this question.\n\n");
        } else {
            prompt.append("Knowledge-base excerpts:\n");
            for (Citation c : citations) {
                prompt.append('[').append(c.number()).append("] ")
                        .append(c.docTitle()).append(" - ").append(c.section())
                        .append(" (").append(c.sourcePath()).append(")\n")
                        .append(c.excerpt()).append("\n\n");
            }
        }
        if (categoryKey != null) {
            prompt.append("Product category for catalogue tools: ").append(categoryKey).append("\n\n");
        }
        prompt.append("Question: ").append(question);
        return prompt.toString();
    }

    static String offlineAnswer(List<Citation> citations) {
        StringBuilder answer = new StringBuilder("Matching guide excerpts:\n");
        for (Citation c : citations) {
            // The excerpt already starts with its section heading, so only the document is added here.
            answer.append('[').append(c.number()).append("] ")
                    .append(c.docTitle()).append(" (").append(c.sourcePath()).append("): ")
                    .append(c.excerpt()).append('\n');
        }
        return answer.toString().trim();
    }

    static String excerpt(String text) {
        String single = text.replaceAll("\\s+", " ").trim();
        return single.length() <= 300 ? single : single.substring(0, 297) + "...";
    }
}
