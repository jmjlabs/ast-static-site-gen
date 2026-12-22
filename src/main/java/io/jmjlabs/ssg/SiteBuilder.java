package io.jmjlabs.ssg;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class SiteBuilder {
    private SiteBuilder() {}

    public record SourcePage(String sourcePath, String rawContent) {}

    public record RenderedPage(
            String slug,
            String outputPath,
            String title,
            String date,
            boolean draft,
            String html,
            String astSummary
    ) {}

    public record SiteBundle(
            List<RenderedPage> pages,
            String sitemapXml,
            String rssXml
    ) {}

    public static SiteBundle buildSite(
            List<SourcePage> sources,
            String layoutTemplate,
            String siteName,
            String baseUrl,
            boolean includeDrafts
    ) {
        String tpl = (layoutTemplate == null || layoutTemplate.isEmpty()) ? TemplateEngine.DEFAULT_LAYOUT : layoutTemplate;
        String cleanBase = (baseUrl == null || baseUrl.isEmpty()) ? "https://jmjlabs.github.io" : baseUrl.replaceAll("/+$", "");
        String cleanSiteName = (siteName == null || siteName.isEmpty()) ? "jmjlabs Architecture Notes" : siteName;

        List<RenderedPage> rendered = new ArrayList<>();

        for (SourcePage sp : sources) {
            FrontmatterParser.ParsedDocument doc = FrontmatterParser.parse(sp.rawContent());
            boolean isDraft = "true".equalsIgnoreCase(doc.scalars().getOrDefault("draft", "false"));
            if (isDraft && !includeDrafts) {
                continue;
            }

            MarkdownCompiler.CompiledMarkdown md = MarkdownCompiler.compile(doc.markdownBody());
            String slug = doc.scalars().get("slug");
            if (slug == null || slug.isEmpty()) {
                slug = deriveSlug(sp.sourcePath());
            }

            StringBuilder tocHtml = new StringBuilder();
            if (!md.toc().isEmpty()) {
                tocHtml.append("<ul>");
                for (MarkdownCompiler.TocEntry te : md.toc()) {
                    tocHtml.append("<li><a href=\"#").append(MarkdownCompiler.escapeHtml(te.id())).append("\">")
                            .append(MarkdownCompiler.escapeHtml(te.title())).append("</a></li>");
                }
                tocHtml.append("</ul>");
            }

            Map<String, String> ctx = new LinkedHashMap<>(doc.scalars());
            String title = ctx.getOrDefault("title", slug);
            ctx.put("title", title);
            ctx.put("site_name", cleanSiteName);
            ctx.put("slug", slug);
            ctx.put("toc_html", tocHtml.toString());
            ctx.put("content", md.html());

            String fullHtml = TemplateEngine.render(tpl, ctx, doc.lists());
            String outRel = "index".equals(slug) ? "index.html" : (slug + "/index.html");
            rendered.add(new RenderedPage(
                    slug,
                    outRel,
                    title,
                    ctx.getOrDefault("date", "2026-12-22"),
                    isDraft,
                    fullHtml,
                    md.astSummary()
            ));
        }

        return new SiteBundle(rendered, buildSitemap(cleanBase, rendered), buildRss(cleanBase, cleanSiteName, rendered));
    }

    private static String deriveSlug(String path) {
        String name = path.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        int dot = name.lastIndexOf('.');
        if (dot > 0) {
            name = name.substring(0, dot);
        }
        return MarkdownCompiler.slugify(name);
    }

    private static String buildSitemap(String baseUrl, List<RenderedPage> pages) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");
        for (RenderedPage p : pages) {
            String url = "index".equals(p.slug()) ? (baseUrl + "/") : (baseUrl + "/" + p.slug() + "/");
            sb.append("  <url><loc>").append(MarkdownCompiler.escapeHtml(url)).append("</loc><lastmod>")
                    .append(MarkdownCompiler.escapeHtml(p.date())).append("</lastmod></url>\n");
        }
        sb.append("</urlset>");
        return sb.toString();
    }

    private static String buildRss(String baseUrl, String siteName, List<RenderedPage> pages) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<rss version=\"2.0\">\n<channel>\n");
        sb.append("  <title>").append(MarkdownCompiler.escapeHtml(siteName)).append("</title>\n");
        sb.append("  <link>").append(MarkdownCompiler.escapeHtml(baseUrl)).append("</link>\n");
        for (RenderedPage p : pages) {
            String url = "index".equals(p.slug()) ? (baseUrl + "/") : (baseUrl + "/" + p.slug() + "/");
            sb.append("  <item>\n");
            sb.append("    <title>").append(MarkdownCompiler.escapeHtml(p.title())).append("</title>\n");
            sb.append("    <link>").append(MarkdownCompiler.escapeHtml(url)).append("</link>\n");
            sb.append("    <pubDate>").append(MarkdownCompiler.escapeHtml(p.date())).append("</pubDate>\n");
            sb.append("  </item>\n");
        }
        sb.append("</channel>\n</rss>");
        return sb.toString();
    }
}
