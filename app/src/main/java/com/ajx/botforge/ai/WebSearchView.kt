package com.ajx.botforge.ai

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import android.webkit.WebViewClient
import com.ajx.botforge.data.Logger
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

object WebSearchView {
    private const val UA =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/120.0.0.0 Mobile Safari/537.36"

    private const val MAX_CONTENT = 6000

    private const val EXTRACT_JS = """
(function () {
  "use strict";
  const clean = value => String(value || "").replace(/\u00a0/g, " ")
    .split(/\r?\n/).map(line => line.trim()).filter(Boolean).join("\n");
  const excluded = new Set(["SCRIPT", "STYLE", "NOSCRIPT", "TEMPLATE", "SVG", "CANVAS"]);
  const blocks = new Set(["ADDRESS", "ARTICLE", "ASIDE", "BLOCKQUOTE", "BR", "DIV", "DL", "DT", "DD",
    "FIGCAPTION", "FIGURE", "FOOTER", "FORM", "H1", "H2", "H3", "H4", "H5", "H6", "HEADER",
    "HR", "LI", "MAIN", "NAV", "OL", "P", "PRE", "SECTION", "TABLE", "TR", "UL"]);
  // DOM traversal does not require painted frames or innerText's rendering-dependent behavior.
  const text = root => {
    const chunks = [];
    const walk = node => {
      if (node.nodeType === 3) { chunks.push(node.nodeValue); return; }
      if (node.nodeType !== 1 || excluded.has(node.tagName) || node.hidden ||
          node.getAttribute("aria-hidden") === "true") return;
      const style = getComputedStyle(node);
      if (style.display === "none" || style.visibility === "hidden" || style.visibility === "collapse") return;
      const block = blocks.has(node.tagName);
      if (block) chunks.push("\n");
      for (const child of node.childNodes) walk(child);
      if (block) chunks.push("\n");
      else if (node.tagName === "TD" || node.tagName === "TH") chunks.push("\t");
    };
    if (root) walk(root);
    return clean(chunks.join(""));
  };
  const absolute = value => {
    if (!value) return "";
    try {
      const url = new URL(value, document.baseURI);
      return url.protocol === "http:" || url.protocol === "https:" ? url.href : "";
    } catch (_) { return ""; }
  };
  const content = text(document.body);
  const metadata = {};
  for (const meta of document.querySelectorAll("meta")) {
    const key = meta.getAttribute("name") || meta.getAttribute("property");
    const value = meta.getAttribute("content");
    if (key && value && !Object.prototype.hasOwnProperty.call(metadata, key))
      Object.defineProperty(metadata, key, { value, enumerable: true });
  }
  const links = [], seen = new Set();
  for (const anchor of document.querySelectorAll("a[href]")) {
    const url = absolute(anchor.getAttribute("href"));
    const label = text(anchor) || clean(anchor.getAttribute("aria-label") || anchor.getAttribute("title"));
    if (!url || !label || seen.has(url + "\n" + label)) continue;
    seen.add(url + "\n" + label);
    links.push({ url, text: label });
  }
  const imageLinks = [], images = new Set();
  for (const image of document.querySelectorAll("img")) {
    const url = absolute(image.currentSrc || image.getAttribute("src") || image.getAttribute("data-src"));
    if (url && !images.has(url)) { images.add(url); imageLinks.push(url); }
  }
  return JSON.stringify({
    ready: document.readyState === "complete" && !!document.body,
    hasDocument: !!document.body,
    captcha: !!document.querySelector('iframe[src*="recaptcha"], iframe[src*="hcaptcha"], iframe[src*="challenges.cloudflare.com"], .g-recaptcha, .h-captcha, .cf-turnstile, #challenge-form, #challenge-running'),
    result: { url: location.href, title: clean(document.title), content, metadata, links, imageLinks }
  });
})()
"""

    data class Page(
        val url: String,
        val title: String,
        val content: String,
        val links: List<Pair<String, String>>,
        val captcha: Boolean
    )

