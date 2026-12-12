// Copyright © 2026 Moustafa Mohamed Galal · Disha Labs
// This project By Gogo & Disha ®
package com.disha.screentranslator

import android.app.Activity
import android.content.*
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.*
import android.widget.*
import kotlinx.coroutines.*
import java.util.Locale

val mint = Color.rgb(76, 231, 182)
val ink = Color.rgb(9, 22, 33)
val muted = Color.rgb(172, 192, 211)
val navy = Color.rgb(21, 33, 49)
val alert = Color.rgb(255, 139, 141)
fun Context.dp(n: Int) = (resources.displayMetrics.density * n).toInt()
fun Context.round(color: Int, radius: Int = 14) = GradientDrawable().apply {
    cornerRadius = dp(radius).toFloat()
    setColor(color)
}
fun Context.column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
fun LinearLayout.card(block: LinearLayout.() -> Unit): LinearLayout = context.column().apply {
    background = context.round(navy, 20)
    val p = context.dp(16)
    setPadding(p, p, p, p)
    this@card.addView(this, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = p })
    block()
}
fun LinearLayout.label(s: String, size: Int = 15, color: Int = muted) = TextView(context).apply {
    text = s
    textSize = size.toFloat()
    setTextColor(color)
    setPadding(0, context.dp(4), 0, context.dp(6))
    this@label.addView(this, -1, -2)
}
fun LinearLayout.action(s: String, primary: Boolean = false, click: () -> Unit) = Button(context).apply {
    text = s
    isAllCaps = false
    textSize = 16f
    minHeight = context.dp(48)
    setTextColor(if (primary) ink else Color.WHITE)
    background = context.round(if (primary) mint else Color.rgb(36, 56, 76))
    setOnClickListener { click() }
    this@action.addView(this, LinearLayout.LayoutParams(-1, -2).apply { topMargin = context.dp(7) })
}
fun LinearLayout.choice(title: String, options: List<String>, selected: Int, change: (Int) -> Unit) {
    label(title, 14, mint)
    addView(Spinner(context).apply {
        contentDescription = title
        minimumHeight = context.dp(48)
        adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, options)
        setSelection(selected.coerceAtLeast(0))
        var current = selected
        onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (position != current) { current = position; change(position) }
            }
        }
    }, -1, -2)
}
fun Context.language(tag: String) = Locale.forLanguageTag(tag).getDisplayLanguage(resources.configuration.locales[0]) + "  ·  " + tag
fun LinearLayout.languages() {
    val langs = Packs.languages
    val options = langs.map { context.language(it) }
    choice(context.tr("From", "من"), listOf(context.tr("Detect language", "تعرّف تلقائي")) + options,
        langs.indexOf(context.source) + 1) { context.save("source", (listOf("auto") + langs)[it]) }
    choice(context.tr("To", "إلى"), options, langs.indexOf(context.target)) { context.save("target", langs[it]) }
}
fun LinearLayout.toggle(key: String, title: String, changed: () -> Unit = {}) {
    addView(CheckBox(context).apply {
        text = title
        minHeight = context.dp(48)
        isChecked = context.number(key) == 1
        setOnCheckedChangeListener { _, on -> context.save(key, if (on) 1 else 0); changed() }
    })
}
fun Context.toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
fun Context.explain(e: Exception): String = when (e) {
    is Missing -> tr("Download packs", "نزّل الحزم") + "  " + e.tags.joinToString()
    is UnknownLanguage -> tr("Select the source language manually", "حدّد اللغة المصدر يدويًا")
    is TranslationEngine.Busy -> tr("Already translating", "توجد ترجمة جارية")
    is BadReply -> tr("Invalid or incomplete reply", "استجابة ناقصة أو غير صالحة")
    is ApiProblem -> when (e.status) {
        0 -> tr("Add a Gemini key", "أدخل مفتاح Gemini")
        -1 -> tr("Daily limit reached", "بلغت الحد اليومي")
        400, 401 -> tr("Check key or request", "تحقّق من المفتاح أو الطلب")
        403 -> tr("Access denied", "الوصول مرفوض")
        404 -> tr("Model unavailable", "الموديل غير متاح")
        429 -> tr("Quota or waiting period", "نفاد الحصة أو فترة انتظار")
        in 500..599 -> tr("Google server error", "خطأ في خادم Google")
        else -> tr("Request failed", "فشل الطلب")
    } + if (e.status > 0) " (${e.status})" else ""
    is java.io.IOException -> tr("Network unavailable", "تعذّر الاتصال")
    else -> tr("Failed. Check permissions, packs and connection.", "تعذّر التنفيذ. راجع الأذونات والحزم والاتصال.")
}
fun Context.settings(page: String, tags: List<String> = emptyList()) =
    startActivity(Intent(this, SettingsActivity::class.java).putExtra("page", page).putExtra("tags", tags.toTypedArray())
        .apply { if (this@settings !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) })
fun Context.copyText(s: String) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Disha", s))
    toast(tr("Copied", "تم النسخ"))
}
fun Context.share(s: String) = startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND)
    .setType("text/plain").putExtra(Intent.EXTRA_TEXT, s), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

abstract class ScreenActivity : Activity() {
    companion object { var visible = 0 }
    val ui = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    lateinit var body: LinearLayout
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContentView(R.layout.screen)
        body = findViewById(R.id.body)
    }
    fun heading(s: String) { findViewById<TextView>(R.id.title).text = s }
    override fun onStart() { super.onStart(); visible++ }
    override fun onStop() { visible--; super.onStop() }
    override fun onDestroy() { ui.cancel(); super.onDestroy() }
    fun runUi(block: suspend () -> Unit) = ui.launch {
        try { block() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            toast(explain(e))
            if (e is Missing) settings("packs", e.tags)
        }
    }
}
