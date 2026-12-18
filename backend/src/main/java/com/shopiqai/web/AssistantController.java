package com.shopiqai.web;

import com.shopiqai.assistant.AssistantEvent;
import com.shopiqai.assistant.AssistantService;
import com.shopiqai.assistant.SearchContext;
import com.shopiqai.config.AppProperties;
import com.shopiqai.domain.CategoryRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Streams an assistant reply over Server-Sent Events. Events: {@code citations}, {@code tool},
 * {@code token}, {@code error}, {@code done}.
 */
@RestController
@RequestMapping("/api/assistant")
public class AssistantController {

    private static final Logger log = LoggerFactory.getLogger(AssistantController.class);
    private static final Pattern SESSION_ID = Pattern.compile("[A-Za-z0-9-]{8,64}");
    private static final long STREAM_TIMEOUT_MS = 120_000L;

    /** Products the user selected for comparison, up to {@value #MAX_SELECTED}. */
    static final int MAX_SELECTED = 3;
    private static final Pattern PRODUCT_ID = Pattern.compile("[A-Za-z0-9_-]{1,80}");

    /**
     * @param category   optional category key; omitted means detect from the message
     * @param productIds optional ids of products the user has selected, so the assistant can compare them
     * @param context    optional search request and results on the page, so answers are about them
     */
    public record MessageRequest(String message, String category, List<String> productIds, SearchContext context) {}

    private final AssistantService assistant;
    private final AppProperties properties;
    private final CategoryRegistry categories;

    public AssistantController(AssistantService assistant, AppProperties properties, CategoryRegistry categories) {
        this.assistant = assistant;
        this.properties = properties;
        this.categories = categories;
    }

    @PostMapping(value = "/messages", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter message(@RequestHeader(name = "X-Session-Id", required = false) String sessionId,
                              @RequestBody MessageRequest request) {
        if (sessionId == null || !SESSION_ID.matcher(sessionId).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "X-Session-Id header is required");
        }
        if (request == null || request.message() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "message is required");
        }
        if (request.message().length() > properties.assistant().maxMessageChars()) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "message is too long");
        }
        // Checked here, before the stream opens, so an unknown category is a 400 rather than an error event.
        if (request.category() != null && !request.category().isBlank()) {
            categories.require(request.category().trim());
        }
        List<String> productIds = request.productIds() == null ? List.of() : request.productIds();
        if (productIds.size() > MAX_SELECTED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "at most " + MAX_SELECTED + " products can be selected");
        }
        if (productIds.stream().anyMatch(id -> !validId(id))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "product ids are not valid");
        }
        SearchContext context = request.context();
        if (context != null) {
            if (context.products().stream().anyMatch(shown -> !validId(shown.id()))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "product ids in the context are not valid");
            }
            if (context.category() != null && !context.category().isBlank()) {
                categories.require(context.category().trim());
            }
        }

        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        Thread.ofVirtual().name("assistant-" + sessionId).start(() -> {
            try {
                assistant.chat(sessionId, request.message(), request.category(), productIds, context,
                        event -> send(emitter, event));
                emitter.complete();
            } catch (RuntimeException e) {
                log.warn("Assistant stream ended with {}", e.getClass().getSimpleName());
                emitter.completeWithError(e);
            }
        });
        return emitter;
    }

    private static boolean validId(String id) {
        return id != null && PRODUCT_ID.matcher(id).matches();
    }

    private static void send(SseEmitter emitter, AssistantEvent event) {
        try {
            synchronized (emitter) {
                emitter.send(SseEmitter.event()
                        .name(event.eventName())
                        .data(event, MediaType.APPLICATION_JSON));
            }
        } catch (IOException e) {
            // The client went away; the assistant will finish its work without a listener.
            log.debug("SSE client disconnected");
        }
    }
}
