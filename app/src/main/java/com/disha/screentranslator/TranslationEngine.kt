// Copyright © 2026 Moustafa Mohamed Galal · Disha Labs
// This project By Gogo & Disha ®
package com.disha.screentranslator

import android.content.Context
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.translate.*
import kotlinx.coroutines.*
import kotlinx.coroutines.tasks.await

object Packs {
    val languages get() = TranslateLanguage.getAllLanguages().sorted()
    private val manager get() = RemoteModelManager.getInstance()
    suspend fun installed() = manager.getDownloadedModels(TranslateRemoteModel::class.java).await().map { it.language }.toSet() + "en"
    suspend fun change(tag: String, remove: Boolean) {
        if (tag == "en") return
        val model = TranslateRemoteModel.Builder(tag).build()
        if (remove) manager.deleteDownloadedModel(model).await()
        else manager.download(model, DownloadConditions.Builder().build()).await()
    }
}

object TranslationEngine {
    val cache = TranslationCache()
    private val gate = Gate()
    private var running: Job? = null
    // جميع نقاط الدخول تمر بالقفل نفسه، بما فيها اختبار الاتصال.
    suspend fun exclusive(block: suspend () -> Unit) {
        if (!gate.enter()) throw Busy()
        running = currentCoroutineContext().job
        try { block() } finally { running = null; gate.leave() }
    }
    fun cancel() { running?.cancel() }
    class Busy : Exception()

    suspend fun translate(c: Context, inputs: List<Segment>, useGemini: Boolean = c.smart, notice: (Exception) -> Unit): List<ResultText> =
        withContext(Dispatchers.IO) {
            val to = c.target
            val from = c.source
            val model = c.model
            val output = route(inputs, from, to, model, useGemini,
                request = { GeminiTranslator.request(c, it, from, to, model) },
                local = { strings, results -> offline(strings, from, to, results) },
                notice = { e -> withContext(Dispatchers.Main) { notice(e) } })
            ensureActive()
            c.save("translations", c.number("translations") + 1)
            output
        }

    internal suspend fun route(
        inputs: List<Segment>, from: String, to: String, model: String, useGemini: Boolean,
        request: suspend (List<String>) -> List<String>,
        local: suspend (List<String>, MutableMap<String, String>) -> Unit,
        notice: suspend (Exception) -> Unit
    ): List<ResultText> {
        val parts = inputs.map { splitText(it.text) }
        val unique = parts.flatten().filterNot { it.isBlank() }.distinct()
        val results = mutableMapOf<String, String>()
        var smart = useGemini
        fun key(s: String) = CacheKey(s, from, to, "smart", model)
        if (smart) {
            for (s in unique) cache[key(s)]?.let { results[s] = it }
            for (batch in batches(unique.filterNot { results.containsKey(it) })) {
                currentCoroutineContext().ensureActive()
                val translated = fallback({
                    request(batch).also { if (it.size != batch.size) throw BadReply() }
                }, { e ->
                    notice(e)
                    smart = false
                    emptyList()
                })
                if (!smart) break
                currentCoroutineContext().ensureActive()
                batch.zip(translated).forEach { (s, answer) ->
                    results[s] = answer
                    cache[key(s)] = answer
                }
            }
        }
        if (!smart) local(unique.filterNot { results.containsKey(it) }, results)
        val output = inputs.mapIndexed { index, segment ->
            ResultText(segment, parts[index].joinToString("") { s ->
                if (s.isBlank()) s else results.getValue(s).trimEnd() + s.takeLastWhile(Char::isWhitespace)
            })
        }
        return output
    }

    private suspend fun offline(strings: List<String>, from: String, to: String, results: MutableMap<String, String>) {
        if (strings.isEmpty()) return
        val groups = if (from != "auto") mapOf(from to strings) else {
            val detector = LanguageIdentification.getClient(LanguageIdentificationOptions.Builder().setConfidenceThreshold(.45f).build())
            try {
                suspend fun detect(text: String) = TranslateLanguage.fromLanguageTag(detector.identifyLanguage(text).await())
                val main = detect(strings.joinToString("\n").take(1000))
                currentCoroutineContext().ensureActive()
                strings.groupBy { s ->
                    (if (s.length >= 20 || main == null) detect(s) else null) ?: main
                    ?: if (s.any(Char::isLetter)) throw UnknownLanguage() else to
                }
            } finally { detector.close() }
        }
        val pending = mutableMapOf<String, List<String>>()
        groups.forEach { (lang, texts) ->
            val todo = texts.filter { s ->
                val hit = if (lang == to) s else cache[CacheKey(s, lang, to, "local", "")]
                if (hit != null) results[s] = hit
                hit == null
            }
            if (todo.isNotEmpty()) pending[lang] = todo
        }
        if (pending.isEmpty()) return
        val missing = (pending.keys + to) - Packs.installed()
        if (missing.isNotEmpty()) throw Missing(missing.toList())
        for ((lang, texts) in pending) {
            val translator = Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(lang).setTargetLanguage(to).build())
            try {
                for (s in texts) {
                    currentCoroutineContext().ensureActive()
                    val out = translator.translate(s).await()
                    currentCoroutineContext().ensureActive()
                    results[s] = out
                    cache[CacheKey(s, lang, to, "local", "")] = out
                }
            } finally { translator.close() }
        }
    }
}
