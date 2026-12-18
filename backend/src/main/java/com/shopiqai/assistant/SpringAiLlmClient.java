package com.shopiqai.assistant;

import com.shopiqai.config.AppProperties;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.util.List;

/**
 * {@link LlmClient} backed by Spring AI's {@link ChatModel}. The provider is chosen by
 * {@code spring.ai.model.chat}; with the default {@code none} there is no model and
 * {@link #isConfigured()} is {@code false}.
 */
@Component
public class SpringAiLlmClient implements LlmClient {

    private final ChatModel chatModel;
    private final int maxOutputTokens;

    public SpringAiLlmClient(ObjectProvider<ChatModel> chatModel, AppProperties properties) {
        this.chatModel = chatModel.getIfAvailable();
        this.maxOutputTokens = properties.assistant().maxOutputTokens();
    }

    @Override
    public boolean isConfigured() {
        return chatModel != null;
    }

    @Override
    public Flux<String> stream(List<ChatTurn> turns, List<ToolCallback> tools) {
        if (chatModel == null) {
            return Flux.error(new IllegalStateException("No chat model is configured"));
        }
        List<Message> messages = turns.stream().map(SpringAiLlmClient::toMessage).toList();
        ChatClient client = ChatClient.create(chatModel);
        ChatOptions.Builder<?> options = ChatOptions.builder().maxTokens(maxOutputTokens);
        return client.prompt()
                .messages(messages)
                .toolCallbacks(tools)
                .options(options)
                .stream()
                .content()
                .onErrorResume(err -> isStreamingToolCallChunkBug(err)
                        ? Mono.fromCallable(() -> client.prompt()
                                .messages(messages)
                                .toolCallbacks(tools)
                                .options(options)
                                .call()
                                .content())
                                .subscribeOn(Schedulers.boundedElastic())
                                .flux()
                        : Flux.error(err));
    }

    /**
     * Google AI Studio's OpenAI-compatible streaming endpoint can omit {@code index} on tool-call deltas,
     * which causes Spring AI's streaming chunk merger to throw {@code OpenAIInvalidDataException}.
     * Falling back to a non-streaming {@code call()} avoids chunk merging and completes the tool call cleanly.
     */
    private static boolean isStreamingToolCallChunkBug(Throwable err) {
        for (Throwable cur = err; cur != null; cur = cur.getCause()) {
            if (cur.getClass().getSimpleName().equals("OpenAIInvalidDataException")
                    || (cur.getMessage() != null && cur.getMessage().contains("`index` is not set"))) {
                return true;
            }
        }
        return false;
    }

    static Message toMessage(ChatTurn turn) {
        return switch (turn.role()) {
            case SYSTEM -> new SystemMessage(turn.content());
            case USER -> new UserMessage(turn.content());
            case ASSISTANT -> new AssistantMessage(turn.content());
        };
    }
}
