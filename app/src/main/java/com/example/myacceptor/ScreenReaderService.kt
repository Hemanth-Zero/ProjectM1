package com.example.myacceptor

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.app.NotificationCompat
import java.util.Locale

class ScreenReaderService : AccessibilityService() {

    private var lastHandledTime = 0L
    private var lastAcceptedTime = 0L
    private var lastLoggedSkipTime = 0L
    private var lastFailedTime = 0L

    private val EVENT_COOLDOWN = 150L
    private val ACCEPT_COOLDOWN = 2500L
    private val FAILURE_COOLDOWN = 1000L
    private val SKIP_LOG_COOLDOWN = 3000L

    private val ACTIVE_SCAN_INTERVAL = 120L // Fast autonomous scanning interval when target app is active
    private val IDLE_SCAN_INTERVAL = 800L   // Battery-saving interval when target app is not in foreground

    private var textToSpeech: TextToSpeech? = null
    private var isTtsReady = false

    private val scanHandler = Handler(Looper.getMainLooper())
    private var isServiceRunning = false

    private var wakeLock: PowerManager.WakeLock? = null

    companion object {
        private const val TAG = "ScreenReaderService"
        private const val NOTIFICATION_CHANNEL_ID = "myacceptor_service_channel"
        private const val NOTIFICATION_ID = 1001

        /**
         * Checks whether ScreenReaderService is enabled in Android's Accessibility Settings.
         */
        fun isServiceEnabled(context: Context): Boolean {
            val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager ?: return false
            val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK) ?: return false
            val targetClass = ScreenReaderService::class.java.name
            val targetPackage = context.packageName

            return enabledServices.any {
                val serviceInfo = it.resolveInfo.serviceInfo
                serviceInfo.packageName == targetPackage &&
                        (serviceInfo.name == targetClass || serviceInfo.name == ScreenReaderService::class.java.simpleName)
            }
        }
    }

    private val scanRunnable = object : Runnable {
        override fun run() {
            if (!isServiceRunning) return

            val isAppOn = AppSelectionManager.getAppOn(this@ScreenReaderService)
            if (isAppOn) {
                acquireWakeLockIfNeeded()
                try {
                    processScreen(fromPolling = true)
                } catch (e: Exception) {
                    Log.e(TAG, "Error in autonomous screen scan loop", e)
                }
            } else {
                releaseWakeLockIfNeeded()
            }

            val isTargetActive = isTargetAppVisible()
            val nextInterval = if (isAppOn && isTargetActive) ACTIVE_SCAN_INTERVAL else IDLE_SCAN_INTERVAL
            scanHandler.postDelayed(this, nextInterval)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        isServiceRunning = true

        // Configure dynamic service parameters to capture ALL windows, popups, and raw views
        try {
            val info = serviceInfo ?: AccessibilityServiceInfo()
            info.eventTypes = AccessibilityEvent.TYPES_ALL_MASK
            info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            info.flags = info.flags or
                    AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                    AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                    AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
            info.notificationTimeout = 20L
            serviceInfo = info
        } catch (e: Exception) {
            Log.e(TAG, "Failed to apply dynamic accessibility service flags", e)
        }

        setupNotification()
        startAutonomousScanning()

        AppLogger.log(this, "Autonomous Accessibility Service connected and ready", "Service")

        textToSpeech = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val result = textToSpeech?.setLanguage(Locale.getDefault())
                isTtsReady = (result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED)
                Log.d(TAG, "TTS initialized successfully (ready: $isTtsReady)")
            } else {
                Log.e(TAG, "TTS initialization failed")
            }
        }
    }

    private fun setupNotification() {
        try {
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && notificationManager != null) {
                val channel = NotificationChannel(
                    NOTIFICATION_CHANNEL_ID,
                    "MyAcceptor Auto-Accept Monitor",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Monitors driver applications for incoming bookings"
                    setShowBadge(false)
                }
                notificationManager.createNotificationChannel(channel)
            }

            val notification: Notification = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
                .setContentTitle("MyAcceptor Active")
                .setContentText("Autonomous booking monitor is running")
                .setSmallIcon(R.mipmap.ic_launcher)
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()

            notificationManager?.notify(NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to display persistent notification", e)
        }
    }

    private fun startAutonomousScanning() {
        scanHandler.removeCallbacks(scanRunnable)
        scanHandler.post(scanRunnable)
    }

    private fun acquireWakeLockIfNeeded() {
        try {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MyAcceptor:ScreenScannerWakeLock")
            }
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire(15 * 60 * 1000L) // 15 mins timeout safeguard
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not acquire partial wakelock", e)
        }
    }

    private fun releaseWakeLockIfNeeded() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
        }
    }

    private fun speak(text: String) {
        if (isTtsReady) {
            textToSpeech?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "acceptor_tts")
        }
    }

    /**
     * Checks if any whitelisted driver application is currently visible on screen.
     */
    private fun isTargetAppVisible(): Boolean {
        val selectedApps = AppSelectionManager.getSelectedApps(this)
        if (selectedApps.isEmpty()) return false

        // Check active window
        val activePkg = rootInActiveWindow?.packageName?.toString()
        if (activePkg != null && activePkg in selectedApps) {
            return true
        }

        // Check all interactive windows
        val allWindows = try { windows } catch (_: Exception) { null }
        if (allWindows != null) {
            for (w in allWindows) {
                val root = w.root ?: continue
                val pkg = root.packageName?.toString()
                if (pkg != null && pkg in selectedApps) {
                    return true
                }
            }
        }

        return false
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        // 1. Verify master automation switch is ON
        if (!AppSelectionManager.getAppOn(this)) {
            return
        }

        val selectedApps = AppSelectionManager.getSelectedApps(this)
        if (selectedApps.isEmpty()) return

        // Check event package or notification
        val eventPackage = event.packageName?.toString()

        // Handle incoming ride notification from whitelisted apps to trigger instant screen sweep
        if (event.eventType == AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED) {
            if (eventPackage != null && eventPackage in selectedApps) {
                processScreen(fromPolling = false)
                return
            }
        }

        // For window and content events, check if the event comes from a target app or one is visible
        if (eventPackage in selectedApps || isTargetAppVisible()) {
            processScreen(fromPolling = false)
        }
    }

    /**
     * Inspects ALL interactive windows and the active window simultaneously.
     * Guarantees popups, bottom sheets, alert dialogs, and overlays are captured
     * without needing the user to touch the screen first!
     */
    private fun processScreen(fromPolling: Boolean = false) {
        if (!AppSelectionManager.getAppOn(this)) return

        val selectedApps = AppSelectionManager.getSelectedApps(this)
        if (selectedApps.isEmpty()) return

        val currentTime = System.currentTimeMillis()

        // Debounce: Skip if we recently accepted an order (prevents duplicate clicks / earnings)
        if (currentTime - lastAcceptedTime < ACCEPT_COOLDOWN) {
            return
        }

        // Back off briefly after a failed attempt (avoids retry/log spam every scan tick)
        if (currentTime - lastFailedTime < FAILURE_COOLDOWN) {
            return
        }

        // Rate-limit event-driven executions (autonomous polling maintains its own clock)
        if (!fromPolling && (currentTime - lastHandledTime < EVENT_COOLDOWN)) {
            return
        }
        lastHandledTime = currentTime

        // Gather candidate root nodes ONLY from windows owned by whitelisted apps
        // (including their popups / bottom sheets / overlays, which carry the app's package).
        // Never scan other apps or system windows: a keyword like "Book" or "Confirm"
        // would otherwise get clicked in WhatsApp, a payment app, a system dialog, etc.
        val candidateRoots = mutableListOf<AccessibilityNodeInfo>()
        val seenRoots = mutableSetOf<AccessibilityNodeInfo>()

        fun addIfWhitelisted(root: AccessibilityNodeInfo?) {
            if (root == null) return
            val pkg = root.packageName?.toString() ?: return
            if (pkg == packageName || pkg !in selectedApps) return
            if (seenRoots.add(root)) candidateRoots.add(root)
        }

        addIfWhitelisted(rootInActiveWindow)

        val allWindows = try { windows } catch (_: Exception) { null }
        allWindows?.forEach { window -> addIfWhitelisted(window.root) }

        if (candidateRoots.isEmpty()) return

        val keywords = AppSelectionManager.getButtonKeywords(this)
        val isMoneyFilterOn = AppSelectionManager.getMoneyOn(this)
        val minAmount = AppSelectionManager.getSelectAmount(this)

        val scanResult = AutoClickHelper.scanCandidateRoots(candidateRoots, keywords, isMoneyFilterOn)
        val targetNode = scanResult.targetNode ?: return // Target button not on screen, exit quietly

        val screenAmount = scanResult.amount

        // Evaluate Fare Filter (if enabled)
        if (isMoneyFilterOn && minAmount > 0f) {
            if (screenAmount == null) {
                // Button matched, but fare not detected. Since driver set a minimum fare limit, skip.
                if (currentTime - lastLoggedSkipTime > SKIP_LOG_COOLDOWN) {
                    AppLogger.log(
                        this,
                        "Button '${scanResult.matchedKeyword}' detected, but fare amount not visible. Skipping (Limit: ₹${minAmount.toInt()})",
                        "Filter"
                    )
                    lastLoggedSkipTime = currentTime
                }
                return
            } else if (screenAmount < minAmount) {
                // Detected fare is less than configured minimum limit
                if (currentTime - lastLoggedSkipTime > SKIP_LOG_COOLDOWN) {
                    AppLogger.log(
                        this,
                        "Skipped order: Fare ₹${screenAmount.toInt()} is below minimum limit ₹${minAmount.toInt()}",
                        "Filter"
                    )
                    lastLoggedSkipTime = currentTime
                }
                return
            }
        }

        // Execute Simulated Touch and Accessibility Click!
        val actionSuccess = AutoClickHelper.executeAction(
            this,
            targetNode,
            scanResult.targetBounds,
            scanResult.isSwipe
        )

        if (actionSuccess) {
            lastAcceptedTime = System.currentTimeMillis()
            val fare = screenAmount ?: 0f
            val currentTotal = AppSelectionManager.getEarnAmount(this)
            val newTotal = currentTotal + fare
            AppSelectionManager.saveEarnAmount(this, newTotal)

            val fareText = if (fare > 0f) "Fare: ₹${fare.toInt()}" else "Fare: N/A"
            val actionType = if (scanResult.isSwipe) "Auto-Swiped" else "Auto-Accepted"

            AppLogger.log(
                this,
                "$actionType '${scanResult.matchedKeyword}'! $fareText | Total Earned: ₹${newTotal.toInt()}",
                "Accepted"
            )

            // Voice announcement for driver safety
            if (fare > 0f) {
                speak("Booking accepted for ${fare.toInt()} rupees")
            } else {
                speak("Booking accepted")
            }
        } else {
            lastFailedTime = System.currentTimeMillis()
            AppLogger.log(
                this,
                "Failed to trigger target button '${scanResult.matchedKeyword}'",
                "Error"
            )
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isServiceRunning = false
        scanHandler.removeCallbacksAndMessages(null)
        releaseWakeLockIfNeeded()

        try {
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            notificationManager?.cancel(NOTIFICATION_ID)
        } catch (_: Exception) {
        }

        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
        isTtsReady = false

        AppLogger.log(this, "Accessibility Service stopped", "Service")
    }

    override fun onInterrupt() {
        Log.w(TAG, "Accessibility Service interrupted")
    }
}
