// Copyright © 2026 Moustafa Mohamed Galal · Disha Labs
// This project By Gogo & Disha ®
package com.disha.screentranslator

import android.content.Intent
import android.os.Bundle
import android.widget.EditText

class TextActivity : ScreenActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        heading(getString(R.string.translate))
        val initial = if (intent.action == Intent.ACTION_PROCESS_TEXT)
            intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty() else ""
        body.card {
            languages()
            val input = EditText(context).apply {
                hint = tr("Paste here", "الصق هنا")
                minLines = 3
                setText(initial)
            }
            addView(input)
            label(if (smart) tr("Text will be sent to Google", "سيُرسل النص إلى Google") else tr("On device", "على الجهاز"))
            val output = label("", 20, mint)
            output.setTextIsSelectable(true)
            action(tr("Translate", "ترجم"), true) {
                val text = input.text.toString().trim()
                if (text.isNotEmpty()) runUi {
                    TranslationEngine.exclusive {
                        output.text = ""
                        val result = TranslationEngine.translate(applicationContext, listOf(Segment(text))) { toast(explain(it)) }
                        output.text = result.first().translated
                    }
                }
            }
            action(tr("Copy translation", "نسخ الترجمة")) { copyText(output.text.toString()) }
            action(tr("Share", "مشاركة")) { share(output.text.toString()) }
            action(tr("Close", "إغلاق")) { finish() }
        }
    }
}
