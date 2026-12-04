package com.ajx.botforge.ui.screens

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.ajx.botforge.data.Config
import com.ajx.botforge.data.Logger
import com.ajx.botforge.data.SecretStore
import com.ajx.botforge.ui.components.PageTopBar
import com.ajx.botforge.ui.components.SmallButton
import com.ajx.botforge.ui.text.Txt
import com.ajx.botforge.ui.theme.FontSize
import com.ajx.botforge.ui.theme.Spacing
import com.ajx.botforge.ui.theme.botColors

private const val LOGIN_UA =
    "Mozilla/5.0 (Linux; Android 13; SM-G991B) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/122.0.0.0 Mobile Safari/537.36"

private const val LOGIN_URL = "https://breezeblue.ai/auth/login?next=%2Fapp%2Fhome"

/**
 * 内置浏览器登录。UA 去掉 WebView 的 wv 标记，谷歌才会放行 OAuth；
 * window.open 不新开窗口，弹窗式登录才能在同一个页面里走完。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun TtsLoginScreen(
    accountId: String,
    onBack: () -> Unit,
    onSaved: () -> Unit
) {
    val c = botColors
    val status = remember { mutableStateOf(Txt.SET_TTS_LOGIN_HINT) }
    val web = remember { mutableStateOf<WebView?>(null) }
    val main = remember { Handler(Looper.getMainLooper()) }
    val account = remember(accountId) {
        Config.ttsAccounts().firstOrNull { it.id == accountId }
    }

    fun grab(silent: Boolean) {
        val cm = CookieManager.getInstance()
        cm.flush()
        val raw = cm.getCookie("https://breezeblue.ai").orEmpty()
        val hasSession = raw.split(";").map { it.trim() }
            .any { it.startsWith("breeze_blue_session=") }
        if (!hasSession) {
            if (!silent) status.value = Txt.SET_TTS_LOGIN_NEED_SIGNIN
            return
        }
        SecretStore.put(SecretStore.ttsAccountCookie(accountId), raw)
        status.value = Txt.SET_TTS_LOGIN_SAVED
        Logger.i("Voice", "账号 ${account?.name} 已保存网页 Cookie")
        onSaved()
    }

    Column(modifier = Modifier.fillMaxSize().background(c.bg1)) {
        PageTopBar(
            title = Txt.SET_TTS_LOGIN_TITLE,
            subtitle = account?.name,
            onBack = {
                val w = web.value
                if (w != null && w.canGoBack()) w.goBack() else onBack()
            }
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.md, vertical = Spacing.sm)
        ) {
            Text(text = status.value, color = c.textLow, fontSize = FontSize.caption)
            Spacer(Modifier.height(Spacing.sm))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                SmallButton(text = Txt.SET_TTS_LOGIN_RELOAD, onClick = { web.value?.reload() })
                SmallButton(
                    text = Txt.SET_TTS_LOGIN_GRAB,
                    primary = true,
                    onClick = { grab(false) }
                )
            }
        }
        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.userAgentString = LOGIN_UA
                        settings.loadsImagesAutomatically = true
                        settings.setSupportMultipleWindows(false)
                        CookieManager.getInstance().setAcceptCookie(true)
                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                        CookieManager.getInstance().removeAllCookies(null)
                        CookieManager.getInstance().flush()
                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(v: WebView?, url: String?) {
                                main.postDelayed({ grab(true) }, 1500)
                            }
                        }
                        web.value = this
                        loadUrl(LOGIN_URL)
                    }
                }
            )
        }
    }
}
