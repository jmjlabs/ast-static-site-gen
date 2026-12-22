package io.jmjlabs.ssg;

import java.util.List;
import java.util.Map;

public final class TemplateEngine {
    private TemplateEngine() {}

    public static final String DEFAULT_LAYOUT = "<!DOCTYPE html>\n"
            + "<html lang=\"en\">\n"
            + "<head>\n"
            + "  <meta charset=\"UTF-8\" />\n"
            + "  <title>{{title}} | {{site_name}}</title>\n"
            + "</head>\n"
            + "<body>\n"
            + "  <article>\n"
            + "    <header>\n"
            + "      <h1>{{title}}</h1>\n"
            + "      {{#if date}}<time>{{date}}</time>{{/if}}\n"
            + "      <ul class=\"tags\">{{#each tags}}<li>{{this}}</li>{{/each}}</ul>\n"
            + "    </header>\n"
            + "    <nav class=\"toc\">{{{toc_html}}}</nav>\n"
            + "    <main class=\"prose\">\n"
            + "{{{content}}}\n"
            + "    </main>\n"
            + "  </article>\n"
            + "</body>\n"
            + "</html>";

    public static String render(
            String template,
            Map<String, String> scalars,
            Map<String, List<String>> lists
    ) {
        if (template == null) {
            return "";
        }
        String out = expandEachBlocks(template, lists);
        out = expandIfBlocks(out, scalars, lists);
        out = expandRawTriples(out, scalars);
        out = expandEscapedDoubles(out, scalars);
        return out;
    }

    private static String expandEachBlocks(String tpl, Map<String, List<String>> lists) {
        String cur = tpl;
        while (true) {
            int open = cur.indexOf("{{#each ");
            if (open < 0) {
                break;
            }
            int openEnd = cur.indexOf("}}", open);
            if (openEnd < 0) {
                throw new SsgException("Unclosed '{{#each' tag in template");
            }
            String listKey = cur.substring(open + 8, openEnd).trim();
            int close = cur.indexOf("{{/each}}", openEnd + 2);
            if (close < 0) {
                throw new SsgException("Missing '{{/each}}' closing tag for '" + listKey + "'");
            }
            String body = cur.substring(openEnd + 2, close);
            List<String> items = lists.getOrDefault(listKey, List.of());

            StringBuilder rep = new StringBuilder();
            for (String item : items) {
                String renderedItem = body
                        .replace("{{{this}}}", item)
                        .replace("{{this}}", MarkdownCompiler.escapeHtml(item));
                rep.append(renderedItem);
            }
            cur = cur.substring(0, open) + rep + cur.substring(close + 9);
        }
        return cur;
    }

    private static String expandIfBlocks(String tpl, Map<String, String> scalars, Map<String, List<String>> lists) {
        String cur = tpl;
        while (true) {
            int open = cur.indexOf("{{#if ");
            if (open < 0) {
                break;
            }
            int openEnd = cur.indexOf("}}", open);
            if (openEnd < 0) {
                throw new SsgException("Unclosed '{{#if' tag in template");
            }
            String key = cur.substring(open + 6, openEnd).trim();
            int close = cur.indexOf("{{/if}}", openEnd + 2);
            if (close < 0) {
                throw new SsgException("Missing '{{/if}}' closing tag for '" + key + "'");
            }
            String inner = cur.substring(openEnd + 2, close);

            boolean truthy = false;
            String sv = scalars.get(key);
            if (sv != null && !sv.isEmpty() && !"false".equalsIgnoreCase(sv)) {
                truthy = true;
            } else if (lists.containsKey(key) && !lists.get(key).isEmpty()) {
                truthy = true;
            }
            cur = cur.substring(0, open) + (truthy ? inner : "") + cur.substring(close + 7);
        }
        return cur;
    }

    private static String expandRawTriples(String tpl, Map<String, String> scalars) {
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < tpl.length()) {
            int open = tpl.indexOf("{{{", i);
            if (open < 0) {
                sb.append(tpl.substring(i));
                break;
            }
            sb.append(tpl, i, open);
            int close = tpl.indexOf("}}}", open + 3);
            if (close < 0) {
                throw new SsgException("Unclosed '{{{' raw variable interpolation");
            }
            String key = tpl.substring(open + 3, close).trim();
            sb.append(scalars.getOrDefault(key, ""));
            i = close + 3;
        }
        return sb.toString();
    }

    private static String expandEscapedDoubles(String tpl, Map<String, String> scalars) {
        StringBuilder sb = new StringBuilder();
        int i = 0;
        while (i < tpl.length()) {
            int open = tpl.indexOf("{{", i);
            if (open < 0) {
                sb.append(tpl.substring(i));
                break;
            }
            sb.append(tpl, i, open);
            int close = tpl.indexOf("}}", open + 2);
            if (close < 0) {
                throw new SsgException("Unclosed '{{' variable interpolation");
            }
            String key = tpl.substring(open + 2, close).trim();
            sb.append(MarkdownCompiler.escapeHtml(scalars.getOrDefault(key, "")));
            i = close + 2;
        }
        return sb.toString();
    }
}
