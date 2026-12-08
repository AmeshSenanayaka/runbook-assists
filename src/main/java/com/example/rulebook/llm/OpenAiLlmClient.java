package com.example.rulebook.llm;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ResponseFormat;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.model.output.TokenUsage;
import java.time.Duration;
import java.util.List;

/**
 * OpenAI Chat Completions via LangChain4j.
 * JSON mode, temperature 0 (repeatable answers), bounded timeout / retries / output tokens.
 * Request and response logging stay off: prompts contain the question and rulebook text.
 */
public class OpenAiLlmClient implements LlmClient {

    private final ChatModel model; // null when no API key is configured

    OpenAiLlmClient(ChatModel model) {
        this.model = model;
    }

    public static OpenAiLlmClient create(LlmProperties props) {
        if (!props.hasApiKey()) {
            return new OpenAiLlmClient(null);
        }
        return new OpenAiLlmClient(OpenAiChatModel.builder()
                .apiKey(props.apiKey())
                .modelName(props.model())
                .temperature(0.0)
                .responseFormat(ResponseFormat.JSON)
                .maxTokens(props.maxOutputTokens())
                .timeout(Duration.ofSeconds(props.timeoutSeconds()))
                .maxRetries(props.maxRetries())
                .logRequests(false)
                .logResponses(false)
                .build());
    }

    @Override
    public boolean isConfigured() {
        return model != null;
    }

    @Override
    public LlmResult complete(Prompt prompt) {
        if (model == null) {
            throw new LlmException("OPENAI_API_KEY is not set", null);
        }
        ChatResponse response;
        try {
            List<ChatMessage> messages = List.of(SystemMessage.from(prompt.system()), UserMessage.from(prompt.user()));
            response = model.chat(messages);
        } catch (RuntimeException e) { // timeouts, auth, rate limits, 5xx — after LangChain4j's own retries
            throw new LlmException("OpenAI call failed: " + e.getClass().getSimpleName(), e);
        }
        TokenUsage usage = response.tokenUsage();
        return new LlmResult(response.aiMessage().text(),
                usage == null || usage.inputTokenCount() == null ? 0 : usage.inputTokenCount(),
                usage == null || usage.outputTokenCount() == null ? 0 : usage.outputTokenCount());
    }
}
