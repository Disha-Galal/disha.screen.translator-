// Copyright © 2026 Moustafa Mohamed Galal · Disha Labs
// This project By Gogo & Disha ®
package com.disha.screentranslator

import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

class CoreTest {
    private fun reply(raw: String) = JSONObject().put("candidates", JSONArray().put(
        JSONObject().put("content", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", raw))))
    )).toString()
    @Test fun splittingPreservesUnicode() {
        val text = "éÈا abc\n🍀some long words 🍀 ".repeat(300)
        val pieces = splitText(text, 9)
        assertEquals(text, pieces.joinToString(""))
        assertTrue(pieces.all { it.length <= 9 && !it.last().isHighSurrogate() })
    }
    @Test fun batchLimitsAndDuplicates() {
        val strings = (0..110).map { "Item $it" } + listOf("x".repeat(1600), "Item 5", "Item 8")
        val grouped = batches(strings)
        assertEquals(strings.distinct(), grouped.flatten())
        assertTrue(grouped.all { it.size <= 48 && it.sumOf(String::length) <= 6000 })
        assertEquals(2, batches((0..3).map { it.toString().repeat(1600) }).size)
    }
    @Test fun cropOffsetAndScale() {
        assertEquals(Box(22, 34, 60, 40), Box(6, 7, 30, 20).screen(10, 20, 2f))
        assertEquals(Box(17, 15, 9, 9), Box(1, 0, 9, 9).screen(16, 15, 1f))
    }
    @Test fun collision() {
        val box = Box(0, 0, 20, 20)
        assertTrue(box.overlaps(Box(19, 19, 7, 8)))
        assertFalse(box.overlaps(Box(20, 0, 7, 8)))
    }
    @Test fun direction() {
        assertTrue(rtl("ar-EG")); assertTrue(rtl("ar")); assertFalse(rtl("fr"))
    }
    @Test fun reorderedReply() {
        val json = """[{"id":1,"text":"اثنان"},{"id":0,"text":"واحد"}]"""
        assertEquals(listOf("واحد","اثنان"), parseReply(reply(json), 2))
    }
    @Test fun malformedAndMissing() {
        for (json in listOf("bad", "[]", """[{"id":0,"text":"a"}]""",
            """[{"id":0,"text":"a"},{"id":0,"text":"b"}]""",
            """[{"id":2,"text":"a"},{"id":0,"text":"b"}]""",
            """[{"id":1,"text":null},{"id":0,"text":"b"}]""")) {
            assertThrows(BadReply::class.java) { parseReply(reply(json), 2) }
        }
        assertThrows(BadReply::class.java) { parseReply("{}", 1) }
    }
    @Test fun payloadIsTextOnly() {
        val raw = GeminiTranslator.payload(listOf("URL https://example.org", "foo()"), "auto", "ar")
        assertFalse(raw.contains("inlineData"))
        val content = JSONObject(raw).getJSONArray("contents").getJSONObject(0).getJSONArray("parts").getJSONObject(0)
        assertEquals(2, JSONArray(content.getString("text")).length())
        assertTrue(GeminiTranslator.valid(MODEL))
        assertFalse(GeminiTranslator.valid("../other?key="))
    }
    @Test fun mockOfflineFailover() = runBlocking {
        for (error in listOf(ApiProblem(401), ApiProblem(403), ApiProblem(429), ApiProblem(503), IOException(), BadReply())) {
            var calls = 0
            val actual = fallback<String>({ calls++; throw error }, { assertSame(error, it); "local" })
            assertEquals(1, calls)
            assertEquals("local", actual)
        }
    }
    @Test fun cancellationDoesNotTranslate() {
        assertThrows(CancellationException::class.java) {
            runBlocking { fallback<String>({ throw CancellationException() }, { error("unexpected") }) }
        }
    }
    @Test fun retryAfterSecondsOrHttpDate() {
        assertEquals(31000L, retryUntil("30", 1000L))
        assertEquals(1445412480000L, retryUntil("Wed, 21 Oct 2015 07:28:00 GMT", 0))
        assertEquals(100L, retryUntil("bad", 100))
    }
    @Test fun lruIsIsolatedAndBounded() {
        val cache = TranslationCache(2)
        val k = CacheKey("a", "auto", "ar", "smart", MODEL)
        cache[k] = "أ"
        val b = k.copy(text = "b")
        cache[b] = "ب"
        assertEquals("أ", cache[k])
        cache[k.copy(text = "c")] = "ج"
        assertNull(cache[b])
        assertNull(cache[k.copy(to = "en")])
        assertNull(cache[k.copy(engine = "local")])
        assertNull(cache[k.copy(model = "another")])
        cache.clear()
        assertNull(cache[k])
    }
    @Test fun simultaneousRequests() {
        val gate = Gate()
        val go = CountDownLatch(1)
        val count = AtomicInteger()
        val threads = List(15) { thread { go.await(); if (gate.enter()) count.incrementAndGet() } }
        go.countDown()
        threads.forEach { it.join() }
        assertEquals(1, count.get())
        gate.leave()
        assertTrue(gate.enter())
    }
    @Test fun noEmbeddedGoogleKey() {
        val pattern = Regex("AIza[0-9A-Za-z_-]{35}")
        val root = File("src/main")
        assertTrue(root.isDirectory)
        assertFalse(root.walkTopDown().filter { it.isFile }.any { pattern.containsMatchIn(it.readText()) })
    }

    @Test fun partialBatchFailureReusesSuccessfulSegments() = runBlocking {
        TranslationEngine.cache.clear()
        val items = (0..49).map { Segment("text$it") } + Segment("text0")
        var calls = 0
        var errors = 0
        val output = TranslationEngine.route(items, "en", "ar", MODEL, true, request = { batch ->
            calls++
            if (calls == 2) throw ApiProblem(429)
            batch.map { "cloud$it" }
        }, local = { rest, result ->
            assertEquals(listOf("text48", "text49"), rest)
            rest.forEach { result[it] = "offline$it" }
        }, notice = { errors++ })
        assertEquals(2, calls)
        assertEquals(1, errors)
        assertEquals("cloudtext0", output.last().translated)
        assertEquals("offlinetext49", output[49].translated)
        val repeated = TranslationEngine.route(items.take(48), "en", "ar", MODEL, true,
            { error("duplicate network call") }, { _, _ -> error("unexpected fallback") }, { throw it })
        assertEquals(output.take(48), repeated)
    }

    @Test fun defaultModeNeverCallsGoogle() = runBlocking {
        val result = TranslationEngine.route(listOf(Segment("Hello")), "en", "ar", MODEL, false,
            { error("unexpected network") }, { _, values -> values["Hello"] = "مرحبا" }, { throw it })
        assertEquals("مرحبا", result.single().translated)
    }
}
