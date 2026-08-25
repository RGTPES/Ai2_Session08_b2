# Session 08 - Bài 2: Chiến lược chunking tài liệu CRM

Project định nghĩa hai Spring bean cùng kiểu `TextSplitter`:

- `tokenBasedTextSplitter`: dùng `TokenTextSplitter` có sẵn của Spring AI, phù hợp quy trình tuần tự Loại A.
- `headerBasedTextSplitter`: implementation tại ứng dụng, chia theo cây tiêu đề Markdown và lặp lại tiêu đề cha, phù hợp quy chế Loại B.

Spring AI 2.0 chỉ có `TokenTextSplitter` là subclass dựng sẵn của `TextSplitter`; vì vậy project hiện thực `MarkdownHeaderTextSplitter` thay vì sử dụng một class không tồn tại trong framework.

## Mã cấu hình Java

```java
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
        return new MarkdownHeaderTextSplitter(3, 4_000, 250);
    }
}
```

## So sánh trên hai loại tài liệu

| Tài liệu | Token-based Chunking | Header-based Chunking |
|---|---|---|
| Loại A – ưu điểm | Kích thước khá đồng đều, phù hợp giới hạn embedding; hoạt động dù “Bước 1...” chỉ là text/list chứ không phải heading; dễ dự đoán chi phí và số vector. | Nếu mỗi bước được chuẩn hóa thành heading, mỗi chunk bám đúng một bước và dễ gắn metadata số bước. |
| Loại A – nhược điểm | Có thể cắt giữa hai bước hoặc giữa điều kiện và hành động; chunk cố định không hiểu quan hệ tuần tự. Cần giữ newline, chọn kích thước đủ lớn và tránh chunk quá nhỏ. | Với tài liệu hiện tại chỉ dùng danh sách “Bước 1...”, không có `#`, splitter không thấy biên cấu trúc và có thể trả cả file thành một chunk; quá lớn cho embedding. |
| Loại B – ưu điểm | Vẫn giới hạn được đầu vào cho điều/chương rất dài; các chunk tương đối đồng đều, thuận lợi batching. | Tôn trọng `# Chương`, `## Điều`; một điều không bị trộn tùy tiện với điều khác; tiêu đề cha được lặp trong chunk nên kết quả tự mô tả và retrieval chính xác hơn. |
| Loại B – nhược điểm | Có thể cắt mất quan hệ Chương–Điều, tách định nghĩa khỏi ngoại lệ và trộn cuối Điều 1 với đầu Điều 2; phải bổ sung metadata/prefix để cứu ngữ cảnh. | Kích thước không đồng đều; một điều cực dài vẫn vượt context model. Implementation này có safety limit 4.000 ký tự và overlap 250 ký tự để xử lý trường hợp đó. |
| Khuyến nghị | Chiến lược chính cho Loại A; tốt hơn nữa nếu tiền xử lý nhóm các bước phụ thuộc trước khi split. | Chiến lược chính cho Loại B; có thể áp dụng token splitter lần hai cho section quá dài trong hệ thống lớn. |

## Bảo vệ ngữ cảnh

### Loại A: token-based

- `chunkSize = 800`: đủ chứa nhiều bước ngắn liên tiếp, giảm xác suất tách điều kiện khỏi bước kế tiếp.
- `minChunkSizeChars = 300`: khi cửa sổ vượt 800 token và splitter tìm dấu ngắt, nó không chọn dấu câu quá sớm trước 300 ký tự. Vì vậy chunk ít bị co thành một mẩu rất nhỏ, giữ được nhiều câu/bước liên quan hơn.
- `keepSeparator = true` cùng punctuation `\n`: giữ đường biên dòng và nhãn `Bước n`, giúp mô hình nhận ra thứ tự.
- `minChunkLengthToEmbed = 80`: loại mẩu đầu ra quá ngắn; tham số này khác `minChunkSizeChars`.

`minChunkSizeChars` không tạo overlap và không thể bảo đảm tuyệt đối một bước không bị cắt nếu riêng bước đó quá dài. Với dữ liệu quan trọng, nên chuẩn hóa mỗi bước thành một đơn vị trước khi đưa qua token splitter hoặc thêm overlap ở tầng pipeline.

### Loại B: header-based

`MarkdownHeaderTextSplitter` duy trì cây tiêu đề đang hoạt động. Chunk của `## Điều 2` được prefix lại bằng cả `# Chương I` và `## Điều 2`, nên chunk vẫn mang nghĩa khi được lấy độc lập từ vector database. Nếu một Điều dài hơn 4.000 ký tự, nó được chia nhỏ với overlap 250 ký tự và mọi phần vẫn nhận lại đầy đủ header ancestry.

## Chạy kiểm thử

```powershell
.\gradlew.bat clean test
```

Test khởi tạo `AnnotationConfigApplicationContext`, lấy cả hai bean theo tên và xác nhận có đúng hai bean `TextSplitter`. Log chạy thật được ghi bên dưới sau khi kiểm thử.

### Log console thực tế ngày 25/08/2026

```text
TextSplitterConfigurationTest > headerSplitterRepeatsParentHeadingContext() STANDARD_OUT
    12:30:43.950 [Test worker] INFO org.springframework.ai.transformer.splitter.TextSplitter -- Splitting up document into 2 chunks.

TextSplitterConfigurationTest > headerSplitterRepeatsParentHeadingContext() PASSED
TextSplitterConfigurationTest > tokenSplitterKeepsStepLabelsAndSeparators() PASSED

TextSplitterConfigurationTest > registersBothTextSplitterBeansInSpringContext() STANDARD_OUT
    12:30:44.898 [Test worker] INFO com.example.crm.config.TextSplitterConfigurationTest -- Spring Context started successfully
    12:30:44.898 [Test worker] INFO com.example.crm.config.TextSplitterConfigurationTest -- Registered TextSplitter bean: tokenBasedTextSplitter -> TokenTextSplitter
    12:30:44.899 [Test worker] INFO com.example.crm.config.TextSplitterConfigurationTest -- Registered TextSplitter bean: headerBasedTextSplitter -> MarkdownHeaderTextSplitter
    12:30:44.899 [Test worker] INFO com.example.crm.config.TextSplitterConfigurationTest -- Total TextSplitter beans: 2

TextSplitterConfigurationTest > registersBothTextSplitterBeansInSpringContext() PASSED
BUILD SUCCESSFUL in 34s
```

## Tài liệu tham khảo

- [Spring AI ETL Pipeline và TokenTextSplitter](https://docs.spring.io/spring-ai/reference/api/etl-pipeline.html)
- [Spring AI TextSplitter API](https://docs.spring.io/spring-ai/docs/current/api/org/springframework/ai/transformer/splitter/TextSplitter.html)
