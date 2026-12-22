package io.jmjlabs.ssg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.jmjlabs.ssg.demo.DemoEngine;
import java.util.List;
import org.junit.jupiter.api.Test;

class StaticSiteGenTest {

    @Test
    void compilesFrontmatterMarkdownBlocksTablesCodeAndBlocksXssLinks() {
        String raw = "---\n"
                + "title: Compiler <Design>\n"
                + "date: 2026-12-22\n"
                + "tags: [java, ast]\n"
                + "---\n"
                + "# Section One\n\n"
                + "Paragraph with **bold**, *italic*, `code<tag>`, and [evil](javascript:alert(1)).\n\n"
                + "```java\n"
                + "record Node<T>(T val) {}\n"
                + "```\n\n"
                + "| Phase | Complexity |\n"
                + "| --- | --- |\n"
                + "| Lex | O(N) |\n";

        SiteBuilder.SiteBundle bundle = SiteBuilder.buildSite(
                List.of(
                        new SiteBuilder.SourcePage("compiler-design.md", raw),
                        new SiteBuilder.SourcePage("wip.md", "---\ntitle: Hidden\ndraft: true\n---\nSecret")
                ),
                TemplateEngine.DEFAULT_LAYOUT,
                "jmjlabs",
                "https://jmjlabs.github.io",
                false
        );

        // Draft page is excluded when includeDrafts == false
        assertEquals(1, bundle.pages().size());
        String html = bundle.pages().get(0).html();

        // Title is HTML-escaped in {{title}}, raw markdown HTML is preserved in {{{content}}}
        assertTrue(html.contains("<title>Compiler &lt;Design&gt; | jmjlabs</title>"));
        assertTrue(html.contains("<h1 id=\"section-one\">Section One</h1>"));
        assertTrue(html.contains("<code>code&lt;tag&gt;</code>"));
        assertTrue(html.contains("href=\"#blocked-unsafe-url\""));
        assertFalse(html.contains("javascript:alert"));
        assertTrue(html.contains("<table>"));
        assertTrue(html.contains("<li>java</li><li>ast</li>"));
        assertTrue(bundle.sitemapXml().contains("https://jmjlabs.github.io/compiler-design/"));
    }

    @Test
    void demoEngineRendersHtmlAstAndFeeds() {
        DemoEngine eng = new DemoEngine();
        String json = eng.dispatchJson("{\"view\":\"feeds\"}");
        assertTrue(json.contains("\"ok\":true"));
        assertTrue(json.contains("sitemap.xml"));
        assertTrue(DemoEngine.runCliDemo().contains("polyglot-systems"));
    }
}
