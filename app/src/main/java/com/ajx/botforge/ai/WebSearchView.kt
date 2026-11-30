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

/**
 * 用系统 WebView 真正渲染搜索结果页，再在页面内提取 li.b_algo，
 * 避开裸 HTTP 被识别为爬虫、拿不到真实 DOM 的问题。
 * 只在主线程创建 WebView，调用方可在任意线程等待结果。
 */
object WebSearchView {

    private const val UA =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/122.0.0.0 Mobile Safari/537.36"

    private const val EXTRACT_JS = """
(function(){
  var out=[];
  var nodes=document.querySelectorAll('li.b_algo');
  for (var i=0;i<nodes.length;i++){
    var n=nodes[i];
    var h=n.querySelector('h2');
    if(!h) continue;
    var a=h.querySelector('a')||h.parentNode;
    var href=a&&a.href?a.href:'';
    if(!href||href.indexOf('http')!==0) continue;
    var sn=n.querySelector('.b_caption p, .b_lineclamp2, .b_lineclamp3, p');
    var txt=sn?sn.innerText:'';
    out.push({t:h.innerText||'',u:href,s:txt||''});
    if(out.length>=12) break;
  }
  return JSON.stringify(out);
})()
"""

    private val lock = Any()

    @SuppressLint("SetJavaScriptEnabled")
    fun search(ctx: Context, query: String, limit: Int, timeoutMs: Long = 12000): List<WebSearch.Item> {
        val url = "https://cn.bing.com/search?q=" +
            java.net.URLEncoder.encode(query, "UTF-8") + "&setlang=zh-CN&ensearch=0"
        val latch = CountDownLatch(1)
        val holder = arrayOfNulls<String>(1)
        val main = Handler(Looper.getMainLooper())

        main.post {
            var view: WebView? = null
            try {
                view = WebView(ctx.applicationContext)
                val settings = view.settings
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.userAgentString = UA
                settings.loadsImagesAutomatically = false
                view.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(v: WebView?, u: String?) {
                        // 页面可能还在补内容，稍等一拍再取
                        main.postDelayed({
                            try {
                                v?.evaluateJavascript(EXTRACT_JS) { value ->
                                    holder[0] = value
                                    latch.countDown()
                                }
                            } catch (e: Exception) {
                                Logger.w("SearchView", "取结果失败: " + e.message)
                                latch.countDown()
                            }
                        }, 900)
                    }

                    override fun onReceivedError(
                        v: WebView?, code: Int, desc: String?, failingUrl: String?
                    ) {
                        Logger.w("SearchView", "加载失败 $code $desc")
                        latch.countDown()
                    }
                }
                view.loadUrl(url)
            } catch (e: Exception) {
                Logger.w("SearchView", "WebView 不可用: " + e.message)
                try {
                    view?.destroy()
                } catch (_: Exception) {
                }
                latch.countDown()
                return@post
            }
            // 无论成功与否，超时都要收工并释放
            main.postDelayed({
                if (latch.count > 0) {
                    Logger.w("SearchView", "取结果超时")
                    latch.countDown()
                }
                try {
                    view?.stopLoading()
                    view?.destroy()
                } catch (_: Exception) {
                }
            }, timeoutMs + 3000)
        }

        if (!latch.await(timeoutMs, TimeUnit.MILLISECONDS)) {
            Logger.w("SearchView", "等待超时")
            return emptyList()
        }
        val raw = holder[0] ?: return emptyList()
        return parse(raw, limit)
    }

    /** evaluateJavascript 回传的是被转义的 JSON 字符串字面量，需要先还原 */
    private fun parse(raw: String, limit: Int): List<WebSearch.Item> {
        val json = unquote(raw)
        if (!json.startsWith("[")) return emptyList()
        val out = mutableListOf<WebSearch.Item>()
        for (obj in splitObjects(json)) {
            val t = field(obj, "t")
            val u = field(obj, "u")
            val s = field(obj, "s")
            if (t.length < 2 || u.isEmpty()) continue
            out.add(WebSearch.Item(t, u, s.take(300)))
            if (out.size >= limit) break
        }
        return out
    }

    private fun unquote(raw: String): String {
        var s = raw.trim()
        if (s.length >= 2 && s.startsWith("\"") && s.endsWith("\"")) {
            s = s.substring(1, s.length - 1)
        }
        val sb = StringBuilder()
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
                            val hex = s.substring(i + 2, i + 6)
                            val code = hex.toIntOrNull(16)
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

    private fun splitObjects(json: String): List<String> {
        val out = mutableListOf<String>()
        var depth = 0
        var start = -1
        var inStr = false
        var esc = false
        for (i in json.indices) {
            val c = json[i]
            if (inStr) {
                if (esc) esc = false
                else if (c == '\\') esc = true
                else if (c == '"') inStr = false
                continue
            }
            when (c) {
                '"' -> inStr = true
                '{' -> {
                    if (depth == 0) start = i
                    depth++
                }
                '}' -> {
                    depth--
                    if (depth == 0 && start >= 0) {
                        out.add(json.substring(start, i + 1))
                        start = -1
                    }
                }
            }
        }
        return out
    }

    private fun field(obj: String, key: String): String {
        val k = "\"$key\":\""
        val i = obj.indexOf(k)
        if (i < 0) return ""
        val sb = StringBuilder()
        var j = i + k.length
        while (j < obj.length) {
            val c = obj[j]
            if (c == '\\' && j + 1 < obj.length) {
                when (val n = obj[j + 1]) {
                    'n' -> sb.append(' ')
                    't' -> sb.append(' ')
                    'r' -> sb.append(' ')
                    'u' -> {
                        if (j + 5 < obj.length) {
                            val code = obj.substring(j + 2, j + 6).toIntOrNull(16)
                            if (code != null) {
                                sb.append(code.toChar())
                                j += 6
                                continue
                            }
                        }
                    }
                    else -> sb.append(n)
                }
                j += 2
            } else if (c == '"') {
                break
            } else {
                sb.append(c)
                j++
            }
        }
        return sb.toString().trim()
    }
}
