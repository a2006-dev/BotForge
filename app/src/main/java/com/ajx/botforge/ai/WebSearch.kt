package com.ajx.botforge.ai

import com.ajx.botforge.data.Logger
import java.net.URLEncoder

object WebSearch {
    private const val MAX_PROMPT_CHARS = 4000

    data class Item(val title: String, val url: String, val snippet: String)

    @Volatile
    private var ctxProvider: () -> android.content.Context? = { null }

    fun install(ctx: android.content.Context) {
        ctxProvider = { ctx.applicationContext }
    }

    fun searchUrl(query: String): String =
        "https://cn.bing.com/search?q=" + URLEncoder.encode(query, "UTF-8") + "&setlang=zh-CN&ensearch=0"

    /**
     * 用真实浏览器加载搜索结果页，再把页面正文整体交给模型。
     * 不挑选结果区块：搜索引擎对不同查询会切换版式，按单一选择器取会漏掉大半。
     */
    fun search(query: String, timeoutMs: Long = 20000): WebSearchView.Page? {
        val ctx = ctxProvider()
        if (ctx == null) {
            Logger.w("Search", "没有 Context，跳过联网")
            return null
        }
        val url = searchUrl(query)
        val page = runCatching { WebSearchView.visit(ctx, url, timeoutMs) }.getOrElse {
            Logger.w("Search", "WebView 检索异常：${it.message}")
            null
        }
        if (page == null) {
            Logger.w("Search", "没有可用结果，本轮不注入搜索内容")
            return null
        }
        Logger.i("Search", "取得 ${page.content.length} 字 / ${page.links.size} 条链接")
        return page
    }

    fun toPrompt(query: String, page: WebSearchView.Page?): String {
        if (page == null || page.content.isBlank()) return ""
        val body = page.content.take(MAX_PROMPT_CHARS)
        return buildString {
            append("【刚联网检索到的页面】关键词：").append(query).append('\n')
            if (page.title.isNotBlank()) append("标题：").append(page.title).append('\n')
            append("----\n")
            append(body)
            append("\n----\n")
            append("以上是搜索引擎服务端返回的真实内容，请据此回答；页面里没有的不许编造。")
        }
    }
}
