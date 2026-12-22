package io.jmjlabs.ssg;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class MarkdownCompiler {
    private MarkdownCompiler() {}

    public sealed interface BlockNode permits
            BlockNode.Heading,
            BlockNode.Paragraph,
            BlockNode.CodeBlock,
            BlockNode.Blockquote,
            BlockNode.ListBlock,
            BlockNode.TableBlock,
            BlockNode.ThematicBreak {

        record Heading(int level, String id, String rawText) implements BlockNode {}

        record Paragraph(String rawText) implements BlockNode {}

        record CodeBlock(String language, String code) implements BlockNode {}

        record Blockquote(List<BlockNode> children) implements BlockNode {}

        record ListBlock(boolean ordered, List<String> items) implements BlockNode {}

        record TableBlock(List<String> headers, List<List<String>> rows) implements BlockNode {}

        record ThematicBreak() implements BlockNode {}
    }

    public record TocEntry(int level, String id, String title) {}

    public record CompiledMarkdown(
            List<BlockNode> ast,
            List<TocEntry> toc,
            String html,
            String astSummary
    ) {}

    public static CompiledMarkdown compile(String markdown) {
        List<BlockNode> blocks = parseBlocks(markdown == null ? "" : markdown);
        List<TocEntry> toc = new ArrayList<>();
        StringBuilder html = new StringBuilder();
        StringBuilder astOut = new StringBuilder();

        for (BlockNode b : blocks) {
            renderBlock(b, html, toc, astOut, 0);
        }
        return new CompiledMarkdown(blocks, toc, html.toString().trim(), astOut.toString().trim());
    }

    private static List<BlockNode> parseBlocks(String src) {
        String[] lines = src.replace("\r\n", "\n").split("\n", -1);
        List<BlockNode> out = new ArrayList<>();
        int i = 0;

        while (i < lines.length) {
            String line = lines[i];
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                i++;
                continue;
            }

            // Fenced code block ```lang
            if (trimmed.startsWith("```")) {
                String lang = trimmed.substring(3).trim();
                i++;
                StringBuilder code = new StringBuilder();
                while (i < lines.length && !lines[i].trim().startsWith("```")) {
                    if (code.length() > 0) {
                        code.append('\n');
                    }
                    code.append(lines[i]);
                    i++;
                }
                if (i < lines.length) {
                    i++; // consume closing ```
                }
                out.add(new BlockNode.CodeBlock(lang, code.toString()));
                continue;
            }

            // Horizontal thematic break
            if (trimmed.equals("---") || trimmed.equals("***") || trimmed.equals("___")) {
                out.add(new BlockNode.ThematicBreak());
                i++;
                continue;
            }

            // ATX Heading # .. ######
            int hashes = 0;
            while (hashes < trimmed.length() && hashes < 6 && trimmed.charAt(hashes) == '#') {
                hashes++;
            }
            if (hashes > 0 && hashes < trimmed.length() && trimmed.charAt(hashes) == ' ') {
                String text = trimmed.substring(hashes + 1).trim();
                out.add(new BlockNode.Heading(hashes, slugify(text), text));
                i++;
                continue;
            }

            // Blockquote > ...
            if (trimmed.startsWith(">")) {
                StringBuilder inner = new StringBuilder();
                while (i < lines.length && lines[i].trim().startsWith(">")) {
                    String qt = lines[i].trim().substring(1);
                    if (qt.startsWith(" ")) {
                        qt = qt.substring(1);
                    }
                    inner.append(qt).append('\n');
                    i++;
                }
                out.add(new BlockNode.Blockquote(parseBlocks(inner.toString())));
                continue;
            }

            // Pipe Table
            if (trimmed.startsWith("|") && i + 1 < lines.length && isTableDivider(lines[i + 1].trim())) {
                List<String> headers = splitTableRow(trimmed);
                i += 2; // skip header + divider
                List<List<String>> rows = new ArrayList<>();
                while (i < lines.length && lines[i].trim().startsWith("|")) {
                    rows.add(splitTableRow(lines[i].trim()));
                    i++;
                }
                out.add(new BlockNode.TableBlock(headers, rows));
                continue;
            }

            // Unordered list (- or *)
            if (trimmed.startsWith("- ") || trimmed.startsWith("* ")) {
                List<String> items = new ArrayList<>();
                while (i < lines.length) {
                    String lt = lines[i].trim();
                    if (lt.startsWith("- ") || lt.startsWith("* ")) {
                        items.add(lt.substring(2).trim());
                        i++;
                    } else {
                        break;
                    }
                }
                out.add(new BlockNode.ListBlock(false, items));
                continue;
            }

            // Ordered list (1. ...)
            if (isOrderedItem(trimmed)) {
                List<String> items = new ArrayList<>();
                while (i < lines.length && isOrderedItem(lines[i].trim())) {
                    String lt = lines[i].trim();
                    int dot = lt.indexOf(". ");
                    items.add(lt.substring(dot + 2).trim());
                    i++;
                }
                out.add(new BlockNode.ListBlock(true, items));
                continue;
            }

            // Paragraph (accumulate consecutive plain lines)
            StringBuilder para = new StringBuilder();
            while (i < lines.length) {
                String lt = lines[i].trim();
                if (lt.isEmpty() || lt.startsWith("#") || lt.startsWith("```") || lt.startsWith(">")
                        || lt.startsWith("- ") || lt.startsWith("* ") || isOrderedItem(lt)
                        || lt.equals("---") || lt.equals("***")) {
                    break;
                }
                if (para.length() > 0) {
                    para.append(' ');
                }
                para.append(lt);
                i++;
            }
            out.add(new BlockNode.Paragraph(para.toString()));
        }

        return out;
    }

    private static void renderBlock(
            BlockNode b,
            StringBuilder html,
            List<TocEntry> toc,
            StringBuilder astOut,
            int depth
    ) {
        String pad = "  ".repeat(depth);
        if (b instanceof BlockNode.Heading h) {
            toc.add(new TocEntry(h.level(), h.id(), h.rawText()));
            astOut.append(pad).append("Heading(H").append(h.level()).append(" #").append(h.id()).append(")\n");
            html.append("<h").append(h.level()).append(" id=\"").append(escapeHtml(h.id())).append("\">")
                    .append(renderInlines(h.rawText())).append("</h").append(h.level()).append(">\n");
        } else if (b instanceof BlockNode.Paragraph p) {
            astOut.append(pad).append("Paragraph(").append(p.rawText().length()).append(" chars)\n");
            html.append("<p>").append(renderInlines(p.rawText())).append("</p>\n");
        } else if (b instanceof BlockNode.CodeBlock cb) {
            astOut.append(pad).append("CodeBlock(lang=").append(cb.language().isEmpty() ? "text" : cb.language()).append(")\n");
            if (cb.language().isEmpty()) {
                html.append("<pre><code>").append(escapeHtml(cb.code())).append("</code></pre>\n");
            } else {
                html.append("<pre><code class=\"language-").append(escapeHtml(cb.language())).append("\">")
                        .append(escapeHtml(cb.code())).append("</code></pre>\n");
            }
        } else if (b instanceof BlockNode.Blockquote bq) {
            astOut.append(pad).append("Blockquote\n");
            html.append("<blockquote>\n");
            for (BlockNode child : bq.children()) {
                renderBlock(child, html, toc, astOut, depth + 1);
            }
            html.append("</blockquote>\n");
        } else if (b instanceof BlockNode.ListBlock lb) {
            String tag = lb.ordered() ? "ol" : "ul";
            astOut.append(pad).append(lb.ordered() ? "OrderedList(" : "UnorderedList(").append(lb.items().size()).append(" items)\n");
            html.append('<').append(tag).append(">\n");
            for (String item : lb.items()) {
                html.append("  <li>").append(renderInlines(item)).append("</li>\n");
            }
            html.append("</").append(tag).append(">\n");
        } else if (b instanceof BlockNode.TableBlock tb) {
            astOut.append(pad).append("Table(").append(tb.headers().size()).append(" cols, ").append(tb.rows().size()).append(" rows)\n");
            html.append("<table>\n<thead>\n<tr>");
            for (String th : tb.headers()) {
                html.append("<th>").append(renderInlines(th)).append("</th>");
            }
            html.append("</tr>\n</thead>\n<tbody>\n");
            for (List<String> row : tb.rows()) {
                html.append("<tr>");
                for (String td : row) {
                    html.append("<td>").append(renderInlines(td)).append("</td>");
                }
                html.append("</tr>\n");
            }
            html.append("</tbody>\n</table>\n");
        } else if (b instanceof BlockNode.ThematicBreak) {
            astOut.append(pad).append("ThematicBreak\n");
            html.append("<hr />\n");
        }
    }

    public static String renderInlines(String text) {
        StringBuilder sb = new StringBuilder();
        int i = 0;
        int n = text.length();

        while (i < n) {
            char c = text.charAt(i);

            // Inline code span `...`
            if (c == '`') {
                int close = text.indexOf('`', i + 1);
                if (close > i) {
                    sb.append("<code>").append(escapeHtml(text.substring(i + 1, close))).append("</code>");
                    i = close + 1;
                    continue;
                }
            }

            // Image ![alt](url)
            if (c == '!' && i + 1 < n && text.charAt(i + 1) == '[') {
                int closeBr = text.indexOf(']', i + 2);
                if (closeBr > i && closeBr + 1 < n && text.charAt(closeBr + 1) == '(') {
                    int closeParen = text.indexOf(')', closeBr + 2);
                    if (closeParen > closeBr) {
                        String alt = text.substring(i + 2, closeBr);
                        String url = sanitizeUrl(text.substring(closeBr + 2, closeParen).trim());
                        sb.append("<img src=\"").append(escapeHtml(url)).append("\" alt=\"").append(escapeHtml(alt)).append("\" />");
                        i = closeParen + 1;
                        continue;
                    }
                }
            }

            // Link [label](url)
            if (c == '[') {
                int closeBr = text.indexOf(']', i + 1);
                if (closeBr > i && closeBr + 1 < n && text.charAt(closeBr + 1) == '(') {
                    int closeParen = text.indexOf(')', closeBr + 2);
                    if (closeParen > closeBr) {
                        String label = text.substring(i + 1, closeBr);
                        String url = sanitizeUrl(text.substring(closeBr + 2, closeParen).trim());
                        sb.append("<a href=\"").append(escapeHtml(url)).append("\">").append(renderInlines(label)).append("</a>");
                        i = closeParen + 1;
                        continue;
                    }
                }
            }

            // Strong **...**
            if (c == '*' && i + 1 < n && text.charAt(i + 1) == '*') {
                int close = text.indexOf("**", i + 2);
                if (close > i) {
                    sb.append("<strong>").append(renderInlines(text.substring(i + 2, close))).append("</strong>");
                    i = close + 2;
                    continue;
                }
            }

            // Emphasis *...*
            if (c == '*') {
                int close = text.indexOf('*', i + 1);
                if (close > i) {
                    sb.append("<em>").append(renderInlines(text.substring(i + 1, close))).append("</em>");
                    i = close + 1;
                    continue;
                }
            }

            sb.append(escapeHtmlChar(c));
            i++;
        }

        return sb.toString();
    }

    private static String sanitizeUrl(String url) {
        String lower = url.toLowerCase(Locale.ROOT).trim();
        if (lower.startsWith("javascript:") || lower.startsWith("vbscript:") || lower.startsWith("data:text/html")) {
            return "#blocked-unsafe-url";
        }
        return url;
    }

    public static String slugify(String text) {
        String lower = text.toLowerCase(Locale.ROOT).trim();
        StringBuilder sb = new StringBuilder();
        boolean prevDash = false;
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) {
                sb.append(c);
                prevDash = false;
            } else if (!prevDash && sb.length() > 0) {
                sb.append('-');
                prevDash = true;
            }
        }
        if (sb.length() > 0 && sb.charAt(sb.length() - 1) == '-') {
            sb.setLength(sb.length() - 1);
        }
        return sb.length() == 0 ? "section" : sb.toString();
    }

    public static String escapeHtml(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            sb.append(escapeHtmlChar(s.charAt(i)));
        }
        return sb.toString();
    }

    private static String escapeHtmlChar(char c) {
        return switch (c) {
            case '&' -> "&amp;";
            case '<' -> "&lt;";
            case '>' -> "&gt;";
            case '"' -> "&quot;";
            case '\'' -> "&#39;";
            default -> String.valueOf(c);
        };
    }

    private static boolean isOrderedItem(String s) {
        int dot = s.indexOf(". ");
        if (dot <= 0) {
            return false;
        }
        for (int i = 0; i < dot; i++) {
            if (!Character.isDigit(s.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isTableDivider(String s) {
        if (!s.startsWith("|")) {
            return false;
        }
        boolean sawDash = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '-') {
                sawDash = true;
            } else if (c != '|' && c != ':' && c != ' ') {
                return false;
            }
        }
        return sawDash;
    }

    private static List<String> splitTableRow(String row) {
        String clean = row.trim();
        if (clean.startsWith("|")) {
            clean = clean.substring(1);
        }
        if (clean.endsWith("|")) {
            clean = clean.substring(0, clean.length() - 1);
        }
        String[] parts = clean.split("\\|", -1);
        List<String> cells = new ArrayList<>(parts.length);
        for (String p : parts) {
            cells.add(p.trim());
        }
        return cells;
    }
}
