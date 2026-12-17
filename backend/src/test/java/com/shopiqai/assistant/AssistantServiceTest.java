package com.shopiqai.assistant;

import com.shopiqai.assistant.AssistantEvent.Citations;
import com.shopiqai.assistant.AssistantEvent.Done;
import com.shopiqai.assistant.AssistantEvent.Error;
import com.shopiqai.assistant.AssistantEvent.ToolActivity;
import com.shopiqai.assistant.AssistantEvent.Token;
import com.shopiqai.config.AppProperties;
import com.shopiqai.domain.CategoryRegistry;
import com.shopiqai.knowledge.KnowledgeRetriever;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static com.shopiqai.support.Fixtures.headphonesRegistry;
import static com.shopiqai.support.Fixtures.twoCategoryRegistry;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AssistantServiceTest {

    private static final AppProperties PROPS = new AppProperties(
            null, null, null, null, null,
            new AppProperties.Assistant(3, 6, 500, 1000, 10), null);

    /** Test double for the model seam. Configured or not, with a scripted reply. */
    private static final class FakeLlm implements LlmClient {
        private final boolean configured;
        private final Function<List<ToolCallback>, Flux<String>> reply;
        final List<ChatTurn> lastTurns = new ArrayList<>();
        int calls;

        FakeLlm(boolean configured, Function<List<ToolCallback>, Flux<String>> reply) {
            this.configured = configured;
            this.reply = reply;
        }

        @Override public boolean isConfigured() { return configured; }

        @Override
        public Flux<String> stream(List<ChatTurn> turns, List<ToolCallback> tools) {
            calls++;
            lastTurns.clear();
            lastTurns.addAll(turns);
            return reply.apply(tools);
        }
    }

    private static ToolCallback tool(String name, Function<String, String> body) {
        ToolCallback callback = mock(ToolCallback.class);
        ToolDefinition definition = ToolDefinition.builder().name(name).description("test tool")
                .inputSchema("{\"type\":\"object\"}").build();
        when(callback.getToolDefinition()).thenReturn(definition);
        when(callback.call(any(String.class))).thenAnswer(inv -> body.apply(inv.getArgument(0)));
        return callback;
    }

    private static KnowledgeRetriever retrieverFor() {
        KnowledgeRetriever retriever = mock(KnowledgeRetriever.class);
        when(retriever.retrieve(anyString(), any())).thenReturn(List.of(new KnowledgeRetriever.Evidence(
                "ANC guide", "What ANC means", "knowledge/headphones/buying-guide-anc.md",
                "ANC reduces steady background noise.", 0.4)));
        return retriever;
    }

    private static AssistantService service(LlmClient llm, List<ToolCallback> tools) {
        return service(llm, tools, retrieverFor(), headphonesRegistry());
    }

    private static AssistantService service(LlmClient llm, List<ToolCallback> tools, KnowledgeRetriever retriever,
                                            CategoryRegistry categories) {
        ToolCallbackProvider provider = mock(ToolCallbackProvider.class);
        when(provider.getToolCallbacks()).thenReturn(tools.toArray(ToolCallback[]::new));
        return new AssistantService(llm, retriever, new SessionStore(PROPS), provider, PROPS, categories);
    }

    @Test
    void streamsTokensThenDoneAndCitesTheEvidence() {
        var llm = new FakeLlm(true, tools -> Flux.just("ANC helps [1]", "."));
        var events = new ArrayList<AssistantEvent>();

        service(llm, List.of()).chat("session-1", "What does ANC mean?", null, events::add);

        assertThat(events.get(0)).isInstanceOf(Citations.class);
        assertThat(events).filteredOn(e -> e instanceof Token).hasSize(2);
        assertThat(events.get(events.size() - 1)).isInstanceOf(Done.class);
    }

    @Test
    void toolCallsAreReportedAsStartedAndFinished() {
        var search = tool("search_products", input -> "{\"results\":[]}");
        var llm = new FakeLlm(true, tools -> {
            // Simulate the model calling the first tool during generation.
            tools.get(0).call("{}");
            return Flux.just("Found nothing in budget.");
        });
        var events = new ArrayList<AssistantEvent>();

        service(llm, List.of(search)).chat("session-2", "Find products", null, events::add);

        assertThat(events).contains(new ToolActivity("search_products", "started"),
                new ToolActivity("search_products", "finished"));
    }

    @Test
    void modelFailureShowsTheFriendlyMessageNotTheException() {
        var llm = new FakeLlm(true, tools -> Flux.error(new IllegalStateException("boom: secret detail")));
        var events = new ArrayList<AssistantEvent>();

        service(llm, List.of()).chat("session-3", "Hello there", null, events::add);

        assertThat(events).contains(new Error(AssistantService.UNAVAILABLE));
        assertThat(events).noneMatch(e -> e instanceof Done);
        assertThat(events.toString()).doesNotContain("secret detail");
    }

    @Test
    void unconfiguredModelRunsOfflineWithExcerptsAndSaysSo() {
        var events = new ArrayList<AssistantEvent>();

        service(new FakeLlm(false, tools -> Flux.empty()), List.of())
                .chat("session-4", "What does ANC mean?", null, events::add);

        assertThat(events).anyMatch(e -> e instanceof Error err && err.message().contains("offline mode"));
        assertThat(events).anyMatch(e -> e instanceof Token t && t.text().contains("[1]"));
        assertThat(events.get(events.size() - 1)).isInstanceOf(Done.class);
    }

    @Test
    void sessionRequestLimitStopsFurtherCalls() {
        var llm = new FakeLlm(true, tools -> Flux.just("ok"));
        var assistant = service(llm, List.of());

        for (int i = 0; i < 3; i++) {
            assistant.chat("session-5", "question " + i, null, e -> { });
        }
        var events = new ArrayList<AssistantEvent>();
        assistant.chat("session-5", "one too many", null, events::add);

        assertThat(events).containsExactly(new Error(AssistantService.LIMIT_REACHED));
    }

    @Test
    void requestBeyondTheSessionLimitNeverReachesTheModel() {
        var llm = new FakeLlm(true, tools -> Flux.just("ok"));
        var assistant = service(llm, List.of());
        for (int i = 0; i < 3; i++) {
            assistant.chat("session-8", "question " + i, null, e -> { });
        }
        int callsAtLimit = llm.calls;
        assertThat(callsAtLimit).isPositive();

        var events = new ArrayList<AssistantEvent>();
        assistant.chat("session-8", "one too many", null, events::add);

        assertThat(events).containsExactly(new Error(AssistantService.LIMIT_REACHED));
        assertThat(llm.calls).isEqualTo(callsAtLimit);
    }

    @Test
    void emptyAndOverlongMessagesAreRejectedBeforeAnyCall() {
        var llm = new FakeLlm(true, tools -> Flux.just("ok"));
        var assistant = service(llm, List.of());
        var events = new ArrayList<AssistantEvent>();

        assistant.chat("session-6", "   ", null, events::add);
        assistant.chat("session-6", "x".repeat(1001), null, events::add);

        assertThat(events).hasSize(2).allMatch(e -> e instanceof Error);
        assertThat(llm.lastTurns).isEmpty();
    }

    @Test
    void promptCarriesEvidenceAndAskingNotToGuess() {
        var llm = new FakeLlm(true, tools -> Flux.just("ok"));

        service(llm, List.of()).chat("session-7", "What does ANC mean?", null, e -> { });

        assertThat(llm.lastTurns.get(0).role()).isEqualTo(ChatTurn.Role.SYSTEM);
        assertThat(llm.lastTurns.get(0).content()).contains("Do not guess");
        assertThat(llm.lastTurns.get(llm.lastTurns.size() - 1).content())
                .contains("[1] ANC guide").contains("Question: What does ANC mean?");
    }

    @Test
    void anExplicitCategoryIsSearchedAndNamedInThePrompt() {
        var llm = new FakeLlm(true, tools -> Flux.just("ok"));
        KnowledgeRetriever retriever = retrieverFor();

        service(llm, List.of(), retriever, twoCategoryRegistry())
                .chat("session-9", "How loud is it?", "speakers", e -> { });

        verify(retriever).retrieve("How loud is it?", "speakers");
        assertThat(llm.lastTurns.get(llm.lastTurns.size() - 1).content())
                .contains("Product category for catalogue tools: speakers");
    }

    @Test
    void aCategoryNamedInTheMessageIsDetectedAndOtherwiseEveryGuideIsSearched() {
        var llm = new FakeLlm(true, tools -> Flux.just("ok"));
        KnowledgeRetriever retriever = retrieverFor();
        var assistant = service(llm, List.of(), retriever, twoCategoryRegistry());

        assistant.chat("session-10", "speakers with good bass?", null, e -> { });
        assistant.chat("session-11", "what is a bass reflex port?", null, e -> { });

        verify(retriever).retrieve("speakers with good bass?", "speakers");
        verify(retriever).retrieve("what is a bass reflex port?", null);
    }

    @Test
    void anUnknownExplicitCategoryIsRefused() {
        var assistant = service(new FakeLlm(true, tools -> Flux.just("ok")), List.of());

        assertThatThrownBy(() -> assistant.chat("session-12", "hi there", "soundbars", e -> { }))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unknown category: soundbars. Use one of: headphones.");
    }

    @Test
    void sessionStoreKeepsOnlyTheHistoryWindow() {
        var store = new SessionStore(PROPS);
        for (int i = 0; i < 10; i++) {
            store.recordExchange("abc-session-1", "q" + i, "a" + i);
        }

        var recent = store.recentTurns("abc-session-1");

        assertThat(recent).hasSize(PROPS.assistant().historyWindow() * 2);
        assertThat(recent.get(recent.size() - 1).content()).isEqualTo("a9");
    }

    @Test
    void citationExcerptIsShortened() {
        String longText = "word ".repeat(200);

        assertThat(AssistantService.excerpt(longText).length()).isLessThanOrEqualTo(300);
    }
}
