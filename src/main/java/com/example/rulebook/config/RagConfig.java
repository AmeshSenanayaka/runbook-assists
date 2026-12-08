package com.example.rulebook.config;

import com.example.rulebook.rag.Rulebook;
import com.example.rulebook.rag.RulebookDoc;
import com.example.rulebook.rag.RulebookLoader;
import com.example.rulebook.rag.TfIdfRetriever;
import java.io.IOException;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RagConfig {

    private static final Logger log = LoggerFactory.getLogger(RagConfig.class);

    /** Loaded once at startup; the app fails fast if the rulebook is missing. */
    @Bean
    public Rulebook rulebook(RagProperties props) throws IOException {
        Rulebook rb = RulebookLoader.load(Path.of(props.rulebookDir()));
        log.info("event=rulebook_loaded dir={} docs={} chunks={}", props.rulebookDir(), rb.docs().size(),
                rb.chunks().size());
        rb.docs().stream().filter(RulebookDoc::isSuperseded).forEach(d -> log.info(
                "event=doc_superseded doc={} version={} supersededBy={}", d.id(), d.version(), d.supersededBy()));
        return rb;
    }

    @Bean
    public TfIdfRetriever retriever(Rulebook rulebook, RagProperties props) {
        log.info("event=retriever_ready topK={} minScore={}", props.topK(), props.minScore());
        return new TfIdfRetriever(rulebook, props.topK(), props.minScore());
    }
}
