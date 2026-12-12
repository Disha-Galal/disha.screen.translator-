// Copyright © 2026 Moustafa Mohamed Galal · Disha Labs
// This project By Gogo & Disha ®
package com.disha.screentranslator

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.*

@Suppress("DEPRECATION")
class MainActivity : ScreenActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        heading("Disha  /  " + tr("Translator", "المترجم"))
    }
    override fun onResume() {
        super.onResume()
        FloatingOverlayService.changed = ::render
        render()
    }
    override fun onPause() { FloatingOverlayService.changed = null; super.onPause() }
    private fun render() {
        body.removeAllViews()
        val active = FloatingOverlayService.instance
        body.card {
            label(if (active == null) tr("○  Stopped", "○  متوقفة") else tr("●  Active", "●  نشطة"), 21, if (active == null) muted else mint)
            label(tr("Tap the bubble to translate. Hold for tools.", "اضغط الفقاعة للترجمة، واضغط مطولًا للأدوات."))
            action(if (active == null) tr("Start service", "تشغيل الخدمة") else tr("Stop service", "إيقاف الخدمة"), true) {
                if (active == null) begin() else active.shutdown()
            }
            if (active != null) action(tr("Restore bubble", "استعادة الفقاعة")) { active.restore(); moveTaskToBack(true) }
            action(tr("Translate pasted text", "ترجمة نص ملصق")) { startActivity(Intent(this@MainActivity, TextActivity::class.java)) }
        }
        body.card {
            choice(tr("Engine", "المحرك"), listOf(tr("Auto", "تلقائي"), tr("Fast · Local", "سريع · محلي"), tr("Smart · Gemini", "ذكي · Gemini")), number("engine")) {
                save("engine", it)
            }
            toggle("context", tr("Advanced context in Auto", "سياق متقدّم في الوضع التلقائي"))
            label(tr("Smart and advanced context send text to Google. Use an unbilled project.", "الوضع الذكي والسياق المتقدّم يرسلان النص إلى Google. استخدم مشروعًا دون فوترة."), 13)
            choice(tr("Capture", "طريقة الترجمة"), listOf(tr("Full screen", "كامل الشاشة"), tr("Region", "منطقة"), tr("Selected / paste", "تحديد أو لصق")), number("mode")) { save("mode", it) }
            languages()
        }
        body.card {
            label(tr("Preferences", "التفضيلات"), 19, mint)
            action(tr("Language packs", "حزم اللغات")) { settings("packs") }
            action(tr("Gemini API", "إعدادات Gemini API")) { settings("api") }
            action(tr("Bubble & results", "الفقاعة وعرض النتائج")) { settings("bubble") }
            action(tr("Check permissions", "فحص الأذونات")) {
                val overlay = Settings.canDrawOverlays(this@MainActivity)
                val notifications = getSystemService(NotificationManager::class.java).areNotificationsEnabled()
                fun mark(ok: Boolean) = if (ok) "✓" else "×"
                android.app.AlertDialog.Builder(this@MainActivity)
                    .setMessage(tr("Overlay", "الظهور فوق التطبيقات") + "  " + mark(overlay) + "\n" +
                        tr("Notifications", "الإشعارات") + "  " + mark(notifications) + "\n" +
                        tr("Projection session", "جلسة الالتقاط") + "  " + mark(active != null))
                    .setPositiveButton(android.R.string.ok, null)
                    .setNeutralButton(tr("Settings", "الإعدادات")) { _, _ ->
                        if (!overlay) overlayPermission() else startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
                    }.show()
            }
        }
        body.card {
            label(tr("Translations", "الترجمات") + "   " + number("translations"), 18, mint)
            label(stats())
            action(tr("Clear memory cache", "مسح ذاكرة الترجمة")) {
                TranslationEngine.cache.clear()
                toast(tr("Cleared", "تم المسح"))
            }
            action(tr("Emergency stop", "إيقاف طارئ")) {
                TranslationEngine.cancel()
                FloatingOverlayService.instance?.shutdown()
                stopService(Intent(this@MainActivity, FloatingOverlayService::class.java))
                TranslationEngine.cache.clear()
            }.setTextColor(alert)
        }
    }
    private fun overlayPermission() {
        startActivityForResult(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")), 21)
    }
    private fun begin() {
        if (!Settings.canDrawOverlays(this)) return overlayPermission()
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 22)
        } else consent()
    }
    private fun consent() {
        val manager = getSystemService(MediaProjectionManager::class.java)
        val intent = if (Build.VERSION.SDK_INT >= 34)
            manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
        else manager.createScreenCaptureIntent()
        startActivityForResult(intent, 23)
    }
    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(code, permissions, grantResults)
        if (code == 22) consent()
    }
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 21 && Settings.canDrawOverlays(this)) begin()
        if (requestCode == 23 && resultCode == RESULT_OK && data != null) {
            startForegroundService(Intent(this, FloatingOverlayService::class.java).putExtra("consent", data))
            moveTaskToBack(true)
        }
    }
}
fun android.content.Context.stats() = tr("API · session / today", "طلبات API · الجلسة / اليوم") + "   ${Usage.session} / ${Usage.today(this)}"
