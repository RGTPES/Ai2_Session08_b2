package com.example.crm.config;

import java.util.List;

import com.example.crm.splitter.MarkdownHeaderTextSplitter;
import org.springframework.ai.transformer.splitter.TextSplitter;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class TextSplitterConfiguration {

    @Bean("tokenBasedTextSplitter")
    public TextSplitter tokenBasedTextSplitter() {
        return TokenTextSplitter.builder()
                .withChunkSize(800)
                .withMinChunkSizeChars(300)
                .withMinChunkLengthToEmbed(80)
                .withMaxNumChunks(10_000)
                .withKeepSeparator(true)
                .withPunctuationMarks(List.of('\n', '.', '?', '!', ';', ':'))
                .build();
    }

    @Bean("headerBasedTextSplitter")
    public TextSplitter headerBasedTextSplitter() {
        return new MarkdownHeaderTextSplitter(
                3,      // Track #, ## and ### as the header ancestry.
                4_000,  // Safety limit for an unusually long article.
                250);   // Character overlap only when that article is oversized.
    }
}
