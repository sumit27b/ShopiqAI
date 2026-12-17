package com.shopiqai.assistant;

import java.util.List;

/** Events streamed to the browser over Server-Sent Events. */
public sealed interface AssistantEvent {

    /** SSE event name, e.g. {@code token} or {@code tool}. */
    String eventName();

    record Citations(List<Citation> citations) implements AssistantEvent {
        public Citations {
            citations = List.copyOf(citations);
        }

        @Override
        public String eventName() {
            return "citations";
        }
    }

    /** A catalogue tool started, finished or failed. Shown as the tool activity indicator. */
    record ToolActivity(String tool, String state) implements AssistantEvent {
        @Override
        public String eventName() {
            return "tool";
        }
    }

    record Token(String text) implements AssistantEvent {
        @Override
        public String eventName() {
            return "token";
        }
    }

    record Error(String message) implements AssistantEvent {
        @Override
        public String eventName() {
            return "error";
        }
    }

    record Done() implements AssistantEvent {
        @Override
        public String eventName() {
            return "done";
        }
    }

    /**
     * One knowledge-base citation. The number matches the [n] markers the model is asked to use.
     */
    record Citation(int number, String docTitle, String section, String sourcePath, String excerpt) {}
}
