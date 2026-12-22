package com.example.alibabatranslator

import android.annotation.SuppressLint
import android.content.Context
import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.floatingactionbutton.FloatingActionButton

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private var isTranslationEnabled = true
    private var targetLang = "ru"

    private val prefs by lazy {
        getSharedPreferences("translator_prefs", Context.MODE_PRIVATE)
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        targetLang = when (prefs.getString("target_lang", "ru")) {
            "en" -> "en"
            else -> "ru"
        }

        webView = findViewById(R.id.webView)
        val fabTranslate = findViewById<FloatingActionButton>(R.id.fabTranslate)
        val langToggleGroup = findViewById<MaterialButtonToggleGroup>(R.id.langToggleGroup)

        langToggleGroup.check(if (targetLang == "en") R.id.btnLangEn else R.id.btnLangRu)
        langToggleGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val nextLang = if (checkedId == R.id.btnLangEn) "en" else "ru"
            if (nextLang == targetLang) return@addOnButtonCheckedListener

            targetLang = nextLang
            prefs.edit().putString("target_lang", targetLang).apply()
            Toast.makeText(
                this,
                "Язык перевода: ${targetLang.uppercase()}",
                Toast.LENGTH_SHORT
            ).show()

            if (isTranslationEnabled) {
                webView.evaluateJavascript("window.autoTranslatorActive = false;", null)
                webView.reload()
            }
        }

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            userAgentString = userAgentString.replace("; wv", "")
        }

        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (isTranslationEnabled) {
                    injectTranslator()
                }
            }
        }

        webView.loadUrl("https://m.alibaba.com/")

        fabTranslate.setOnClickListener {
            isTranslationEnabled = !isTranslationEnabled
            if (isTranslationEnabled) {
                webView.evaluateJavascript("window.autoTranslatorActive = false;", null)
                injectTranslator()
                Toast.makeText(this, "Перевод включён (${targetLang.uppercase()})", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Перевод на паузе", Toast.LENGTH_SHORT).show()
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) webView.goBack() else finish()
            }
        })
    }

    private fun injectTranslator() {
        val js = """
            (function() {
                if (window.autoTranslatorActive) return;
                window.autoTranslatorActive = true;
                const targetLang = '$targetLang';
                const cache = new Map();
                const cjkRegex = /[\u4e00-\u9fa5]/;

                async function translateText(text) {
                    const key = targetLang + ':' + text;
                    if (cache.has(key)) return cache.get(key);
                    try {
                        const url = 'https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=' + targetLang + '&dt=t&q=' + encodeURIComponent(text);
                        const res = await fetch(url);
                        const data = await res.json();
                        const translated = data[0].map(item => item[0]).join('');
                        cache.set(key, translated);
                        return translated;
                    } catch (_) {
                        return text;
                    }
                }

                async function walk(node) {
                    if (node.nodeType === 3) {
                        const raw = node.nodeValue ? node.nodeValue.trim() : '';
                        if (raw && cjkRegex.test(raw) && !node._translated) {
                            node._translated = true;
                            node.nodeValue = await translateText(raw);
                        }
                    } else if (node.nodeType === 1 && node.tagName !== 'SCRIPT' && node.tagName !== 'STYLE') {
                        node.childNodes.forEach(walk);
                    }
                }

                walk(document.body);
                new MutationObserver((mutations) => {
                    for (const m of mutations) {
                        m.addedNodes.forEach(walk);
                    }
                }).observe(document.body, { childList: true, subtree: true });
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }
}
