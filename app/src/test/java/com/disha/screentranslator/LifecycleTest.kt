// Copyright © 2026 Moustafa Mohamed Galal · Disha Labs
// This project By Gogo & Disha ®
package com.disha.screentranslator

import android.content.Intent
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class LifecycleTest {
    @Test @Config(qualifiers = "ar-rEG")
    fun arabicHome() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertTrue(activity.findViewById<TextView>(R.id.title).text.contains("المترجم"))
        assertEquals(View.LAYOUT_DIRECTION_RTL, activity.resources.configuration.layoutDirection)
        assertEquals("ar", activity.target)
        assertFalse(activity.smart)
        assertTrue(activity.body.childCount >= 4)
        controller.pause().stop().destroy()
        assertEquals(0, ScreenActivity.visible)
    }

    @Test
    fun refreshesPrivacyNoticeAfterSettingsChange() {
        val controller = Robolectric.buildActivity(TextActivity::class.java).setup()
        val activity = controller.get()
        fun shows(text: String, view: View = activity.body): Boolean = when (view) {
            is TextView -> view.text.toString() == text
            is ViewGroup -> (0 until view.childCount).any { shows(text, view.getChildAt(it)) }
            else -> false
        }
        val local = activity.tr("On device", "على الجهاز")
        assertTrue(shows(local))
        controller.pause()
        activity.save("engine", 2)
        controller.resume()
        assertTrue(shows(activity.tr("Text will be sent to Google", "سيُرسل النص إلى Google")))
        assertFalse(shows(local))
        controller.pause().stop().destroy()
    }

    @Test fun selectedTextWithoutService() {
        val intent = Intent(Intent.ACTION_PROCESS_TEXT).putExtra(Intent.EXTRA_PROCESS_TEXT, "مرحبا")
        val controller = Robolectric.buildActivity(TextActivity::class.java, intent).setup()
        assertTrue(controller.get().body.childCount > 0)
        assertNull(FloatingOverlayService.instance)
        controller.pause().stop().destroy()
    }

    @Test fun shutdownRemovesWindowCancelsTaskAndClearsCache() {
        ShadowSettings.setCanDrawOverlays(true)
        val controller = Robolectric.buildService(FloatingOverlayService::class.java).create()
        val service = controller.get()
        service.restore()
        val field = service.javaClass.getDeclaredField("overlay").apply { isAccessible = true }
        val overlay = field.get(service) as TranslationOverlay
        val root = overlay.javaClass.getDeclaredField("root").apply { isAccessible = true }
        assertNotNull(root.get(overlay))
        val key = CacheKey("foo", "en", "ar", "local", "")
        TranslationEngine.cache[key] = "bar"
        val job = CoroutineScope(Dispatchers.Main).launch(start = CoroutineStart.UNDISPATCHED) {
            TranslationEngine.exclusive { awaitCancellation() }
        }
        service.shutdown()
        service.shutdown()
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(root.get(overlay))
        assertTrue(job.isCancelled)
        assertNull(TranslationEngine.cache[key])
        assertTrue(shadowOf(service).isStoppedBySelf)
        assertTrue(shadowOf(service).isForegroundStopped)
        controller.destroy()
    }
    @Test fun refusedOverlayStopsService() {
        ShadowSettings.setCanDrawOverlays(false)
        val controller = Robolectric.buildService(FloatingOverlayService::class.java).create()
        val service = controller.get()
        assertEquals(android.app.Service.START_NOT_STICKY, service.onStartCommand(Intent(), 0, 1))
        assertTrue(shadowOf(service).isStoppedBySelf)
        controller.destroy()
    }
}
