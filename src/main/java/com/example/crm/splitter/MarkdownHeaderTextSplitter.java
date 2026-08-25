package com.example.crm.splitter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.ai.transformer.splitter.TextSplitter;
import org.springframework.util.Assert;

/**
 * Splits Markdown at headings and repeats the active heading ancestry in every
 * output chunk. Spring AI 2.0 provides TokenTextSplitter but no header-based
 * TextSplitter implementation, so this application-level strategy fills that
 * role while remaining compatible with the TextSplitter contract.
 */
public final class MarkdownHeaderTextSplitter extends TextSplitter {

    private static final Pattern HEADING = Pattern.compile("^(#{1,6})\\s+(.+?)\\s*$");

    private final int maxHeaderDepth;
    private final int maxSectionChars;
    private final int overlapChars;

    public MarkdownHeaderTextSplitter(int maxHeaderDepth, int maxSectionChars, int overlapChars) {
        Assert.isTrue(maxHeaderDepth >= 1 && maxHeaderDepth <= 6,
                "maxHeaderDepth must be between 1 and 6");
        Assert.isTrue(maxSectionChars > 0, "maxSectionChars must be positive");
        Assert.isTrue(overlapChars >= 0 && overlapChars < maxSectionChars,
                "overlapChars must be non-negative and smaller than maxSectionChars");
        this.maxHeaderDepth = maxHeaderDepth;
        this.maxSectionChars = maxSectionChars;
        this.overlapChars = overlapChars;
    }

    @Override
    protected List<String> splitText(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }

        List<String> chunks = new ArrayList<>();
        String[] activeHeaders = new String[this.maxHeaderDepth];
        StringBuilder sectionBody = new StringBuilder();

        for (String line : text.split("\\R", -1)) {
            Matcher matcher = HEADING.matcher(line);
            if (matcher.matches() && matcher.group(1).length() <= this.maxHeaderDepth) {
                flushSection(chunks, activeHeaders, sectionBody);
                int level = matcher.group(1).length();
                activeHeaders[level - 1] = matcher.group(2).trim();
                Arrays.fill(activeHeaders, level, activeHeaders.length, null);
            }
            else {
                sectionBody.append(line).append('\n');
            }
        }

        flushSection(chunks, activeHeaders, sectionBody);
        return List.copyOf(chunks);
    }

    private void flushSection(List<String> chunks, String[] activeHeaders, StringBuilder body) {
        String content = body.toString().trim();
        body.setLength(0);
        if (content.isEmpty()) {
            return;
        }

        String prefix = headerPrefix(activeHeaders);
        addWithSafetyLimit(chunks, prefix, content);
    }

    private String headerPrefix(String[] activeHeaders) {
        StringBuilder prefix = new StringBuilder();
        for (int index = 0; index < activeHeaders.length; index++) {
            if (activeHeaders[index] != null) {
                prefix.append("#".repeat(index + 1))
                        .append(' ')
                        .append(activeHeaders[index])
                        .append('\n');
            }
        }
        return prefix.toString();
    }

    private void addWithSafetyLimit(List<String> chunks, String prefix, String content) {
        int bodyCapacity = Math.max(1, this.maxSectionChars - prefix.length() - 1);
        if (content.length() <= bodyCapacity) {
            chunks.add((prefix + '\n' + content).trim());
            return;
        }

        int start = 0;
        while (start < content.length()) {
            int candidateEnd = Math.min(content.length(), start + bodyCapacity);
            int end = findParagraphBoundary(content, start, candidateEnd, bodyCapacity);
            chunks.add((prefix + '\n' + content.substring(start, end).trim()).trim());
            if (end == content.length()) {
                break;
            }
            start = Math.max(start + 1, end - this.overlapChars);
        }
    }

    private static int findParagraphBoundary(
            String content, int start, int candidateEnd, int bodyCapacity) {
        if (candidateEnd == content.length()) {
            return candidateEnd;
        }
        int boundary = content.lastIndexOf('\n', candidateEnd);
        int minimumUsefulLength = Math.max(1, bodyCapacity * 3 / 5);
        return boundary >= start + minimumUsefulLength ? boundary : candidateEnd;
    }
}
