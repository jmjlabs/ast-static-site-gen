(function () {
  const badge = document.getElementById("wasmStatus");
  const term = document.getElementById("terminalOut");
  const slugBadge = document.getElementById("slugBadge");
  const viewEl = document.getElementById("viewSelect");
  const mdEl = document.getElementById("mdInput");
  const tplEl = document.getElementById("tplInput");

  const defaultMd = mdEl.value;
  const xssMd = "---\ntitle: Untrusted <script>Title</script>\ndate: 2026-12-22\nslug: security-review\ntags: [xss-guard]\n---\n# Link Sanitization\n\nSafe link: [Storefront](https://jinto-josan.github.io)\nBlocked payload: [Click Me](javascript:alert(document.cookie))";

  document.querySelectorAll("[data-preset]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const p = btn.dataset.preset;
      if (p === "article") {
        mdEl.value = defaultMd;
        viewEl.value = "html";
      } else if (p === "xss") {
        mdEl.value = xssMd;
        viewEl.value = "html";
      } else if (p === "ast") {
        viewEl.value = "ast";
      } else if (p === "feeds") {
        viewEl.value = "feeds";
      }
      compilePage();
    });
  });

  viewEl.addEventListener("change", compilePage);
  document.getElementById("buildBtn").addEventListener("click", compilePage);

  function compilePage() {
    if (typeof window.jmjDemoDispatch !== "function") return;
    const res = JSON.parse(window.jmjDemoDispatch(JSON.stringify({
      markdown: mdEl.value,
      template: tplEl.value,
      view: viewEl.value
    })));

    if (!res.ok) {
      slugBadge.textContent = "Compile Error";
      term.textContent = "SsgException:\n  " + res.error;
      return;
    }

    slugBadge.textContent = "/" + res.slug + "/";
    term.textContent = res.output;
    document.getElementById("mSlug").textContent = res.slug;
    document.getElementById("mBytes").textContent = res.html_bytes;
  }

  try {
    if (typeof main === "function") {
      main([]);
    }
    badge.textContent = "TeaVM Java AOT Active";
    badge.classList.add("ready");
    compilePage();
  } catch (err) {
    badge.textContent = "TeaVM Boot Error";
    term.textContent = "Failed to initialize teavm.js: " + err.message;
  }
})();
