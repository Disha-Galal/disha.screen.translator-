// Copyright © 2026 Moustafa Mohamed Galal · Disha Labs
// This project By Gogo & Disha ®
package com.disha.screentranslator

import android.os.Bundle
import android.text.InputType
import android.text.method.PasswordTransformationMethod
import android.view.View
import android.widget.*
import kotlinx.coroutines.*

class SettingsActivity : ScreenActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        when (intent.getStringExtra("page")) {
            "api" -> api()
            "packs" -> packs()
            else -> appearance()
        }
    }
    private fun appearance() {
        heading(tr("Appearance", "المظهر"))
        body.card {
            fun slider(title: String, key: String, low: Int, high: Int, initial: Int) {
                val display = label("", 16, mint)
                val bar = SeekBar(context)
                bar.contentDescription = title
                bar.min = low
                bar.max = high
                bar.progress = number(key, initial)
                display.text = "$title  ·  ${bar.progress}"
                bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onStartTrackingTouch(view: SeekBar) = Unit
                    override fun onStopTrackingTouch(view: SeekBar) { FloatingOverlayService.instance?.restore() }
                    override fun onProgressChanged(view: SeekBar, n: Int, user: Boolean) {
                        display.text = "$title  ·  $n"
                        save(key, n)
                    }
                })
                addView(bar, -1, dp(50))
            }
            slider(tr("Bubble size (dp)", "حجم الفقاعة (dp)"), "size", 36, 80, 54)
            slider(tr("Bubble opacity %", "عتامة الفقاعة %"), "alpha", 25, 100, 95)
            slider(tr("Background opacity %", "عتامة الخلفية %"), "opacity", 40, 100, 94)
            choice(tr("Background", "الخلفية"), listOf(tr("Navy", "كحلي"), tr("Charcoal", "فحمي"), tr("Emerald", "زمردي")), number("bg")) { save("bg", it) }
            choice(tr("Results", "النتائج"), listOf(tr("In place", "فوق الأصل"), tr("Panel", "لوحة")), number("panel")) { save("panel", it) }
            toggle("original", tr("Show original in overlay", "عرض الأصل فوق الشاشة"))
            action(tr("Done", "تم"), true) { finish() }
        }
    }
    private fun packs() {
        heading(tr("Language packs", "حزم اللغات"))
        val first = intent.getStringArrayExtra("tags").orEmpty().toList()
        val status = body.label(tr("Checking…", "جارٍ الفحص…"))
        runUi {
            val installed = withContext(Dispatchers.IO) { Packs.installed() }
            status.text = tr("Download only what you use. English is built in.", "نزّل ما تحتاجه فقط. الإنجليزية مدمجة.")
            val tags = (first + target + source + "en" + Packs.languages).distinct().filter { it in Packs.languages }
            tags.forEach { tag ->
                body.card {
                    label(language(tag), 17, mint)
                    var ready = tag in installed
                    fun title() = if (ready) tr("Installed  ·  Delete", "متاحة  ·  حذف") else tr("Download", "تنزيل")
                    if (tag == "en") label(tr("Built in", "مدمجة"))
                    else {
                        lateinit var button: Button
                        button = action(title()) {
                            button.isEnabled = false
                            button.text = if (ready) tr("Removing…", "حذف…") else tr("Downloading…", "جارٍ التنزيل…")
                            runUi {
                                try {
                                    withContext(Dispatchers.IO) { Packs.change(tag, ready) }
                                    ready = !ready
                                } finally {
                                    button.isEnabled = true
                                    button.text = title()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    private fun api() {
        heading("Gemini API")
        body.card {
            label(tr("Use a project WITHOUT billing. Free-tier text may be used by Google to improve products. Never send sensitive text.",
                "استخدم مشروعًا دون فوترة. قد تستخدم Google نصوص الفئة المجانية لتحسين منتجاتها. تجنّب النصوص الحساسة."), 15, alert)
            fun field(title: String, value: String) = EditText(context).apply {
                hint = title
                contentDescription = title
                isSingleLine = true
                textDirection = View.TEXT_DIRECTION_LTR
                setText(value)
                addView(this)
            }
            val key = field("API Key", "")
            key.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            key.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            key.isSaveEnabled = false
            key.isEnabled = false
            runUi {
                try {
                    val saved = withContext(Dispatchers.IO) { SecureKeyStore.read(applicationContext) }
                    key.setText(saved)
                }
                finally { key.isEnabled = true }
            }
            action(tr("Show / hide key", "إظهار / إخفاء المفتاح")) {
                key.transformationMethod = if (key.transformationMethod == null) PasswordTransformationMethod.getInstance() else null
            }
            label(tr("Model ID · stable Flash or Flash-Lite", "معرّف موديل Flash أو Flash-Lite مستقر"))
            val name = field("Model ID", model)
            label(tr("Daily request limit · 0 disables", "حد الطلبات اليومي · صفر لإلغاء الحد"))
            val limit = field("0", number("limit").toString())
            limit.inputType = InputType.TYPE_CLASS_NUMBER
            languages()
            val counters = label(stats())
            val status = label(tr("Not tested", "لم يُختبر الاتصال"), 16, mint)
            suspend fun persist(): Boolean {
                val m = name.text.toString().trim()
                val n = limit.text.toString().toIntOrNull()
                if (!key.isEnabled || n == null || n < 0 || !GeminiTranslator.valid(m)) {
                    status.text = tr("Check model and limit", "تحقّق من الموديل والحد")
                    return false
                }
                val secret = key.text.toString().trim()
                key.isEnabled = false
                try { withContext(Dispatchers.IO) { SecureKeyStore.write(applicationContext, secret) } }
                finally { key.isEnabled = true }
                save("model", m)
                save("limit", n)
                status.text = tr("Saved", "تم الحفظ")
                return true
            }
            action(tr("Save", "حفظ"), true) { runUi { persist() } }
            action(tr("Save & test · 1 request", "حفظ واختبار · طلب واحد")) {
                runUi {
                    TranslationEngine.exclusive {
                        if (!persist()) return@exclusive
                        status.text = tr("Connecting…", "جارٍ الاتصال…")
                        try {
                            withContext(Dispatchers.IO) { GeminiTranslator.request(applicationContext, listOf("Hello"), "en", "ar", model) }
                            status.text = tr("Connected", "متصل")
                        } catch (e: Exception) { status.text = explain(e) }
                        finally { counters.text = stats() }
                    }
                }
            }
            action(tr("Remove saved key", "حذف المفتاح المحفوظ")) {
                if (!key.isEnabled) return@action
                key.setText("")
                prefs.edit().remove("secret").apply()
                status.text = tr("Removed", "تم الحذف")
            }
        }
    }
}
