package io.jmjlabs.ssg;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class FrontmatterParser {
    private FrontmatterParser() {}

    public record ParsedDocument(
            Map<String, String> scalars,
            Map<String, List<String>> lists,
            String markdownBody
    ) {}

    public static ParsedDocument parse(String rawContent) {
        if (rawContent == null) {
            throw new IllegalArgumentException("rawContent cannot be null");
        }
        String normalized = rawContent.replace("\r\n", "\n");
        Map<String, String> scalars = new LinkedHashMap<>();
        Map<String, List<String>> lists = new LinkedHashMap<>();

        if (!normalized.startsWith("---\n")) {
            return new ParsedDocument(scalars, lists, normalized);
        }

        int endFence = normalized.indexOf("\n---\n", 4);
        int bodyOffset;
        if (endFence >= 0) {
            bodyOffset = endFence + 5;
        } else if (normalized.endsWith("\n---")) {
            endFence = normalized.length() - 4;
            bodyOffset = normalized.length();
        } else {
            throw new SsgException("Unterminated YAML frontmatter block (missing closing '---')");
        }

        String header = normalized.substring(4, endFence);
        String activeListKey = null;

        for (String line : header.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            if (trimmed.startsWith("- ") && activeListKey != null) {
                lists.get(activeListKey).add(unquote(trimmed.substring(2).trim()));
                continue;
            }
            int colon = trimmed.indexOf(':');
            if (colon <= 0) {
                throw new SsgException("Malformed frontmatter entry: " + trimmed);
            }
            String key = trimmed.substring(0, colon).trim();
            String val = trimmed.substring(colon + 1).trim();
            activeListKey = null;

            if (val.isEmpty()) {
                activeListKey = key;
                lists.put(key, new ArrayList<>());
            } else if (val.startsWith("[") && val.endsWith("]")) {
                String inner = val.substring(1, val.length() - 1).trim();
                List<String> items = new ArrayList<>();
                if (!inner.isEmpty()) {
                    for (String part : inner.split(",")) {
                        items.add(unquote(part.trim()));
                    }
                }
                lists.put(key, items);
            } else {
                scalars.put(key, unquote(val));
            }
        }

        return new ParsedDocument(scalars, lists, normalized.substring(bodyOffset));
    }

    private static String unquote(String s) {
        if (s.length() >= 2 && ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("'") && s.endsWith("'")))) {
            return s.substring(1, s.length() - 1);
        }
        return s;
    }
}
