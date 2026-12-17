package com.shopiqai.assistant;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.metadata.ToolMetadata;

import java.util.function.Consumer;

/**
 * Wraps a tool so each call reports "started" and "finished" or "failed" to the stream.
 * The wrapped tool's behaviour is unchanged.
 */
final class ObservedToolCallback implements ToolCallback {

    private final ToolCallback delegate;
    private final Consumer<AssistantEvent> sink;

    ObservedToolCallback(ToolCallback delegate, Consumer<AssistantEvent> sink) {
        this.delegate = delegate;
        this.sink = sink;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return delegate.getToolDefinition();
    }

    @Override
    public ToolMetadata getToolMetadata() {
        return delegate.getToolMetadata();
    }

    @Override
    public String call(String toolInput) {
        String name = getToolDefinition().name();
        sink.accept(new AssistantEvent.ToolActivity(name, "started"));
        try {
            String result = delegate.call(toolInput);
            sink.accept(new AssistantEvent.ToolActivity(name, "finished"));
            return result;
        } catch (RuntimeException e) {
            sink.accept(new AssistantEvent.ToolActivity(name, "failed"));
            throw e;
        }
    }
}
