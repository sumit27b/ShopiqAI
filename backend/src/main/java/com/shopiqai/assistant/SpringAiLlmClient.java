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
        return ChatClient.create(chatModel)
                .prompt()
                .messages(messages)
                .toolCallbacks(tools)
                .options(ChatOptions.builder().maxTokens(maxOutputTokens))
                .stream()
                .content();
    }

    static Message toMessage(ChatTurn turn) {
        return switch (turn.role()) {
            case SYSTEM -> new SystemMessage(turn.content());
            case USER -> new UserMessage(turn.content());
            case ASSISTANT -> new AssistantMessage(turn.content());
        };
    }
}
