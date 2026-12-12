// Copyright © 2026 Moustafa Mohamed Galal · Disha Labs
// This project By Gogo & Disha ®
package com.disha.screentranslator

import android.app.*
import android.content.Intent
import android.content.res.Configuration
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjectionManager
import android.os.IBinder
import android.provider.Settings
import kotlinx.coroutines.*

class FloatingOverlayService : Service() {
    companion object {
        var instance: FloatingOverlayService? = null
            private set
        var changed: (() -> Unit)? = null
        private const val STOP = "com.disha.screentranslator.STOP"
        private const val SHOW = "com.disha.screentranslator.SHOW"
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var overlay: TranslationOverlay
    private var capture: ScreenCaptureController? = null
    private var task: Job? = null
    private var stopped = false
    private var hidden = false
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onCreate() { super.onCreate(); overlay = TranslationOverlay(this) }
    @Suppress("DEPRECATION")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            when {
                intent == null || intent.action == STOP -> shutdown()
                instance != null -> restore()
                intent.action == SHOW || !Settings.canDrawOverlays(this) -> shutdown()
                else -> {
                    val consent = checkNotNull(intent.getParcelableExtra<Intent>("consent"))
                    val nm = getSystemService(NotificationManager::class.java)
                    nm.createNotificationChannel(NotificationChannel("disha", "Disha", NotificationManager.IMPORTANCE_LOW))
                    fun command(action: String) = PendingIntent.getService(this, 1,
                        Intent(this, FloatingOverlayService::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE)
                    val notification = Notification.Builder(this, "disha")
                        .setSmallIcon(R.drawable.ic_disha)
                        .setContentTitle(getString(R.string.app_name))
                        .setContentText(tr("Ready · capture on tap only", "جاهز · الالتقاط عند الضغط فقط"))
                        .setContentIntent(PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
                        .setOngoing(true)
                        .addAction(Notification.Action.Builder(null, tr("Show", "إظهار"), command(SHOW)).build())
                        .addAction(Notification.Action.Builder(null, tr("Stop", "إيقاف"), command(STOP)).build())
                        .build()
                    startForeground(12, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
                    val projection = checkNotNull(getSystemService(MediaProjectionManager::class.java)
                        .getMediaProjection(Activity.RESULT_OK, consent))
                    capture = ScreenCaptureController(this, projection) { shutdown() }
                    instance = this
                    changed?.invoke()
                    restore()
                }
            }
        } catch (_: Exception) {
            toast(tr("Restart and grant capture permission", "أعد التشغيل وامنح إذن الالتقاط"))
            shutdown()
        }
        return START_NOT_STICKY
    }
    fun restore() {
        if (stopped || task?.isActive == true) return
        hidden = false
        safe { overlay.bubble({ launchMode(number("mode")) }, ::tools) }
    }
    private fun safe(block: () -> Unit) {
        if (stopped) return
        try {
            check(Settings.canDrawOverlays(this))
            block()
        } catch (_: Exception) { shutdown() }
    }
    private fun tools() = safe {
        overlay.panel(tr("Tools", "الأدوات"), ::restore) {
            action(tr("Full screen", "كامل الشاشة")) { launchMode(0) }
            action(tr("Select region", "تحديد منطقة")) { launchMode(1) }
            action(tr("Paste text", "لصق نص")) { launchMode(2) }
            action(tr("Shrink / expand", "تصغير أو تكبير")) { save("mini", 1 - number("mini")); restore() }
            action(tr("Hide until restored", "إخفاء حتى الاستعادة")) { hidden = true; overlay.clear() }
            action(tr("Settings", "الإعدادات")) {
                restore()
                startActivity(Intent(this@FloatingOverlayService, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            action(tr("Emergency stop", "إيقاف طارئ")) { shutdown() }.setTextColor(alert)
        }
    }
    private fun launchMode(mode: Int) = safe {
        if (mode != 2 && ScreenActivity.visible > 0) {
            toast(tr("Open the source app first", "افتح التطبيق المراد ترجمته أولًا"))
            restore()
        } else when (mode) {
            1 -> overlay.select { rect -> if (rect == null) restore() else translate(rect) }
            2 -> {
                restore()
                startActivity(Intent(this, TextActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            else -> translate(null)
        }
    }
    private fun translate(area: android.graphics.Rect?) {
        if (task?.isActive == true || stopped) return
        overlay.clear()
        val bounds = screen()
        task = scope.launch(start = CoroutineStart.LAZY) {
            var shown = false
            try {
                TranslationEngine.exclusive {
                    val inputs = checkNotNull(capture).capture(area, bounds)
                    if (inputs.isEmpty()) {
                        toast(tr("No readable Latin text or capture protected", "لا يوجد نص لاتيني مقروء أو الشاشة محمية"))
                    } else {
                        val items = TranslationEngine.translate(applicationContext, inputs) {
                            toast(explain(it) + tr(" · Trying local", " · محاولة محلية"))
                        }
                        ensureActive()
                        check(screen() == bounds)
                        overlay.results(items, ::restore)
                        shown = true
                    }
                }
            } catch (_: TimeoutCancellationException) {
                toast(tr("Capture timed out", "انتهت مهلة الالتقاط"))
            } catch (e: CancellationException) { throw e }
            catch (e: Missing) {
                safe {
                    overlay.panel(tr("Offline", "محلي"), ::restore) {
                        label(explain(e))
                        action(tr("Get packs", "تنزيل الحزم"), true) { restore(); settings("packs", e.tags) }
                    }
                }
                shown = true
            } catch (e: Exception) { toast(explain(e)) }
            finally {
                task = null
                if (!shown && !stopped) restore()
            }
        }
        task?.start()
    }
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        task?.cancel()
        if (!hidden && capture != null) restore()
    }
    fun shutdown() {
        if (stopped) return
        stopped = true
        scope.cancel()
        TranslationEngine.cancel()
        overlay.clear()
        capture?.close()
        capture = null
        TranslationEngine.cache.clear()
        instance = null
        changed?.invoke()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
    override fun onDestroy() { shutdown(); super.onDestroy() }
}