    private val lock = Any()

    @SuppressLint("SetJavaScriptEnabled")
    fun visit(ctx: Context, url: String, timeoutMs: Long = 20000): Page? = synchronized(lock) {
        val latch = CountDownLatch(1)
        val holder = arrayOfNulls<String>(1)
        val main = Handler(Looper.getMainLooper())
        var finished = false

        main.post {
            var view: WebView? = null
            try {
                view = WebView(ctx.applicationContext)
                val settings = view.settings
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.databaseEnabled = true
                settings.userAgentString = UA
                settings.loadsImagesAutomatically = false
                settings.blockNetworkImage = true
                view.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(v: WebView?, u: String?) {
                        main.postDelayed({
                            if (finished) return@postDelayed
                            try {
                                v?.evaluateJavascript(EXTRACT_JS) { value ->
                                    if (!finished) {
                                        finished = true
                                        holder[0] = value
                                        latch.countDown()
                                    }
                                }
                            } catch (e: Exception) {
                                Logger.w("SearchView", "取结果失败：" + e.message)
                                if (!finished) {
                                    finished = true
                                    latch.countDown()
                                }
                            }
                        }, 1200)
                    }

                    override fun onReceivedError(
                        v: WebView?, code: Int, desc: String?, failingUrl: String?
                    ) {
                        Logger.w("SearchView", "加载失败 $code $desc")
                    }
                }
                view.loadUrl(url)
            } catch (e: Exception) {
                Logger.w("SearchView", "WebView 不可用：" + e.message)
                try {
                    view?.destroy()
                } catch (_: Exception) {
                }
                if (!finished) {
                    finished = true
                    latch.countDown()
                }
                return@post
            }
            main.postDelayed({
                try {
                    view.stopLoading()
                    view.destroy()
                } catch (_: Exception) {
                }
            }, timeoutMs + 4000)
        }

        if (!latch.await(timeoutMs, TimeUnit.MILLISECONDS)) {
            Logger.w("SearchView", "等待超时")
            return@synchronized null
        }
        val raw = holder[0] ?: return@synchronized null
        parse(raw)
    }

    private fun parse(raw: String): Page? {
        val json = unquote(raw)
        if (!json.startsWith("{")) return null
        val obj = runCatching { org.json.JSONObject(json) }.getOrNull() ?: return null
        if (obj.optBoolean("captcha", false)) {
            Logger.w("SearchView", "页面出现验证码，放弃本轮")
            return null
        }
        val result = obj.optJSONObject("result") ?: return null
        val content = result.optString("content", "")
        if (content.isBlank()) return null
        val links = mutableListOf<Pair<String, String>>()
        val arr = result.optJSONArray("links")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val it = arr.optJSONObject(i) ?: continue
                val u = it.optString("url", "")
                val t = it.optString("text", "")
                if (u.isNotEmpty() && t.isNotEmpty()) links.add(u to t)
                if (links.size >= 80) break
            }
        }
        return Page(
            url = result.optString("url", ""),
            title = result.optString("title", ""),
            content = content.take(MAX_CONTENT),
            links = links,
            captcha = false
        )
    }

    private fun unquote(raw: String): String {
        var s = raw.trim()
        if (s.length >= 2 && s.startsWith("\"") && s.endsWith("\"")) {
            s = s.substring(1, s.length - 1)
        }
        if (s.indexOf('\\') < 0) return s
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (val n = s[i + 1]) {
                    'n' -> sb.append('\n')
                    't' -> sb.append('\t')
                    'r' -> sb.append('\r')
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000C')
                    'u' -> {
                        if (i + 5 < s.length) {
                            val code = s.substring(i + 2, i + 6).toIntOrNull(16)
                            if (code != null) {
                                sb.append(code.toChar())
                                i += 6
                                continue
                            }
                        }
                        sb.append(n)
                    }
                    else -> sb.append(n)
                }
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }
}
