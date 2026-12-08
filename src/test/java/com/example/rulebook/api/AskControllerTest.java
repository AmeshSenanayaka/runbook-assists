package com.example.rulebook.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class AskControllerTest {

    @Autowired
    MockMvc mvc;

    @Test
    void healthIsUp() throws Exception {
        mvc.perform(get("/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.docs").value(6));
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
