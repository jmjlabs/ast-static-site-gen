package io.jmjlabs.ssg.cli;

import io.jmjlabs.ssg.SiteBuilder;
import io.jmjlabs.ssg.SsgException;
import io.jmjlabs.ssg.TemplateEngine;
import io.jmjlabs.ssg.demo.DemoEngine;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

public final class Main {
    private Main() {}

    public static void main(String[] args) {
        String inputDir = null;
        String outputDir = "./public";
        String templatePath = null;
        String siteName = "jmjlabs Engineering";
        String baseUrl = "https://jmjlabs.github.io";
        boolean includeDrafts = false;

        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            switch (a) {
                case "--demo", "-demo" -> {
                    System.out.print(DemoEngine.runCliDemo());
                    return;
                }
                case "--include-drafts", "-D" -> includeDrafts = true;
                case "--input", "-i" -> inputDir = args[++i];
                case "--output", "-o" -> outputDir = args[++i];
                case "--template", "-t" -> templatePath = args[++i];
                case "--site-name" -> siteName = args[++i];
                case "--base-url" -> baseUrl = args[++i];
                default -> {
                    System.err.println("ast-static-site-gen: unknown option " + a);
                    System.exit(2);
                }
            }
        }

        if (inputDir == null) {
            System.err.println("usage: ast-static-site-gen --input <content-dir> [--output <public-dir>] [--template <layout.html>]");
            System.exit(2);
            return;
        }

        try {
            Path inRoot = Path.of(inputDir);
            List<SiteBuilder.SourcePage> pages = new ArrayList<>();
            try (Stream<Path> walk = Files.walk(inRoot)) {
                List<Path> mdFiles = walk.filter(p -> Files.isRegularFile(p) && p.toString().endsWith(".md"))
                        .sorted(Comparator.naturalOrder())
                        .toList();
                for (Path p : mdFiles) {
                    pages.add(new SiteBuilder.SourcePage(
                            inRoot.relativize(p).toString(),
                            Files.readString(p, StandardCharsets.UTF_8)
                    ));
                }
            }

            String layout = templatePath != null
                    ? Files.readString(Path.of(templatePath), StandardCharsets.UTF_8)
                    : TemplateEngine.DEFAULT_LAYOUT;

            SiteBuilder.SiteBundle bundle = SiteBuilder.buildSite(pages, layout, siteName, baseUrl, includeDrafts);
            Path outRoot = Path.of(outputDir);
            Files.createDirectories(outRoot);

            for (SiteBuilder.RenderedPage rp : bundle.pages()) {
                Path dst = outRoot.resolve(rp.outputPath());
                if (dst.getParent() != null) {
                    Files.createDirectories(dst.getParent());
                }
                Files.writeString(dst, rp.html(), StandardCharsets.UTF_8);
            }
            Files.writeString(outRoot.resolve("sitemap.xml"), bundle.sitemapXml(), StandardCharsets.UTF_8);
            Files.writeString(outRoot.resolve("feed.xml"), bundle.rssXml(), StandardCharsets.UTF_8);
            System.out.println("Built " + bundle.pages().size() + " page(s) into " + outRoot);
        } catch (SsgException ex) {
            System.err.println("ast-static-site-gen: " + ex.getMessage());
            System.exit(1);
        } catch (IOException ex) {
            System.err.println("ast-static-site-gen: I/O error: " + ex.getMessage());
            System.exit(2);
        }
    }
}
