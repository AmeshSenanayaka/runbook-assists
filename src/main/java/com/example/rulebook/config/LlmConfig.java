package com.example.rulebook.config;

import com.example.rulebook.llm.LlmClient;
import com.example.rulebook.llm.LlmProperties;
import com.example.rulebook.llm.OpenAiLlmClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class LlmConfig {

    private static final Logger log = LoggerFactory.getLogger(LlmConfig.class);

    @Bean
    public LlmClient llmClient(LlmProperties props) {
        if (!props.hasApiKey()) {
            log.warn("event=llm_not_configured detail=\"OPENAI_API_KEY is not set; /ask will return 502 for "
                    + "questions that reach the model\"");
        } else {
            log.info("event=llm_ready provider=openai model={} timeout_s={} max_retries={}", props.model(),
                    props.timeoutSeconds(), props.maxRetries());
        }
        return OpenAiLlmClient.create(props);
    }
}
