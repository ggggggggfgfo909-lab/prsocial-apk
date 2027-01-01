package com.fleet.prsocial

import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("pr_fleet", MODE_PRIVATE)
        val accounts = (1..20).map { "acc_$it" }

        val keyInput = EditText(this).apply {
            hint = "Встав ключ prsa_..."
            setText(prefs.getString("api_token", ""))
        }
        val status = TextView(this).apply { text = "Пауза API: 60s | Код звіту: 583644886666" }
        val spinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, accounts)
        }
        val webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = WebViewClient()
            loadUrl("https://www.instagram.com/")
        }

        val saveBtn = Button(this).apply {
            text = "Зберегти ключ"
            setOnClickListener {
                prefs.edit().putString("api_token", keyInput.text.toString().trim()).apply()
                status.text = "Ключ збережено локально"
            }
        }

        val checkBtn = Button(this).apply {
            text = "Перевірити ключ (60s)"
            setOnClickListener {
                val token = keyInput.text.toString().trim()
                status.text = "Чекаємо ліміт 60s..."
                thread {
                    val res = PrSocialApi().services(token)
                    runOnUiThread { status.text = res.toString().take(180) }
                }
            }
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(keyInput)
            addView(saveBtn)
            addView(checkBtn)
            addView(spinner)
            addView(status)
            addView(webView, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ))
        }
        CookieManager.getInstance().setAcceptCookie(true)
        setContentView(root)
    }
}
