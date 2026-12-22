# ast-static-site-gen

Zero-dependency Static Site Generator (`SSG`) compiler pipeline in Java 25 LTS featuring YAML frontmatter extraction, a sealed CommonMark-subset Markdown block & inline AST parser (headings with anchor slugs, fenced code blocks, blockquotes, pipe tables, lists), an XSS-escaping Mustache-style HTML template engine, `sitemap.xml` / RSS `feed.xml` generation, and a TeaVM AOT browser playground.

## System Intention & Functional Specification

`ast-static-site-gen` transforms a directory of Markdown content files and HTML layout templates into a complete static website bundle:

- **Frontmatter & Draft Filtering:** Parses `---` delimited scalar and list metadata (`title`, `date`, `slug`, `tags: [...]`, `draft: true`), excluding draft content from production builds unless `--include-drafts` (`-D`) is passed.
- **Sealed Markdown Block & Inline AST:** Parses ATX headings (`#`..`######`) with deterministic URL-safe slug IDs and automatic Table-of-Contents (`toc_html`) extraction, fenced code blocks (` ```lang `), nested blockquotes, ordered/unordered lists, pipe tables, and inline spans (`**strong**`, `*em*`, `` `code` ``, `![alt](src)`, `[label](href)` with `javascript:`/`vbscript:` XSS URL blocking).
- **Context-Aware Layout Template Engine:** Evaluates `{{#each list}}...{{this}}...{{/each}}` loops, `{{#if key}}...{{/if}}` conditional blocks, raw HTML injection `{{{content}}}`, and default HTML-entity-escaped `{{variable}}` interpolation.
- **Syndication & Search Discovery:** Emits standards-compliant `sitemap.xml` and RSS 2.0 `feed.xml` indexes alongside clean `/<slug>/index.html` directory URLs.

## Architecture & Data Flow

```text
  content/*.md + layout.html
              |
              v
 +----------------------------------------------------------+
 |                   ast-static-site-gen                    |
 |                                                          |
 |  +----------------------+    +------------------------+  |
 |  | FrontmatterParser    |--->| MarkdownCompiler       |  |
 |  | - Scalars & Lists    |    | - Sealed BlockNode AST |  |
 |  | - Draft Gate (-D)    |    | - TOC & XSS Link Guard |  |
 |  +----------+-----------+    +-----------+------------+  |
 |             |                            |               |
 |             +-------------+--------------+               |
 |                           v                              |
 |             +----------------------------+               |
 |             | TemplateEngine & Feeds     |               |
 |             | - {{escaped}} / {{{raw}}}  |               |
 |             | - sitemap.xml & feed.xml   |               |
 |             +----------------------------+               |
 +----------------------------------------------------------+
```

## Module Responsibilities

| Module / File | Responsibility |
| :--- | :--- |
| `SsgException.java` | Unterminated frontmatter, malformed key-value, and unclosed template tag diagnostic exception. |
| `FrontmatterParser.java` | Extracts `---` YAML frontmatter scalar and inline/indented list metadata from Markdown files. |
| `MarkdownCompiler.java` | Sealed `BlockNode` parser, heading slugifier, TOC collector, inline span parser, HTML entity escaper, and dangerous-scheme URL sanitizer. |
| `TemplateEngine.java` | Mustache-style `#each`, `#if`, `{{{raw}}}`, and `{{escaped}}` HTML layout processor. |
| `SiteBuilder.java` | Multi-page build coordinator producing `/<slug>/index.html` bundles, `sitemap.xml`, and RSS 2.0 `feed.xml`. |
| `demo/DemoEngine.java` | Pure-Java single-page and feed compilation service shared by `--demo` and TeaVM. |
| `src/teavm/java/.../WebBridge.java` | TeaVM `@JSFunctor` bridge exporting `window.jmjDemoDispatch`. |
| `cli/Main.java` | Recursive directory walker and file emitter (`--input`, `--output`, `--template`, `--base-url`, `--include-drafts`, `--demo`). |

## Design Decisions & Trade-offs

- **HTML-Escaped `{{var}}` By Default vs. Opt-In `{{{raw}}}`:** Escaping `<`, `>`, `&`, `"`, and `'` by default on `{{title}}` and `{{this}}` prevents untrusted frontmatter strings from breaking `<title>` or attribute tags, while reserving triple-brace `{{{content}}}` and `{{{toc_html}}}` explicitly for compiler-generated HTML fragments.
- **Scheme-Allowlist Sanitization on Markdown Links:** Because Markdown allows arbitrary strings inside `[text](url)`, filtering `javascript:`, `vbscript:`, and `data:text/html` schemes inside `renderInlines` neutralizes stored-XSS vectors without stripping valid relative paths (`/docs/intro`) or `https://` links.

## Time & Space Complexity

*Note: Complexity reflects $P$ source pages of average character length $N$ and layout template length $T$.*

| Operation | Time Complexity | Space Complexity |
| :--- | :--- | :--- |
| Frontmatter & Markdown Block/Inline Compile | $O(N)$ per page | $O(N)$ AST + HTML buffer |
| Layout Template Expansion | $O(T + N)$ per page | $O(T + N)$ |
| Full Site & Feed Build ($P$ pages) | $O(P \log P + P \cdot (N + T))$ | $O(P \cdot (N + T))$ |

## Edge Cases Handled

- **Pages Without Frontmatter:** Files lacking a leading `---` fence compile cleanly by deriving `slug` and fallback `title` from the relative filename.
- **Entities Inside Code Blocks & Code Spans:** Generic generics like `record Node<T>(T v)` inside fenced blocks or backtick spans are entity-escaped once (`&lt;T&gt;`) without double-escaping `&amp;lt;`.
- **Clean Pretty URLs:** Emits `index.md` to `index.html` and `architecture.md` to `architecture/index.html` for extensionless static hosting.

## Usage & Verification Commands

```bash
# Compile with strict warnings, run JUnit 5 suite, and build executable JAR
make lint
make test
make build

# Run self-contained CLI Markdown AST, HTML & sitemap walkthrough
make demo

# Build static GitHub Pages TeaVM playground (./dist)
make build-pages

# Build a static site directory into ./public
java -jar target/ast-static-site-gen.jar --input ./content --output ./public --base-url https://jmjlabs.github.io
```

## Key Engineering Learnings

- **Order of Triple-Brace Before Double-Brace Expansion:** Expanding `{{{raw}}}` before `{{escaped}}` is mandatory; scanning `{{` first would greedily match the inner two braces of `{{{content}}}` and leave stray `{` / `}` characters in the rendered HTML.
- **Inline Code Precedence Over Emphasis:** Checking backtick spans `` `a * b * c` `` before `*...*` emphasis prevents multiplication operators inside code spans from turning into `<em>` tags.
