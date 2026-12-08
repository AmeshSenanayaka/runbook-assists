package com.example.rulebook.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.output.TokenUsage;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Offline: the LangChain4j ChatModel is mocked; no network, no key. */
class OpenAiLlmClientTest {

    final Prompt prompt = new Prompt("SYSTEM RULES", "<question-x>q</question-x>", Set.of("RB-03-order-types.md"), "x");

    @Test
    void sendsSystemAndUserMessagesAndMapsTextAndTokens() {
        ChatModel model = mock(ChatModel.class);
        when(model.chat(anyList())).thenReturn(ChatResponse.builder()
                .aiMessage(AiMessage.from("{\"status\":\"NOT_IN_RULEBOOK\"}"))
                .tokenUsage(new TokenUsage(321, 12))
                .build());

        LlmClient.LlmResult r = new OpenAiLlmClient(model).complete(prompt);

        assertThat(r.content()).isEqualTo("{\"status\":\"NOT_IN_RULEBOOK\"}");
        assertThat(r.tokensIn()).isEqualTo(321);
        assertThat(r.tokensOut()).isEqualTo(12);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ChatMessage>> sent = ArgumentCaptor.forClass(List.class);
        verify(model).chat(sent.capture());
        assertThat(sent.getValue()).containsExactly(SystemMessage.from("SYSTEM RULES"),
                UserMessage.from("<question-x>q</question-x>"));
    }

    @Test
    void missingTokenUsageCountsAsZero() {
        ChatModel model = mock(ChatModel.class);
        when(model.chat(anyList())).thenReturn(ChatResponse.builder().aiMessage(AiMessage.from("{}")).build());

        LlmClient.LlmResult r = new OpenAiLlmClient(model).complete(prompt);
        assertThat(r.tokensIn()).isZero();
        assertThat(r.tokensOut()).isZero();
    }

    @Test
    void upstreamFailureBecomesLlmException() {
        ChatModel model = mock(ChatModel.class);
        when(model.chat(anyList())).thenThrow(new RuntimeException("429 rate limited"));

        assertThatThrownBy(() -> new OpenAiLlmClient(model).complete(prompt))
                .isInstanceOf(LlmException.class).hasMessageContaining("OpenAI call failed");
    }

    @Test
    void missingApiKeyFailsPerRequestWithoutCallingOut() {
        OpenAiLlmClient client = OpenAiLlmClient.create(new LlmProperties("", "gpt-4o-mini", 20, 2, 600));
        assertThat(client.isConfigured()).isFalse();
        assertThatThrownBy(() -> client.complete(prompt))
                .isInstanceOf(LlmException.class).hasMessageContaining("OPENAI_API_KEY is not set");
    }

    @Test
    void presentApiKeyBuildsARealModelWithoutCallingOut() {
        OpenAiLlmClient client = OpenAiLlmClient.create(new LlmProperties("test-key-not-real", "gpt-4o-mini", 20, 2, 600));
        assertThat(client.isConfigured()).isTrue();
    }
}
