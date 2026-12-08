package com.example.rulebook.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.example.rulebook.llm.LlmClient;
import com.example.rulebook.llm.LlmClient.LlmResult;
import com.example.rulebook.llm.LlmException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class AskControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    LlmClient llm; // offline: no real model in tests

    @BeforeEach
    void cannedAnswer() {
        when(llm.complete(any())).thenReturn(new LlmResult("""
                {"status":"ANSWERED","answer":"At least 5 years.",
                 "citations":[{"doc":"RB-05-member-conduct.md",
                               "quote":"Members must keep order records for at least 5 years"}]}
                """, 300, 20));
    }

    @Test
    void rulebookQuestionIsAnsweredEndToEnd() throws Exception {
        mvc.perform(post("/ask").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"How long must order records be kept?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ANSWERED"))
                .andExpect(jsonPath("$.citations[0].doc").value("RB-05-member-conduct.md"))
                .andExpect(jsonPath("$.tokens.in").value(300))
                .andExpect(jsonPath("$.tokens.out").value(20));
    }

    @Test
    void llmFailureIs502WithoutLeakingDetails() throws Exception {
        when(llm.complete(any())).thenThrow(new LlmException("upstream said: key sk-secret invalid", null));
        mvc.perform(post("/ask").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"How long must order records be kept?\"}"))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error").value("The answering service is unavailable. Please try again."));
    }

    @Test
    void healthIsUp() throws Exception {
        mvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.docs").value(6))
                .andExpect(jsonPath("$.llm").exists());
    }

    @Test
    void askReturnsResponseShape() throws Exception {
        mvc.perform(post("/ask").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"What are the trading hours?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").exists())
                .andExpect(jsonPath("$.citations").isArray())
                .andExpect(jsonPath("$.latency_ms").isNumber())
                .andExpect(jsonPath("$.tokens.in").isNumber())
                .andExpect(jsonPath("$.tokens.out").isNumber());
    }

    @Test
    void adviceQuestionIsRefused() throws Exception {
        mvc.perform(post("/ask").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"Should I buy LSEG shares before results?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUSED"))
                .andExpect(jsonPath("$.citations").isEmpty());
    }

    @Test
    void offTopicQuestionIsNotInRulebook() throws Exception {
        mvc.perform(post("/ask").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\":\"What is the capital of France?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NOT_IN_RULEBOOK"))
                .andExpect(jsonPath("$.citations").isEmpty());
    }

    @Test
    void missingQuestionFieldIs400() throws Exception {
        mvc.perform(post("/ask").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("question: must not be blank"));
    }

    @Test
    void blankQuestionIs400() throws Exception {
        mvc.perform(post("/ask").contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void missingBodyIs400() throws Exception {
        mvc.perform(post("/ask").contentType(MediaType.APPLICATION_JSON).content(""))
                .andExpect(status().isBadRequest());
    }

    @Test
    void tooLongQuestionIs400() throws Exception {
        String q = "a".repeat(1001);
        mvc.perform(post("/ask").contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"" + q + "\"}"))
                .andExpect(status().isBadRequest());
    }
}
