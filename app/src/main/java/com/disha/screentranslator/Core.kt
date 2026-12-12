// Copyright © 2026 Moustafa Mohamed Galal · Disha Labs
// This project By Gogo & Disha ®
package com.disha.screentranslator

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

data class Box(val x: Int, val y: Int, val w: Int, val h: Int) {
    fun screen(left: Int, top: Int, scale: Float) =
        Box(left + (x * scale).toInt(), top + (y * scale).toInt(), (w * scale).toInt(), (h * scale).toInt())
    fun overlaps(b: Box) = x < b.x + b.w && b.x < x + w && y < b.y + b.h && b.y < y + h
}
data class Segment(val text: String, val box: Box? = null, val lines: List<Box> = emptyList())
data class ResultText(val input: Segment, val translated: String)
data class CacheKey(val text: String, val from: String, val to: String, val engine: String, val model: String)
class TranslationCache(private val size: Int = 128) {
    private val data = object : LinkedHashMap<CacheKey, String>(size, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CacheKey, String>) = this.size > this@TranslationCache.size
    }
    @Synchronized operator fun get(key: CacheKey) = data[key]
    @Synchronized operator fun set(key: CacheKey, value: String) { data[key] = value }
    @Synchronized fun clear() = data.clear()
}
class Gate {
    private val busy = AtomicBoolean()
    fun enter() = busy.compareAndSet(false, true)
    fun leave() = busy.set(false)
}
fun rtl(language: String) = language.substringBefore('-') in setOf("ar", "fa", "ur", "he", "yi")
fun splitText(input: String, limit: Int = 1600): List<String> {
    require(limit >= 2)
    val parts = mutableListOf<String>()
    var start = 0
    while (start < input.length) {
        var end = minOf(start + limit, input.length)
        if (end < input.length) {
            val space = input.lastIndexOfAny(charArrayOf(' ', '\n'), end - 1)
            if (space > start + limit / 2) end = space + 1
            if (input[end - 1].isHighSurrogate()) end--
        }
        parts += input.substring(start, end)
        start = end
    }
    return parts
}
fun batches(inputs: List<String>): List<List<String>> {
    val groups = mutableListOf<MutableList<String>>()
    var count = 0
    for (s in inputs.distinct()) {
        if (groups.isEmpty() || count + s.length > 6000 || groups.last().size >= 48) {
            groups.add(mutableListOf())
            count = 0
        }
        groups.last().add(s)
        count += s.length
    }
    return groups
}
class BadReply : Exception()
class ApiProblem(val status: Int) : Exception()
class Missing(val tags: List<String>) : Exception()
class UnknownLanguage : Exception()

fun parseReply(body: String, count: Int): List<String> {
    try {
        val candidate = JSONObject(body).getJSONArray("candidates").getJSONObject(0)
        if (candidate.optString("finishReason", "STOP") != "STOP") throw BadReply()
        val parts = candidate.getJSONObject("content").getJSONArray("parts")
        val raw = (0 until parts.length()).joinToString("") {
            val p = parts.getJSONObject(it)
            if (p.optBoolean("thought")) "" else p.getString("text")
        }
        val array = JSONArray(raw)
        if (array.length() != count) throw BadReply()
        val output = arrayOfNulls<String>(count)
        repeat(count) {
            val row = array.getJSONObject(it)
            val id = row.get("id") as? Int ?: throw BadReply()
            val text = row.get("text") as? String ?: throw BadReply()
            if (text.isBlank() || id !in output.indices || output[id] != null) throw BadReply()
            output[id] = text
        }
        return output.map { it ?: throw BadReply() }
    } catch (_: Exception) { throw BadReply() }
}
fun retryUntil(header: String?, now: Long): Long {
    val delay = header?.trim()?.toLongOrNull()
    if (delay != null) return now + delay.coerceIn(0, (Long.MAX_VALUE - now) / 1000) * 1000
    return runCatching { ZonedDateTime.parse(header, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }
        .getOrDefault(now)
}

// لا نعيد إرسال دفعة فاشلة ولا نبتلع إلغاء المستخدم للمهمة.
suspend fun <T> fallback(online: suspend () -> T, local: suspend (Exception) -> T): T =
    try { online() } catch (e: CancellationException) { throw e } catch (e: Exception) { local(e) }
