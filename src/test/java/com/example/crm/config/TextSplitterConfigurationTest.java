package com.example.crm.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import com.example.crm.splitter.MarkdownHeaderTextSplitter;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TextSplitter;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

class TextSplitterConfigurationTest {

    private static final Logger log = LoggerFactory.getLogger(TextSplitterConfigurationTest.class);

    @Test
    void registersBothTextSplitterBeansInSpringContext() {
        try (AnnotationConfigApplicationContext context =
                     new AnnotationConfigApplicationContext(TextSplitterConfiguration.class)) {

            TextSplitter tokenSplitter = context.getBean("tokenBasedTextSplitter", TextSplitter.class);
            TextSplitter headerSplitter = context.getBean("headerBasedTextSplitter", TextSplitter.class);

            assertThat(tokenSplitter).isInstanceOf(TokenTextSplitter.class);
            assertThat(headerSplitter).isInstanceOf(MarkdownHeaderTextSplitter.class);
            assertThat(context.getBeansOfType(TextSplitter.class)).hasSize(2);

            log.info("Spring Context started successfully");
            log.info("Registered TextSplitter bean: tokenBasedTextSplitter -> {}",
                    tokenSplitter.getClass().getSimpleName());
            log.info("Registered TextSplitter bean: headerBasedTextSplitter -> {}",
                    headerSplitter.getClass().getSimpleName());
            log.info("Total TextSplitter beans: {}", context.getBeansOfType(TextSplitter.class).size());
        }
    }

    @Test
    void headerSplitterRepeatsParentHeadingContext() {
        TextSplitter splitter = new TextSplitterConfiguration().headerBasedTextSplitter();
        Document regulation = new Document("""
                # Chương I - Quy định chung
                ## Điều 1 - Phạm vi
                Quy định áp dụng cho toàn bộ hội viên.
                ## Điều 2 - Xếp hạng
                Hội viên được xếp hạng theo điểm tích lũy.
                """);

        List<Document> chunks = splitter.split(regulation);

        assertThat(chunks).hasSize(2);
        assertThat(chunks.get(0).getText())
                .contains("# Chương I - Quy định chung", "## Điều 1 - Phạm vi");
        assertThat(chunks.get(1).getText())
                .contains("# Chương I - Quy định chung", "## Điều 2 - Xếp hạng");
    }

    @Test
    void tokenSplitterKeepsStepLabelsAndSeparators() {
        TextSplitter splitter = new TextSplitterConfiguration().tokenBasedTextSplitter();
        Document refundProcess = new Document("""
                Bước 1: Xác minh mã đơn hàng và danh tính khách hàng.
                Bước 2: Kiểm tra trạng thái giao hàng và điều kiện hoàn tiền.
                Bước 3: Ghi nhận lý do, bằng chứng và phương thức nhận tiền.
                Bước 4: Trình phê duyệt và thông báo kết quả cho khách hàng.
                """);

        List<Document> chunks = splitter.split(refundProcess);
        String combined = chunks.stream().map(Document::getText).reduce("", String::concat);

        assertThat(chunks).isNotEmpty();
        assertThat(combined).contains("Bước 1", "Bước 2", "Bước 3", "Bước 4");
    }
}
