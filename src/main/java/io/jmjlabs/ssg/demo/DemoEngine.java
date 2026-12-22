package io.jmjlabs.ssg.demo;

import io.jmjlabs.ssg.SiteBuilder;
import io.jmjlabs.ssg.SsgException;
import io.jmjlabs.ssg.TemplateEngine;
import java.util.List;

public final class DemoEngine {

    public String dispatchJson(String requestJson) {
        String markdown = extractJsonString(requestJson, "markdown", "---\ntitle: Zero-Dependency Systems\ndate: 2026-12-22\ntags: [java25, compilers]\n---\n# Architecture\nHello **jmjlabs**!");
        String template = extractJsonString(requestJson, "template", TemplateEngine.DEFAULT_LAYOUT);
        String view = extractJsonString(requestJson, "view", "html");

        try {
            SiteBuilder.SiteBundle bundle = SiteBuilder.buildSite(
                    List.of(new SiteBuilder.SourcePage("architecture.md", markdown)),
                    template,
                    "Jinto Josan Storefront",
                    "https://jmjlabs.github.io",
                    true
            );

            SiteBuilder.RenderedPage page = bundle.pages().isEmpty()
                    ? new SiteBuilder.RenderedPage("empty", "", "", "", false, "(filtered draft)", "")
                    : bundle.pages().get(0);

            String output = switch (view) {
                case "ast" -> page.astSummary();
                case "feeds" -> "--- sitemap.xml ---\n" + bundle.sitemapXml() + "\n\n--- feed.xml ---\n" + bundle.rssXml();
                default -> page.html();
            };

            StringBuilder resp = new StringBuilder();
            resp.append("{\"ok\":true");
            resp.append(",\"slug\":");
            appendJsonString(page.slug(), resp);
            resp.append(",\"html_bytes\":").append(page.html().length());
            resp.append(",\"output\":");
            appendJsonString(output, resp);
            resp.append("}");
            return resp.toString();
        } catch (SsgException ex) {
            StringBuilder resp = new StringBuilder();
            resp.append("{\"ok\":false,\"error\":");
            appendJsonString(ex.getMessage(), resp);
            resp.append("}");
            return resp.toString();
        }
    }

    public static String runCliDemo() {
        String post = "---\n"
                + "title: Polyglot Systems Architecture\n"
                + "date: 2026-12-22\n"
                + "slug: polyglot-systems\n"
                + "tags: [java-25, go-1.27, teavm]\n"
                + "---\n"
                + "# Overview\n\n"
                + "Building deterministic **zero-dependency** compilers and `protocol` servers.\n\n"
                + "| Stack | Category |\n"
                + "| --- | --- |\n"
                + "| Go 1.27 | Networking |\n"
                + "| Java 25 | Compilers |\n";

        SiteBuilder.SiteBundle bundle = SiteBuilder.buildSite(
                List.of(new SiteBuilder.SourcePage("post.md", post)),
                TemplateEngine.DEFAULT_LAYOUT,
                "jmjlabs Catalog",
                "https://jmjlabs.github.io",
                false
        );
        SiteBuilder.RenderedPage p = bundle.pages().get(0);

        StringBuilder out = new StringBuilder();
        out.append("=== ast-static-site-gen Frontmatter, Markdown AST, Template & Feed Compiler ===\n\n");
        out.append("--- 1. Markdown Block AST ---\n").append(p.astSummary()).append("\n\n");
        out.append("--- 2. Rendered HTML5 Output (").append(p.outputPath()).append(") ---\n").append(p.html()).append("\n\n");
        out.append("--- 3. Generated sitemap.xml ---\n").append(bundle.sitemapXml()).append("\n");
        return out.toString();
    }

    private static String extractJsonString(String json, String key, String fallback) {
        if (json == null) {
            return fallback;
        }
        String needle = "\"" + key + "\"";
        int kPos = json.indexOf(needle);
        if (kPos < 0) {
            return fallback;
        }
        int colon = json.indexOf(':', kPos + needle.length());
        if (colon < 0) {
            return fallback;
        }
        int i = colon + 1;
        while (i < json.length() && Character.isWhitespace(json.charAt(i))) {
            i++;
        }
        if (i >= json.length() || json.charAt(i) != '"') {
            return fallback;
        }
        i++;
        StringBuilder sb = new StringBuilder();
        while (i < json.length()) {
            char c = json.charAt(i++);
            if (c == '"') {
                return sb.toString();
            }
            if (c == '\\' && i < json.length()) {
                char esc = json.charAt(i++);
                switch (esc) {
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case '"' -> sb.append('"');
                    case '\\' -> sb.append('\\');
                    default -> sb.append(esc);
                }
            } else {
                sb.append(c);
            }
        }
        return fallback;
    }

    private static void appendJsonString(String s, StringBuilder sb) {
        sb.append('"');
        if (s != null) {
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                switch (c) {
                    case '"' -> sb.append("\\\"");
                    case '\\' -> sb.append("\\\\");
                    case '\n' -> sb.append("\\n");
                    case '\r' -> sb.append("\\r");
                    case '\t' -> sb.append("\\t");
                    default -> sb.append(c);
                }
            }
        }
        sb.append('"');
    }
}
