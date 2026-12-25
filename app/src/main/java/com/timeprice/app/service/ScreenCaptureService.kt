package com.timeprice.app.service

import android.app.Notification
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.BroadcastReceiver
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Point
import android.graphics.RectF
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import androidx.core.content.ContextCompat
import com.timeprice.app.MainActivity
import com.timeprice.app.R
import com.timeprice.app.TimePriceApplication
import com.timeprice.app.data.AppRepository
import com.timeprice.app.domain.calculator.WorkTimeCalculator
import com.timeprice.app.domain.history.HistoryWriteGate
import com.timeprice.app.domain.history.HistoryWriteAction
import com.timeprice.app.domain.model.DisplayMode
import com.timeprice.app.domain.model.HistoryRecord
import com.timeprice.app.domain.model.RecognitionStatus
import com.timeprice.app.domain.model.RecognitionUiState
import com.timeprice.app.domain.overlay.CaptureCoordinateMapper
import com.timeprice.app.domain.overlay.ConfirmedPriceView
import com.timeprice.app.domain.overlay.CompactWorkTimeFormatter
import com.timeprice.app.domain.overlay.LivePricePolicy
import com.timeprice.app.domain.overlay.LiveDisplayDecision
import com.timeprice.app.domain.overlay.LiveDisplayTransition
import com.timeprice.app.domain.overlay.PriceVisualStyle
import com.timeprice.app.domain.overlay.InlineRowSpace
import com.timeprice.app.domain.overlay.InlineCoverBlockerPolicy
import com.timeprice.app.domain.parser.Bounds
import com.timeprice.app.domain.parser.AmountBoundsResolver
import com.timeprice.app.domain.parser.AmbiguityObservation
import com.timeprice.app.domain.parser.AmbiguousPriceConfirmationTracker
import com.timeprice.app.domain.parser.PriceDebouncer
import com.timeprice.app.domain.parser.PriceOutcome
import com.timeprice.app.domain.parser.PriceOutcomeType
import com.timeprice.app.domain.parser.PriceParser
import com.timeprice.app.domain.parser.SemanticPrice
import com.timeprice.app.domain.parser.PriceSemanticClassifier
import com.timeprice.app.domain.parser.VerifiedPriceCache
import com.timeprice.app.domain.parser.TrustedPriceEvaluator
import com.timeprice.app.domain.parser.VerifiedPriceProbe
import com.timeprice.app.domain.parser.CacheGate
import com.timeprice.app.domain.parser.FastCacheState
import com.timeprice.app.domain.parser.TrustedCachePolicy
import com.timeprice.app.domain.parser.FrameContextSignature
import com.timeprice.app.domain.parser.RecognitionCounters
import com.timeprice.app.domain.recognition.LiveRecognitionState
import com.timeprice.app.domain.recognition.StatusPresentation
import com.timeprice.app.recognition.RegionFingerprint
import com.timeprice.app.recognition.PriceRegionProbe
import com.timeprice.app.domain.recognition.AdaptiveSamplingPolicy
import com.timeprice.app.domain.recognition.SamplingContext
import com.timeprice.app.recognition.ScreenChangeDetails
import com.timeprice.app.domain.recognition.StatusPresentationPolicy
import com.timeprice.app.domain.recognition.StablePageRetryPolicy
import com.timeprice.app.recognition.LumaChangeDetector
import com.timeprice.app.recognition.DeviceLockState
import com.timeprice.app.recognition.LockStateTracker
import com.timeprice.app.recognition.OcrEngine
import com.timeprice.app.recognition.OcrLine
import com.timeprice.app.recognition.OwnAppVisibility
import com.timeprice.app.recognition.ProtectedFrameDetector
import com.timeprice.app.recognition.PriceAccessibilityReader
import com.timeprice.app.recognition.PriceVisualStyleExtractor
import com.timeprice.app.recognition.PriceVisualSample
import com.timeprice.app.recognition.ScreenChange
import com.timeprice.app.recognition.SourceAppResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.min

class ScreenCaptureService : Service(), OverlayController.Listener, StatusBallController.Listener {
    private lateinit var repository: AppRepository
    private lateinit var frameThread: HandlerThread
    private lateinit var frameHandler: Handler
    private lateinit var ocrEngine: OcrEngine
    private val fullFrameLines = java.util.concurrent.atomic.AtomicReference<List<OcrLine>>(emptyList())
    private lateinit var overlay: OverlayController
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val processing = AtomicBoolean(false)
    private val detector = LumaChangeDetector()
    private val quickChangeDetector = LumaChangeDetector()
    private val debouncer = PriceDebouncer()
    private val ambiguousConfirmation = AmbiguousPriceConfirmationTracker()
    private val stablePageRetry = StablePageRetryPolicy(NO_PRICE_RETRY_MS)
    private val protectedFrameDetector = ProtectedFrameDetector()
    private val historyWriteGate = HistoryWriteGate()
    private var activeHistoryRowId: Long? = null
    private val parser = PriceParser
    private val verifiedCache = VerifiedPriceCache(ttlMs = VERIFIED_CACHE_TTL_MS)
    @Volatile private var lastKnownSemantic: SemanticPrice? = null
    @Volatile private var lastPresentedStatus: StatusPresentation? = null
    private lateinit var priceEvaluator: TrustedPriceEvaluator
    private lateinit var statusBall: StatusBallController
    @Volatile private var cacheState = FastCacheState.empty
    @Volatile private var lastAccessibilityLine: Bounds? = null
    @Volatile private var opaqueCoverLastFrame = false
    @Volatile private var currentVisualStyle: PriceVisualStyle? = null
    @Volatile private var currentRowSpace: InlineRowSpace? = null
    @Volatile private var styledPrice: Double? = null
    @Volatile private var styledAnchor: Bounds? = null
    @Volatile private var frameSignature: String = ""
    @Volatile private var counters = RecognitionCounters()
    @Volatile private var lastProbeAtMs = 0L
    @Volatile private var lastSamplingChange = false
    @Volatile private var verifiedAmountAnchor: Bounds? = null

    private var notificationManager: NotificationManager? = null
    private var foregroundStarted = false
    private var terminating = false
    private var capturePaused = false
    @Volatile private var overlayHidden = false
    @Volatile private var ownForegroundBlocked = false
    @Volatile private var lastGuardCheckAt = 0L
    @Volatile private var deviceLockedBlocked = false
    @Volatile private var lastSystemLockProbeAt = 0L
    private var lockPreviousStatus: RecognitionStatus? = null
    private var lockPreviousMessage: String? = null
    private var overlayWasVisibleBeforeLock = false
    private lateinit var lockStateTracker: LockStateTracker
    @Volatile private var captureGeneration = 0
    @Volatile private var awaitingConfirmation = true
    @Volatile private var pageRevision = 0L
    @Volatile private var lastPrice: Double? = null
    @Volatile private var confirmedView: ConfirmedPriceView? = null
    @Volatile private var displayAnchor: Bounds? = null
    @Volatile private var lastFrameWidth = 0
    @Volatile private var lastFrameHeight = 0
    @Volatile private var anchorMissingSince = 0L
    @Volatile private var lastCaptureAt = 0L
    @Volatile private var lastQuickProbeAt = 0L
    @Volatile private var nextAllowedAt = 0L
    @Volatile private var failureStreak = 0

    private var mediaProjection: MediaProjection? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null

    private val lockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (!::lockStateTracker.isInitialized) return
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> lockStateTracker.onScreenOff()
                Intent.ACTION_SCREEN_ON -> {
                    lockStateTracker.onScreenOn()
                    lockStateTracker.updateFromSystem(queryDeviceLockState())
                }
                Intent.ACTION_USER_PRESENT -> lockStateTracker.onUserPresent()
            }
            serviceScope.launch { reconcileDeviceLockState() }
        }
    }

    override fun onCreate() {
        super.onCreate()
        repository = (application as TimePriceApplication).repository
        lockStateTracker = LockStateTracker(queryDeviceLockState())
        ContextCompat.registerReceiver(
            this,
            lockReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        frameThread = HandlerThread("TimePriceFrames").also { it.start() }
        frameHandler = Handler(frameThread.looper)
        ocrEngine = OcrEngine()
        notificationManager = getSystemService(NotificationManager::class.java)
        createNotificationChannel()
        val prefs = repository.preferences.value
        overlay = OverlayController(this, prefs.overlayX, prefs.overlayY, this)
        overlay.updateAppearance(prefs.overlayOpacity, prefs.displayMode)
        overlay.setCoverMode(prefs.preferInPlaceOverlay && PriceAccessibilityReader.snapshot()?.blocks?.isNotEmpty() == true)
        val firstSize = screenSize()
        priceEvaluator = TrustedPriceEvaluator(verifiedCache, PriceParser, firstSize.x, firstSize.y)
        statusBall = StatusBallController(this, prefs.ballX, prefs.ballY, this)
        statusBall.updateOpacity(prefs.overlayOpacity)

        serviceScope.launch {
            repository.preferences.collectLatest { latest ->
                overlay.updateAppearance(latest.overlayOpacity, latest.displayMode)
                overlay.setCoverMode(
                    latest.preferInPlaceOverlay &&
                        PriceAccessibilityReader.snapshot()?.blocks?.isNotEmpty() == true
                )
                statusBall.updateOpacity(latest.overlayOpacity)
                refreshStatusBall()
            }
        }
        serviceScope.launch {
            repository.settings.collectLatest { settings ->
            // A rate or work-schedule change must invalidate the memory even
            // before the next frame; cached work minutes are settings-specific.
            invalidatePriceMemory(keepLatestSemantic = true)
                val price = lastPrice
                if (price != null && !capturePaused && !overlayHidden && !ownForegroundBlocked && !deviceLockedBlocked &&
                    repository.recognition.value.status == RecognitionStatus.RUNNING
                ) {
                    overlay.showPrice(price, settings, displayAnchor)
                    refreshActiveMinutes()
                }
            }
        }
        serviceScope.launch {
            OwnAppVisibility.visible.collectLatest { visible ->
                if (visible) enterOwnForegroundBlocked() else leaveOwnForegroundBlocked()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startProjection(intent)
            ACTION_PAUSE -> pauseRecognition()
            ACTION_RESUME -> resumeRecognition()
            ACTION_HIDE -> hideOverlay()
            ACTION_SHOW -> showOverlay()
            ACTION_STOP -> stopFromUser()
            else -> Unit
        }
        return START_NOT_STICKY
    }

    private fun startProjection(intent: Intent) {
        terminating = false
        ensureForeground("正在准备屏幕识别")
        if (!Settings.canDrawOverlays(this)) {
            failBeforeStart("未授予悬浮窗权限，识别没有启动")
            return
        }
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
        val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        if (resultCode != android.app.Activity.RESULT_OK || resultData == null) {
            failBeforeStart("未获得屏幕捕获授权，识别没有启动")
            return
        }

        releaseCapture(stopProjection = true)
        captureGeneration += 1
        val generation = captureGeneration
        capturePaused = false
        overlayHidden = false
        ownForegroundBlocked = false
        deviceLockedBlocked = false
        lockPreviousStatus = null
        lockPreviousMessage = null
        lastPrice = null
        confirmedView = null
        displayAnchor = null
        awaitingConfirmation = true
        pageRevision = 0L
        historyWriteGate.reset()
        activeHistoryRowId = null
        failureStreak = 0
        nextAllowedAt = 0L
        detector.reset()
        debouncer.reset()
        protectedFrameDetector.reset()
        overlay.showSearching()
        resetRecognitionMemory()
        applyStatus(StatusPresentationPolicy.searching(false, false, false))
        if (!overlay.attach()) {
            failBeforeStart("无法显示悬浮卡片，请检查悬浮窗权限")
            return
        }
        val prefs = repository.preferences.value
        overlay.updateAppearance(prefs.overlayOpacity, prefs.displayMode)
        repository.updatePreferences {
            it.copy(autoRecognition = true, notificationAsked = true)
        }
        repository.setRecognition(
            RecognitionUiState(
                status = RecognitionStatus.RUNNING,
                message = "正在识别价格，请停留在商品详情页",
                overlayAttached = true,
                foregroundAlive = true
            )
        )
        updateNotification()

        try {
            val manager = getSystemService(MediaProjectionManager::class.java)
            val projection = manager.getMediaProjection(resultCode, resultData)
            if (projection == null) {
                failRunningSession("屏幕捕获授权无效，请重新授权")
                return
            }
            val size = screenSize()
            val density = resources.displayMetrics.densityDpi
            val reader = ImageReader.newInstance(size.x, size.y, android.graphics.PixelFormat.RGBA_8888, 2)
            val callback = object : MediaProjection.Callback() {
                override fun onStop() {
                    serviceScope.launch {
                        if (mediaProjection === projection) {
                            handleSystemProjectionStop()
                        }
                    }
                }
            }
            projection.registerCallback(callback, frameHandler)
            mediaProjection = projection
            projectionCallback = callback
            imageReader = reader
            reader.setOnImageAvailableListener({ imageProvider ->
                onFrameAvailable(imageProvider, generation)
            }, frameHandler)
            virtualDisplay = projection.createVirtualDisplay(
                "TimePriceCapture",
                size.x,
                size.y,
                density,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                frameHandler
            )
            lastCaptureAt = SystemClock.elapsedRealtime()
            repository.updateRecognition {
                it.copy(
                    status = RecognitionStatus.RUNNING,
                    message = "正在识别价格，请停留在商品详情页",
                    activePrice = null,
                    activeProduct = null,
                    activeWorkMinutes = null,
                    overlayHidden = false,
                    overlayAttached = true,
                    foregroundAlive = true
                )
            }
            val observedLock = queryDeviceLockState()
            lockStateTracker.updateFromSystem(observedLock)
            if (observedLock.blocksRecognition) {
                enterDeviceLockedState()
            } else if (OwnAppVisibility.isVisible() || SourceAppResolver.isOwnPackageForeground(this)) {
                enterOwnForegroundBlocked(force = true)
            } else {
                updateNotification()
            }
        } catch (error: SecurityException) {
            Log.w(TAG, "MediaProjection was refused by the platform", error)
            failRunningSession("系统拒绝了屏幕捕获，请重新开启并授权")
        } catch (error: IllegalStateException) {
            Log.w(TAG, "Unable to start screen capture", error)
            failRunningSession("屏幕捕获启动失败，请稍后重试")
        } catch (error: RuntimeException) {
            Log.w(TAG, "Unable to start screen capture", error)
            failRunningSession("屏幕捕获启动失败，请稍后重试")
        }
    }

    private fun onFrameAvailable(provider: ImageReader, generation: Int) {
        if (generation != captureGeneration) {
            runCatching { provider.acquireLatestImage()?.close() }
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (deviceLockedBlocked) {
            if (now - lastSystemLockProbeAt >= LOCK_PROBE_MS) {
                lastSystemLockProbeAt = now
                val observed = queryDeviceLockState()
                lockStateTracker.updateFromSystem(observed)
                if (!observed.blocksRecognition) {
                    serviceScope.launch { leaveDeviceLockedState() }
                }
            }
            runCatching { provider.acquireLatestImage()?.close() }
            return
        }
        if (now - lastSystemLockProbeAt >= LOCK_PROBE_MS) {
            lastSystemLockProbeAt = now
            val observed = queryDeviceLockState()
            lockStateTracker.updateFromSystem(observed)
            if (observed.blocksRecognition) {
                serviceScope.launch { enterDeviceLockedState() }
                runCatching { provider.acquireLatestImage()?.close() }
                return
            }
        }
        if (capturePaused || overlayHidden) {
            runCatching { provider.acquireLatestImage()?.close() }
            return
        }
        if (OwnAppVisibility.isVisible()) {
            if (!ownForegroundBlocked) {
                serviceScope.launch { enterOwnForegroundBlocked() }
            }
            runCatching { provider.acquireLatestImage()?.close() }
            return
        }
        if (ownForegroundBlocked) {
            if (now - lastGuardCheckAt >= GUARD_RECHECK_MS) {
                lastGuardCheckAt = now
                serviceScope.launch {
                    val stillOwn = OwnAppVisibility.isVisible() ||
                        withContext(Dispatchers.IO) { SourceAppResolver.isOwnPackageForeground(this@ScreenCaptureService) }
                    if (!stillOwn) leaveOwnForegroundBlocked()
                }
            }
            runCatching { provider.acquireLatestImage()?.close() }
            return
        }
        val interval = AdaptiveSamplingPolicy.intervalMs(
            SamplingContext(
                baseIntervalMs = repository.preferences.value.recognitionIntervalMs.toLong(),
                screenChanged = lastSamplingChange,
                cacheHit = cacheState.hitsSinceFullCheck > 0,
                hasCandidate = lastKnownSemantic != null,
                awaitingConfirmation = awaitingConfirmation,
                failureStreak = failureStreak,
                cachedHitsSinceFullCheck = cacheState.hitsSinceFullCheck
            )
        )
        val waitingForRetry = now < nextAllowedAt
        val quickProbeDue = waitingForRetry && now - lastQuickProbeAt >= QUICK_CHANGE_PROBE_MS
        if (now - lastCaptureAt < interval || (waitingForRetry && !quickProbeDue)) {
            runCatching { provider.acquireLatestImage()?.close() }
            return
        }
        if (!processing.compareAndSet(false, true)) {
            runCatching { provider.acquireLatestImage()?.close() }
            return
        }
        val image = runCatching { provider.acquireLatestImage() }.getOrNull()
        if (image == null) {
            processing.set(false)
            return
        }
        val quickSamples = runCatching { sampleImageForChange(image) }.getOrNull()
        if (waitingForRetry) {
            lastQuickProbeAt = now
            val changed = quickSamples != null &&
                quickChangeDetector.observeDetailed(quickSamples).change == ScreenChange.CHANGED
            if (!changed) {
                runCatching { image.close() }
                processing.set(false)
                return
            }
            // A real scroll/page change bypasses the no-price backoff immediately
            // and begins a fresh bounded recovery burst.
            nextAllowedAt = 0L
            stablePageRetry.onSignificantChange(now)
            lastSamplingChange = true
        } else if (quickSamples != null) {
            quickChangeDetector.observe(quickSamples)
            lastQuickProbeAt = now
        }
        val bitmap = try {
            copyImage(image)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Unable to copy captured frame", error)
            null
        } finally {
            runCatching { image.close() }
        }
        if (bitmap == null) {
            processing.set(false)
            return
        }
        lastCaptureAt = now
        val maskedBounds = overlay.boundsOnScreen()
        val maskedStatusBounds = statusBall.bounds()
        serviceScope.launch(Dispatchers.Default) {
            try {
                processFrame(bitmap, generation, maskedBounds, maskedStatusBounds)
            } finally {
                if (!bitmap.isRecycled) bitmap.recycle()
                processing.set(false)
            }
        }
    }

    private fun copyImage(image: Image): Bitmap? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        if (pixelStride <= 0 || rowStride <= 0) return null
        val paddedWidth = rowStride / pixelStride
        val padded = Bitmap.createBitmap(paddedWidth, image.height, Bitmap.Config.ARGB_8888)
        buffer.rewind()
        padded.copyPixelsFromBuffer(buffer)
        val cropped = if (paddedWidth == image.width) padded
        else Bitmap.createBitmap(padded, 0, 0, image.width, image.height).also { padded.recycle() }
        // Keep the original resolution for high-quality retries and small price
        // regions. Only the OCR working copy is bounded; returned coordinates
        // are mapped back into this bitmap's coordinate space.
        return cropped
    }

    /** Sparse luma read directly from the projection Image; avoids bitmap copies during backoff. */
    private fun sampleImageForChange(image: Image): IntArray? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val width = image.width
        val height = image.height
        if (pixelStride <= 0 || rowStride <= 0 || width <= 0 || height <= 0) return null
        val limit = buffer.limit()
        val result = IntArray(LumaChangeDetector.WIDTH * LumaChangeDetector.HEIGHT)
        for (gy in 0 until LumaChangeDetector.HEIGHT) {
            val py = ((gy + 0.5f) * height / LumaChangeDetector.HEIGHT).toInt().coerceIn(0, height - 1)
            for (gx in 0 until LumaChangeDetector.WIDTH) {
                val px = ((gx + 0.5f) * width / LumaChangeDetector.WIDTH).toInt().coerceIn(0, width - 1)
                val offset = py * rowStride + px * pixelStride
                if (offset < 0 || offset + 2 >= limit) return null
                val r = buffer.get(offset).toInt() and 0xFF
                val g = buffer.get(offset + 1).toInt() and 0xFF
                val b = buffer.get(offset + 2).toInt() and 0xFF
                result[gy * LumaChangeDetector.WIDTH + gx] = (r * 77 + g * 150 + b * 29) ushr 8
            }
        }
        return result
    }

    private suspend fun processFrame(
        bitmap: Bitmap,
        generation: Int,
        overlayBounds: Bounds?,
        statusBounds: Bounds?
    ) {
        try {
            if (generation != captureGeneration || capturePaused || overlayHidden || ownForegroundBlocked || deviceLockedBlocked) return
            if (OwnAppVisibility.isVisible() || SourceAppResolver.isOwnPackageForeground(this)) {
                withContext(Dispatchers.Main.immediate) { enterOwnForegroundBlocked() }
                return
            }
            if (overlay.isOpaqueCoverAllocated() && overlay.isDetailsExpanded) {
                // Keep the opaque cover session allocated while the user reads
                // details. A stale reader snapshot must not downgrade it and
                // make the collapsed state flash a side label beside the price.
                return
            }
            if (!sameRecognitionContext()) {
                withContext(Dispatchers.Main.immediate) { invalidatePriceMemory(keepLatestSemantic = false) }
            }
            // Exclude our own card before judging whether the authorized frame
            // carries any usable information (protected windows may render black).
            maskOverlay(bitmap, overlayBounds, statusBounds)
            val samples = LumaChangeDetector.sample(bitmap)
            val observedGrid = samples
            frameSignature = FrameContextSignature.fromLuma(observedGrid)
            val protection = protectedFrameDetector.observe(samples)
            if (protection.shouldStop) {
                withContext(Dispatchers.Main.immediate) { handleProtectedContentDetected(generation) }
                return
            }
            if (protection.suspicious) {
                withContext(Dispatchers.Main.immediate) { handleSuspiciousBlackFrame(generation) }
                return
            }
            // Only after safety checks: optional exposed price text keeps an
            // opaque cover current when the original digits are hidden from OCR.
            val accessible = PriceAccessibilityReader.snapshot()
            val hasExposedPrice = accessible != null && accessible.blocks.isNotEmpty()
            val preferInPlace = repository.preferences.value.preferInPlaceOverlay
            // A detail card can temporarily hide the target app from the
            // accessibility root until shortly after collapse. Keep an already
            // allocated opaque session while the reader is connected but its
            // snapshot is merely stale; an empty fresh tree or revoked service
            // still downgrades immediately.
            val keepAllocatedCover = overlay.isOpaqueCoverAllocated() &&
                accessible == null && PriceAccessibilityReader.isConnected()
            withContext(Dispatchers.Main.immediate) {
                overlay.setCoverMode(preferInPlace && (hasExposedPrice || keepAllocatedCover))
            }
            if (accessible != null && !hasExposedPrice) {
                // Accessibility is enabled but this app exposes no usable price
                // text (for example an image-only page). Use non-destructive
                // OCR side labels instead of an opaque cover that cannot update.
                overlay.setCoverMode(false)
            }
            val coverActive = overlay.isOpaqueCoverActive()
            val coverJustWithdrawn = opaqueCoverLastFrame && !coverActive
            opaqueCoverLastFrame = coverActive
            if (coverJustWithdrawn) {
                // Price-reader access was revoked or the preference changed.
                // The foreign cover is gone, so the next raw frame must be
                // re-read instead of reusing an anchor measured under it.
                invalidatePriceMemory(keepLatestSemantic = false)
                awaitingConfirmation = true
            }
            if (overlay.isOpaqueCoverActive() && accessible != null && accessible.packageName != packageName) {
                withContext(Dispatchers.Main.immediate) {
                    if (generation == captureGeneration && !capturePaused && !overlayHidden &&
                        repository.recognition.value.status == RecognitionStatus.RUNNING
                    ) {
                        lastFrameWidth = screenSize().x
                        lastFrameHeight = screenSize().y
                        val semanticOutcome = parser.parse(accessible.blocks, lastFrameWidth, lastFrameHeight)
                        // Each new processFrame reads the live exposed tree. Two
                        // successive polls agreeing on the same price confirm it;
                        // the raw event timestamp/type is not a price identity.
                        val semanticUpdate = debouncer.submit(semanticOutcome)
                        if (semanticUpdate.committed != null) {
                            awaitingConfirmation = false
                            handleCommitted(semanticOutcome, accessible.blocks, generation, fromAccessibility = true)
                            if (semanticOutcome.type == PriceOutcomeType.PRICE) {
                                applyStatus(StatusPresentationPolicy.searching(true, false, false))
                            }
                        } else if (semanticUpdate.pendingConfirmation) {
                            awaitingConfirmation = true
                            if (semanticOutcome.isAmbiguous) {
                                // Once two similarly credible sale prices appear,
                                // never leave the old amount block over either
                                // candidate while waiting for the second poll.
                                if (confirmedView != null) {
                                    clearActivePrice()
                                    overlay.showUnknown()
                                    repository.updateRecognition {
                                        it.copy(
                                            message = "检测到多个售价，正在确认，暂不换算",
                                            activePrice = null,
                                            activeProduct = null,
                                            activeWorkMinutes = null,
                                            overlayAttached = false
                                        )
                                    }
                                    updateNotification()
                                }
                                applyStatus(StatusPresentationPolicy.searching(false, true, false))
                            }
                        } else if (semanticOutcome.type != PriceOutcomeType.PRICE) {
                            val previous = confirmedView
                            if (previous != null) {
                                val differentApp = accessible.packageName != lastAccessibilityPackage
                                if (!differentApp && accessibleTextStillHasPrice(previous.price, accessible.blocks)) {
                                    // Price text remains in the same app; secondary labels
                                    // or duplicate nodes may make it ambiguous temporarily.
                                    // Keep the last trustworthy time at its amount box.
                                    overlay.showPrice(previous.price, repository.settings.value, displayAnchor)
                                    applyStatus(StatusPresentationPolicy.searching(true, false, false))
                                } else if (differentApp || accessible.blocks.isEmpty() || isStrongPriceEvidence(accessible.blocks)) {
                                    clearActivePrice()
                                    invalidatePriceMemory(keepLatestSemantic = false)
                                    overlay.showSearching()
                                    applyStatus(StatusPresentationPolicy.searching(false, accessible.blocks.isNotEmpty(), false))
                                    repository.updateRecognition { it.copy(message = "页面可能已变化，正在确认当前价格", activePrice = null, activeProduct = null, activeWorkMinutes = null, overlayAttached = false) }
                                    updateNotification()
                                }
                            }
                        }
                    }
                }
                lastAccessibilityPackage = accessible.packageName
                return
            }
            if (overlay.isOpaqueCoverActive()) {
                applyStatus(StatusPresentationPolicy.accessibilityPending())
                return
            }
            val changeDetails = detector.observeDetailed(samples)
            val change = changeDetails.change
            if (change == ScreenChange.CHANGED && changeDetails.majorPageChange) {
                pageRevision += 1
            }
            val mustConfirm = awaitingConfirmation
            val wantsCacheProbe = change == ScreenChange.SAME && cacheState.accepting &&
                SystemClock.elapsedRealtime() - lastProbeAtMs >= FAST_RECHECK_MS
            if (change == ScreenChange.SAME && !mustConfirm && !wantsCacheProbe) return

            if (change == ScreenChange.CHANGED || change == ScreenChange.FIRST) {
                debouncer.reset()
                awaitingConfirmation = true
                if (change == ScreenChange.FIRST || changeDetails.majorPageChange) {
                    invalidatePriceMemory(keepLatestSemantic = false)
                }
                // Keep the last confirmed value visible while the new frame is checked.
            }

            val settingsVersion = recognitionSettingsVersion()
            val observedApp = SourceAppResolver.foregroundPackageIfAuthorized(this).orEmpty()
            val probeNow = SystemClock.elapsedRealtime()
            val fastCacheDecision = FastCachePathPolicy.decide(
                change = change,
                state = cacheState,
                hasStrongSemanticCandidate = true,
                appIdentity = observedApp,
                appIdentityKnown = observedApp.isNotBlank(),
                settingsVersion = settingsVersion,
                nowMs = probeNow,
                elapsedSinceLastProbeMs = probeNow - lastProbeAtMs,
                recheckMs = FAST_RECHECK_MS
            )
            val canTryFastPath = fastCacheDecision.mayProbeCurrentFrame
            var lines: List<OcrLine>? = null
            var reusedOutcome: PriceOutcome? = null
            var fullOutcome: PriceOutcome? = null
            var cacheEligible = true
            var restoredContext: List<OcrLine>? = null
            if (canTryFastPath && cacheState.accepting) {
                val known = lastKnownSemantic
                val anchor = verifiedAmountAnchor
                if (known != null && anchor != null && !overlayHidden && !overlay.isOpaqueCoverActive()) {
                    // Re-read the complete semantic line so a crop still carries
                    // the visible sale label and cannot turn into a bare `¥100`
                    // cache candidate. The stored amount anchor remains the
                    // cover bound; this wider probe only obtains OCR context.
                    val semanticLine = known.line.bounds
                    val probeRegion = semanticLine.takeIf {
                        it.width > 0 && it.height > 0 &&
                            it.left <= anchor.right && it.right >= anchor.left &&
                            it.top <= anchor.bottom && it.bottom >= anchor.top
                    } ?: anchor
                    val observedLines = ocrEngine.recognizeLinesInRegion(bitmap, probeRegion)
                    counters = counters.copy(ocrRuns = counters.ocrRuns + 1)
                    lastProbeAtMs = SystemClock.elapsedRealtime()
                    val stillVisible = VerifiedPriceProbe.match(known, observedLines)
                    // Any observed competing sale line, changed value or label
                    // falls through to full-frame parsing for the usual conflict
                    // and stability rules. A crop alone never proves the page
                    // still has only one sale price.
                    val cached = stillVisible?.let { visible ->
                        priceEvaluator.reuseConfirmed(visible, frameSignature, settingsVersion, lastProbeAtMs)
                    }
                    if (cached != null && cached.fromCache) {
                        // A crop confirms continuity of the verified sale line,
                        // but a different price may have appeared outside the
                        // crop. Validate the whole frozen text frame before
                        // allowing the hit. A new/competing price falls through
                        // to a fresh full OCR and normal two-sample confirmation.
                        val fullContext = if (fastCacheDecision.mayUseFrozenFullFrameContext) {
                            FastCachePathPolicy.restoreFrozenContext(
                                change = change,
                                frozenFullFrameLines = fullFrameLines.get(),
                                cachedOutcome = cached.outcome,
                                parser = parser,
                                frameWidth = bitmap.width,
                                frameHeight = bitmap.height
                            )
                        } else null
                        if (fullContext != null) {
                            restoredContext = fullContext
                            reusedOutcome = cached.outcome
                            debouncer.reset()
                            debouncer.submit(cached.outcome)
                            cacheState = cacheState.copy(
                                hitsSinceFullCheck = cacheState.hitsSinceFullCheck + 1,
                                lastVerifiedAtMs = lastProbeAtMs
                            )
                            counters = counters.copy(
                                frames = counters.frames + 1,
                                cacheHits = counters.cacheHits + 1,
                                // One small-region OCR replaced a whole-frame pass.
                                ocrRuns = max(0, counters.ocrRuns - 1)
                            )
                        } else {
                            counters = counters.copy(cacheMisses = counters.cacheMisses + 1)
                            invalidatePriceMemory(keepLatestSemantic = false)
                        }
                    }
                }
            }
            if (reusedOutcome == null) {
                if (change != ScreenChange.SAME) {
                    debouncer.reset()
                    awaitingConfirmation = true
                }
                // Full frame recognition at an adaptive working size. If a
                // dense/multi-column page yielded no price, retry once at a
                // higher resolution before asking the user to wait again.
                val baseLines = ocrEngine.recognizeLines(bitmap, MAX_OCR_EDGE)
                counters = counters.copy(ocrRuns = counters.ocrRuns + 1)
                val baseBlocks = baseLines.map { com.timeprice.app.domain.parser.OcrBlock(it.text, it.bounds) }
                val baseOutcome = parser.parse(baseBlocks, bitmap.width, bitmap.height)
                var finalOutcome = baseOutcome
                fullFrameLines.set(baseLines)
                if (baseOutcome.type == PriceOutcomeType.NO_PRICE && baseLines.isNotEmpty() &&
                    max(bitmap.width, bitmap.height) > MAX_OCR_EDGE
                ) {
                    // A blank or text-free frame is not retried. If the fast
                    // pass saw text but no reliable price, give small/dense
                    // glyphs one higher-resolution local look before settling.
                    counters = counters.copy(ocrRuns = counters.ocrRuns + 1)
                    val retryLine = baseBlocks.firstOrNull { block ->
                        STRONG_PRICE_HINT.containsMatchIn(block.text) && PRICE_NUMBER_HINT.containsMatchIn(block.text)
                    }
                    val hiLines = if (retryLine != null) {
                        ocrEngine.recognizeLinesInRegion(bitmap, retryLine.bounds)
                    } else emptyList()
                    if (hiLines.isNotEmpty() && parser.parse(
                            hiLines.map { com.timeprice.app.domain.parser.OcrBlock(it.text, it.bounds) },
                            bitmap.width, bitmap.height
                        ).type == PriceOutcomeType.PRICE
                    ) {
                        lines = hiLines
                        cacheEligible = false
                        finalOutcome = parser.parse(
                            hiLines.map { com.timeprice.app.domain.parser.OcrBlock(it.text, it.bounds) },
                            bitmap.width, bitmap.height
                        )
                    } else {
                        lines = baseLines
                    }
                } else {
                    lines = baseLines
                }
                fullOutcome = finalOutcome
            }
            val recognizedLines = lines
            val outcome = reusedOutcome ?: fullOutcome!!
            val contextLines = if (reusedOutcome != null) restoredContext.orEmpty() else recognizedLines.orEmpty()
            val blocks = contextLines.map {
                com.timeprice.app.domain.parser.OcrBlock(it.text, it.bounds)
            }
            if (generation != captureGeneration || capturePaused || overlayHidden || ownForegroundBlocked || deviceLockedBlocked) return
            lastFrameWidth = bitmap.width
            lastFrameHeight = bitmap.height
            val accessibleAmbiguity = if (accessible != null && accessible.packageName != packageName) {
                parser.parse(accessible.blocks, lastFrameWidth, lastFrameHeight).takeIf { it.isAmbiguous }
            } else null
            val ambiguityEvidence = if (outcome.isAmbiguous) outcome else accessibleAmbiguity
            val ambiguityObservation = ambiguousConfirmation.observe(ambiguityEvidence ?: outcome, SystemClock.elapsedRealtime())
            if (ambiguityObservation == AmbiguityObservation.HOLD_PRICE) {
                // A transient OCR pass dropped one competing label. Keep the
                // ambiguity visible for a bounded window and require fresh
                // two-sample confirmation before showing any single price.
                awaitingConfirmation = true
                debouncer.reset()
                failureStreak = 0
                nextAllowedAt = 0L
                stablePageRetry.clear()
                lastSamplingChange = true
                return
            }
            if (ambiguityEvidence != null) {
                withContext(Dispatchers.Main.immediate) {
                    if (generation == captureGeneration && !capturePaused && !overlayHidden &&
                        !ownForegroundBlocked && !deviceLockedBlocked &&
                        repository.recognition.value.status == RecognitionStatus.RUNNING
                    ) {
                        if (ambiguityObservation == AmbiguityObservation.CONFIRMED) {
                            awaitingConfirmation = false
                            handleCommitted(ambiguityEvidence, blocks, generation)
                        } else {
                            awaitingConfirmation = true
                            if (confirmedView != null) clearActivePrice()
                            else invalidatePriceMemory(keepLatestSemantic = false)
                            overlay.showUnknown()
                            repository.updateRecognition {
                                it.copy(
                                    message = "检测到多个售价，正在确认，暂不换算",
                                    activePrice = null,
                                    activeProduct = null,
                                    activeWorkMinutes = null,
                                    overlayAttached = false
                                )
                            }
                            applyStatus(StatusPresentationPolicy.searching(false, true, false))
                            updateNotification()
                        }
                    }
                }
                failureStreak = 0
                nextAllowedAt = 0L
                lastSamplingChange = true
                return
            }
            ambiguousConfirmation.reset()
            val update = debouncer.submit(outcome)
            when {
                update.committed != null -> {
                    awaitingConfirmation = false
                    val precise = if (outcome.type == PriceOutcomeType.PRICE) {
                        val matchedLine = recognizedLines.orEmpty().firstOrNull { it.bounds == outcome.priceBounds }
                        val fromLine = matchedLine?.let { AmountBoundsResolver.resolve(it, outcome) }
                        outcome.copy(amountBounds = fromLine ?: outcome.amountBounds)
                    } else outcome
                    if (reusedOutcome != null) {
                        // The small-region OCR already confirmed the same visible
                        // semantic line in this frame. Do not require a second
                        // whole-screen pass for the cached price.
                        counters = counters.copy(cacheHits = max(0, counters.cacheHits - 1) + 1)
                        lastSamplingChange = false
                        updateStatusQuietly(StatusPresentationPolicy.searching(true, false, true))
                    } else {
                        val now = SystemClock.elapsedRealtime()
                        val remembered = priceEvaluator.remember(precise, recognizedLines.orEmpty(), frameSignature, settingsVersion, now)
                        if (cacheEligible && remembered != null && outcome.type == PriceOutcomeType.PRICE) {
                            val anchor = precise.amountBounds ?: precise.priceBounds
                            lastKnownSemantic = remembered
                            verifiedAmountAnchor = anchor
                            cacheState = FastCacheState(0, now, now, observedApp, settingsVersion, true, pageRevision, generation)
                            lastProbeAtMs = now
                            counters = counters.copy(frames = counters.frames + 1)
                            lastSamplingChange = false
                        } else {
                            cacheState = cacheState.copy(accepting = false)
                            counters = counters.copy(frames = counters.frames + 1, cacheMisses = counters.cacheMisses + 1)
                            updateStatusQuietly(StatusPresentationPolicy.searching(false, outcome.type == PriceOutcomeType.PRICE, false))
                        }
                    }
                    withContext(Dispatchers.Main.immediate) {
                        if (cacheState.accepting) {
                            cacheState = cacheState.copy(settingsVersion = recognitionSettingsVersion())
                        }
                        val visualSample = if (precise.type == PriceOutcomeType.PRICE) {
                            val anchor = precise.amountBounds ?: precise.priceBounds
                            resolveVisualSample(
                                bitmap,
                                precise.price ?: 0.0,
                                anchor,
                                precise.rawText,
                                inlineRowBlockers(blocks, precise, anchor)
                            )
                        } else null
                        val scaledSpace = visualSample?.rowSpace?.scaled(
                            screenSize().x.toFloat() / bitmap.width.coerceAtLeast(1)
                        )
                        handleCommitted(
                            precise,
                            blocks,
                            generation,
                            fromCache = reusedOutcome != null,
                            visualStyle = visualSample?.style,
                            rowSpace = scaledSpace
                        )
                    }
                }
                update.pendingConfirmation -> {
                    awaitingConfirmation = true
                    val hasPriceEvidence = reusedOutcome != null || fullOutcome?.type == PriceOutcomeType.PRICE
                    if (reusedOutcome == null && hasPriceEvidence) {
                        // A different or unstable full-frame sample invalidates
                        // the old crop approval. It must be rebuilt from a fresh
                        // confirmed full-frame price, not from the cache entry.
                        invalidatePriceMemory(keepLatestSemantic = false)
                    }
                    applyStatus(
                        if (outcome.isAmbiguous) StatusPresentationPolicy.searching(false, true, false)
                        else StatusPresentationPolicy.searching(confirmedView != null, outcome.type == PriceOutcomeType.PRICE, false)
                    )
                    withContext(Dispatchers.Main.immediate) {
                        if (generation == captureGeneration && !capturePaused && !overlayHidden && !ownForegroundBlocked && !deviceLockedBlocked &&
                            repository.recognition.value.status == RecognitionStatus.RUNNING
                        ) {
                            if (outcome.isAmbiguous) {
                                clearActivePrice()
                                overlay.showUnknown()
                                repository.updateRecognition {
                                    it.copy(
                                        message = if (outcome.reason.isNotBlank()) outcome.reason
                                        else "检测到多个售价，正在确认，暂不换算",
                                        activePrice = null,
                                        activeProduct = null,
                                        activeWorkMinutes = null,
                                        overlayAttached = false
                                    )
                                }
                                applyStatus(StatusPresentationPolicy.searching(false, true, false))
                                updateNotification()
                                return@withContext
                            }
                            val previous = confirmedView
                            val located = previous?.let { LivePricePolicy.locateAnchor(it, blocks) }
                            if (previous != null && located != null) {
                                anchorMissingSince = 0L
                                val moved = LivePricePolicy.followAnchor(previous, located, blocks)
                                if (moved != null) {
                                    confirmedView = previous.copy(frameAnchor = moved)
                                    val screen = screenSize()
                                    displayAnchor = CaptureCoordinateMapper.toScreen(moved, lastFrameWidth, lastFrameHeight, screen.x, screen.y) ?: displayAnchor
                                }
                                overlay.showPrice(previous.price, repository.settings.value, displayAnchor)
                                if (outcome.type == PriceOutcomeType.UNCERTAIN) applyStatus(StatusPresentationPolicy.conflict())
                            } else if (previous != null) {
                                val now = SystemClock.elapsedRealtime()
                                if (anchorMissingSince == 0L) anchorMissingSince = now
                                val differentPriceAtAnchor = outcome.type == PriceOutcomeType.PRICE &&
                                    outcome.price != null && outcome.price != previous.price &&
                                    outcome.priceBounds?.let { LivePricePolicy.isNearAnchor(previous.frameAnchor, it) } == true
                                if (differentPriceAtAnchor) invalidatePriceMemory(keepLatestSemantic = false)
                                val decision = LiveDisplayTransition.onAnchor(false, now - anchorMissingSince, differentPriceAtAnchor, ANCHOR_MISSING_GRACE_MS)
                                if (decision == LiveDisplayDecision.KEEP) {
                                    // One OCR miss is not proof the page changed. Keep
                                    // the readable result through short recognition gaps.
                                    overlay.showPrice(previous.price, repository.settings.value, displayAnchor)
                                    updateStatusQuietly(StatusPresentationPolicy.identified(
                                        CompactWorkTimeFormatter.inlineDuration(WorkTimeCalculator.calculate(previous.price, repository.settings.value).roundedMinutes)
                                    ))
                                } else {
                                    // The old anchor was not observed in this frame.
                                    // Hide it immediately so it cannot drift over a
                                    // different product; a later confirmation brings
                                    // the result back at its new price.
                                    clearActivePrice()
                                    invalidatePriceMemory(keepLatestSemantic = false)
                                    overlay.showSearching()
                                    repository.updateRecognition {
                                        it.copy(
                                            message = "页面可能已变化，正在确认当前价格",
                                            activePrice = null,
                                            activeProduct = null,
                                            activeWorkMinutes = null,
                                            overlayAttached = false
                                        )
                                    }
                                    updateNotification()
                                }
                            } else {
                                overlay.showSearching()
                                repository.updateRecognition {
                                    it.copy(
                                        message = if (outcome.type == PriceOutcomeType.PRICE) "正在确认价格，请保持页面稳定"
                                        else "正在检查当前画面",
                                        activePrice = null,
                                        activeWorkMinutes = null
                                    )
                                }
                                applyStatus(StatusPresentationPolicy.searching(false, outcome.type == PriceOutcomeType.PRICE, false))
                                updateNotification()
                            }
                        }
                    }
                }
                else -> {
                    awaitingConfirmation = false
                    // A full OCR recheck that agrees with the visible price is
                    // still a successful verification; renew the bounded hit
                    // budget, otherwise every later frame would stay on the
                    // expensive full OCR path.
                    if (outcome.type == PriceOutcomeType.PRICE) {
                        val now = SystemClock.elapsedRealtime()
                        val refreshed = priceEvaluator.remember(
                            outcome, recognizedLines.orEmpty(), frameSignature, settingsVersion, now
                        )
                        if (refreshed != null) {
                            lastKnownSemantic = refreshed
                            verifiedAmountAnchor = outcome.amountBounds ?: outcome.priceBounds
                            cacheState = FastCacheState(0, now, now, observedApp, settingsVersion, true, pageRevision, generation)
                            lastProbeAtMs = now
                            lastSamplingChange = false
                        }
                    }
                }
            }
            failureStreak = 0
            if (outcome.type == PriceOutcomeType.NO_PRICE) {
                // A static page with no price is not a dead end. Retry OCR on a
                // bounded cadence so a clear single-price page recovers within
                // seconds after scrolling away from an ambiguous layout.
                awaitingConfirmation = true
                nextAllowedAt = stablePageRetry.onNoPrice(SystemClock.elapsedRealtime())
                lastSamplingChange = true
            } else {
                stablePageRetry.clear()
                nextAllowedAt = 0L
                if (change == ScreenChange.CHANGED || change == ScreenChange.FIRST) lastSamplingChange = true
                if (outcome.type != PriceOutcomeType.PRICE && awaitingConfirmation) lastSamplingChange = true
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "OCR pass failed", error)
            failureStreak += 1
            stablePageRetry.clear()
            invalidatePriceMemory(keepLatestSemantic = false)
            val base = repository.preferences.value.recognitionIntervalMs.toLong()
            val backoff = min(15000L, base * (1L shl min(failureStreak - 1, 4)))
            nextAllowedAt = SystemClock.elapsedRealtime() + backoff
            awaitingConfirmation = true
            withContext(Dispatchers.Main.immediate) {
                if (generation == captureGeneration && !capturePaused && !overlayHidden && !ownForegroundBlocked && !deviceLockedBlocked &&
                    repository.recognition.value.status == RecognitionStatus.RUNNING
                ) {
                    repository.updateRecognition {
                        it.copy(message = "暂时无法识别，稍后自动重试", activePrice = null, activeWorkMinutes = null)
                    }
                    if (failureStreak >= 2) overlay.showUnknown()
                    applyStatus(StatusPresentationPolicy.unavailableAfterError())
                    updateNotification()
                }
            }
        }
    }

    private fun isStrongPriceEvidence(blocks: List<com.timeprice.app.domain.parser.OcrBlock>): Boolean {
        return blocks.any { block -> STRONG_PRICE_REGEX.containsMatchIn(block.text) }
    }

    @Volatile private var lastAccessibilityPackage: String? = null

    private fun accessibleTextStillHasPrice(price: Double, blocks: List<com.timeprice.app.domain.parser.OcrBlock>): Boolean {
        val expected = java.math.BigDecimal.valueOf(price).stripTrailingZeros().toPlainString()
        return blocks.any { block ->
            ACCESSIBILITY_NUMBER.findAll(block.text).any { match ->
                match.value.replace(",", "").toBigDecimalOrNull()?.stripTrailingZeros()?.toPlainString() == expected
            }
        }
    }


    private fun resetRecognitionMemory() {
        invalidatePriceMemory(keepLatestSemantic = false)
        cacheState = FastCacheState.empty
        frameSignature = ""
        lastAccessibilityPackage = null
        lastAccessibilityLine = null
        opaqueCoverLastFrame = false
        ambiguousConfirmation.reset()
        stablePageRetry.clear()
        quickChangeDetector.reset()
        lastQuickProbeAt = 0L
        lastSamplingChange = false
    }

    private fun recognitionSettingsVersion(): String {
        val s = repository.settings.value
        return listOf(
            s.monthlySalary, s.hourlyRate, s.dailyWorkHours, s.monthlyWorkDays,
            s.workSchedule.key, s.calculationMode.key, s.currency, s.onboardingComplete
        ).joinToString("|")
    }

    private fun sameRecognitionContext(): Boolean {
        val latest = repository.settings.value
        val signature = listOf(
            latest.monthlySalary, latest.hourlyRate, latest.dailyWorkHours, latest.monthlyWorkDays,
            latest.workSchedule.key, latest.calculationMode.key, latest.currency, latest.onboardingComplete
        ).joinToString("|")
        return cacheState.accepting && cacheState.settingsVersion == signature &&
            cacheState.pageRevision == pageRevision && cacheState.generation == captureGeneration
    }

    private fun updateStatusQuietly(presentation: StatusPresentation) {
        // Small-tick frames must not rewrite SharedPreferences or repaint the
        // ball unless a real state or its work-time value changed.
        lastPresentedStatus = presentation
        if (!repository.preferences.value.statusBallEnabled) return
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            statusBall.setPresentation(presentation)
        }
    }

    /**
     * Invalidate the fast path only. The price label is owned by its existing
     * overlay/display state machine; this method never lifts an opaque cover.
     */
    private fun invalidatePriceMemory(keepLatestSemantic: Boolean) {
        priceEvaluator.clearCache()
        verifiedCache.clear()
        cacheState = FastCacheState.empty
        fullFrameLines.set(emptyList())
        lastSamplingChange = true
        lastProbeAtMs = 0L
        if (!keepLatestSemantic) {
            lastKnownSemantic = null
            verifiedAmountAnchor = null
            currentVisualStyle = null
            currentRowSpace = null
            styledPrice = null
            styledAnchor = null
        }
    }

    /** Same-row text/semantics that an expanded horizontal cover must never overlap. */
    private fun inlineRowBlockers(
        blocks: List<com.timeprice.app.domain.parser.OcrBlock>,
        outcome: PriceOutcome,
        anchor: Bounds?
    ): List<Bounds> = InlineCoverBlockerPolicy.resolve(blocks, outcome, anchor)

    /** Samples style from the just-authorized frame into process memory only. */
    private fun resolveVisualSample(
        bitmap: Bitmap,
        price: Double,
        frameAnchor: Bounds?,
        amountText: String,
        blockers: List<Bounds>
    ): PriceVisualSample {
        val existing = currentVisualStyle
        val oldAnchor = styledAnchor
        if (existing != null && styledPrice == price && oldAnchor != null && frameAnchor != null &&
            kotlin.math.abs(oldAnchor.left - frameAnchor.left) <= 2 &&
            kotlin.math.abs(oldAnchor.top - frameAnchor.top) <= 2 &&
            kotlin.math.abs(oldAnchor.right - frameAnchor.right) <= 2 &&
            kotlin.math.abs(oldAnchor.bottom - frameAnchor.bottom) <= 2
        ) return PriceVisualSample(existing, currentRowSpace)
        val sampled = PriceVisualStyleExtractor.extractSample(bitmap, frameAnchor, amountText, blockers)
        currentVisualStyle = sampled.style
        currentRowSpace = sampled.rowSpace
        styledPrice = price
        styledAnchor = frameAnchor
        if (sampled.style.isDegraded) {
            Log.i(TAG, "原位样式安全降级: ${sampled.style.fallbackReason ?: "未知原因"}")
        }
        return sampled
    }

    private fun applyStatus(presentation: StatusPresentation) {
        if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
            // OCR/cache work runs on Dispatchers.Default. Overlay view and
            // notification updates must happen on the main thread.
            Handler(android.os.Looper.getMainLooper()).post {
                if (!terminating) applyStatusOnMain(presentation)
            }
            return
        }
        applyStatusOnMain(presentation)
    }

    private fun applyStatusOnMain(presentation: StatusPresentation) {
        if (deviceLockedBlocked || ownForegroundBlocked || terminating ||
            repository.recognition.value.status == RecognitionStatus.IDLE ||
            repository.recognition.value.status == RecognitionStatus.ERROR
        ) return
        val enabled = repository.preferences.value.statusBallEnabled
        lastPresentedStatus = presentation
        statusBall.updateOpacity(repository.preferences.value.overlayOpacity)
        statusBall.setPresentation(presentation)
        statusBall.setEnabled(enabled)
        updateNotification()
    }

    private fun refreshStatusBall() {
        val current = repository.recognition.value
        if (deviceLockedBlocked || ownForegroundBlocked || terminating ||
            current.status == RecognitionStatus.IDLE || current.status == RecognitionStatus.ERROR
        ) {
            statusBall.detach()
            return
        }
        statusBall.setEnabled(repository.preferences.value.statusBallEnabled)
        updateNotification()
    }

    private suspend fun handleCommitted(
        outcome: PriceOutcome,
        blocks: List<com.timeprice.app.domain.parser.OcrBlock>,
        generation: Int,
        fromAccessibility: Boolean = false,
        fromCache: Boolean = false,
        visualStyle: PriceVisualStyle? = null,
        rowSpace: InlineRowSpace? = null
    ) {
        if (generation != captureGeneration || capturePaused || overlayHidden || ownForegroundBlocked || deviceLockedBlocked ||
            repository.recognition.value.status != RecognitionStatus.RUNNING
        ) return
        if (outcome.type != PriceOutcomeType.PRICE || outcome.price == null) {
            if (outcome.isAmbiguous) {
                // Formal AMBIGUOUS page: retain candidates for the expandable
                // status detail, but choose no price, cover no candidate,
                // calculate nothing and write no history.
                clearActivePrice()
                overlay.showUnknown()
                val detailedReason = if (outcome.ambiguousCandidates.isNotEmpty()) {
                    StatusPresentationPolicy.ambiguityDetail(outcome.ambiguousCandidates)
                } else outcome.reason.ifBlank { "检测到多个当前售价，无法确定实付价" }
                repository.updateRecognition {
                    it.copy(
                        message = detailedReason,
                        activePrice = null,
                        activeProduct = null,
                        activeWorkMinutes = null,
                        overlayAttached = false
                    )
                }
                val presentation = if (outcome.ambiguousCandidates.isNotEmpty()) {
                    StatusPresentationPolicy.conflict(outcome.ambiguousCandidates, detailedReason)
                } else StatusPresentationPolicy.conflict()
                applyStatus(presentation)
                updateNotification()
                return
            }
            val previous = confirmedView
            val located = previous?.let { LivePricePolicy.locateAnchor(it, blocks) }
            if (previous != null && located != null) {
                // The confirmed amount is still visibly present; a competing
                // or unreadable secondary label must not erase it.
                val moved = LivePricePolicy.followAnchor(previous, located, blocks)
                if (moved != null) {
                    confirmedView = previous.copy(frameAnchor = moved)
                    val screen = screenSize()
                    displayAnchor = CaptureCoordinateMapper.toScreen(moved, lastFrameWidth, lastFrameHeight, screen.x, screen.y) ?: displayAnchor
                }
                overlay.showPrice(previous.price, repository.settings.value, displayAnchor)
                updateStatusQuietly(StatusPresentationPolicy.identified(
                    CompactWorkTimeFormatter.inlineDuration(WorkTimeCalculator.calculate(previous.price, repository.settings.value).roundedMinutes)
                ))
                repository.updateRecognition { it.copy(message = "正在等待价格变化，当前结果保持显示", overlayAttached = overlay.isAttached) }
                return
            }
            // Two passes without a reliable price and without the old anchor:
            // the page has really changed. Remove the stale label instead of
            // leaving it over a blank page or another product.
            clearActivePrice()
            invalidatePriceMemory(keepLatestSemantic = false)
            overlay.showUnknown()
            repository.updateRecognition {
                it.copy(
                    message = if (outcome.type == PriceOutcomeType.UNCERTAIN) "多个价格无法确定，暂不换算"
                    else "暂未识别到可靠价格",
                    activePrice = null,
                    activeProduct = null,
                    activeWorkMinutes = null,
                    overlayAttached = overlay.isAttached
                )
            }
            applyStatus(if (outcome.type == PriceOutcomeType.UNCERTAIN) StatusPresentationPolicy.conflict() else StatusPresentationPolicy.unavailable())
            updateNotification()
            return
        }
        val price = outcome.price
        val settings = repository.settings.value
        val calculation = WorkTimeCalculator.calculate(price, settings)
        lastPrice = price
        anchorMissingSince = 0L
        val rawAnchor = if (fromAccessibility) {
            val previous = confirmedView
            val line = outcome.priceBounds
            // An accessibility node covers the label and amount together. It is
            // never a safe cover bound. A confirmed price change must withdraw
            // the old opaque block first, so the next raw OCR frame can measure
            // the new amount width/style and update either direction (680↔100,
            // 100↔1000). Reusing an old amount box by digit count either fails
            // to re-measure or clips the wider price.
            val canKeepSameAnchor = previous != null &&
                !LivePricePolicy.needsAccessibilityRemeasure(previous.price, price) && line != null &&
                LivePricePolicy.canReuseAmountAnchor(previous, price, line)
            val shifted = if (canKeepSameAnchor) {
                val oldLine = lastAccessibilityLine
                if (oldLine == null) previous!!.frameAnchor else {
                    val dx = line!!.left - oldLine.left
                    val dy = line!!.top - oldLine.top
                    if (kotlin.math.abs(dx) <= 220 && kotlin.math.abs(dy) <= 220) {
                        Bounds(previous!!.frameAnchor.left + dx, previous!!.frameAnchor.top + dy,
                            previous!!.frameAnchor.right + dx, previous!!.frameAnchor.bottom + dy)
                    } else null
                }
            } else null
            if (shifted != null) {
                shifted
            } else {
                if (previous != null) {
                    clearActivePrice()
                    overlay.showSearching()
                    repository.updateRecognition {
                        it.copy(
                            message = "已发现新价格，正在重新测量金额位置",
                            activePrice = null,
                            activeProduct = null,
                            activeWorkMinutes = null,
                            overlayAttached = false
                        )
                    }
                    updateNotification()
                }
                null
            }
        } else (outcome.amountBounds ?: outcome.priceBounds)
        if (fromAccessibility) lastAccessibilityLine = outcome.priceBounds
        if (rawAnchor != null && lastFrameWidth > 0 && lastFrameHeight > 0) {
            val screen = screenSize()
            val previous = confirmedView
            val stableAnchor = LivePricePolicy.chooseAnchor(previous, price, rawAnchor, lastFrameWidth, lastFrameHeight)
            val screenAnchor = CaptureCoordinateMapper.toScreen(stableAnchor, lastFrameWidth, lastFrameHeight, screen.x, screen.y)
            if (screenAnchor != null) {
                val samePosition = previous != null && previous.price == price && previous.frameAnchor == stableAnchor
                if (!samePosition || displayAnchor == null) displayAnchor = screenAnchor
                confirmedView = ConfirmedPriceView(price, stableAnchor, displayAnchor!!, lastFrameWidth, lastFrameHeight)
                if (!fromCache) verifiedAmountAnchor = stableAnchor
            }
        } else {
            // A repeated OCR pass may omit the box for the same confirmed
            // amount; keep that readable label instead of dropping it.
            val previous = confirmedView
            if (previous == null || previous.price != price) {
                confirmedView = null
                displayAnchor = null
            }
        }
        if (confirmedView != null) overlay.showPrice(price, settings, displayAnchor, visualStyle, rowSpace)
        else if (fromAccessibility) return
        repository.updateRecognition {
            it.copy(
                status = RecognitionStatus.RUNNING,
                message = if (overlay.isOpaqueCoverActive()) {
                    "已识别当前售价，换算结果已原位更新"
                } else {
                    "已识别当前售价，换算结果已更新；旁注模式不遮挡原价" +
                        if (repository.preferences.value.preferInPlaceOverlay &&
                            !PriceAccessibilityReader.isEnabled(this)
                        ) "（价格读取未授权）" else ""
                },
                activePrice = price,
                activeProduct = outcome.productName,
                activeWorkMinutes = calculation.roundedMinutes,
                overlayAttached = overlay.isAttached,
                overlayHidden = false
            )
        }
        updateNotification()
        applyStatus(StatusPresentationPolicy.identified(CompactWorkTimeFormatter.inlineDuration(calculation.roundedMinutes), fromCache))
        if (repository.preferences.value.historyEnabled && !fromCache) {
            val now = System.currentTimeMillis()
            val priceKey = PriceDebouncer.priceKeyOf(outcome)
            val productName = outcome.productName?.trim().orEmpty()
            when (historyWriteGate.decide(pageRevision, priceKey, productName)) {
                HistoryWriteAction.INSERT -> {
                    val record = HistoryRecord(
                        productName = productName,
                        price = price,
                        workMinutes = calculation.roundedMinutes,
                        sourceApp = withContext(Dispatchers.IO) { SourceAppResolver.resolve(this@ScreenCaptureService, now) },
                        recognizedAt = now
                    )
                    val insertedId = withContext(Dispatchers.IO) { repository.addHistory(record) }
                    activeHistoryRowId = insertedId.takeIf { it > 0L }
                }
                HistoryWriteAction.UPDATE_NAME -> {
                    val rowId = activeHistoryRowId
                    if (rowId != null && productName.isNotEmpty()) {
                        withContext(Dispatchers.IO) { repository.updateHistoryProductName(rowId, productName) }
                    }
                }
                HistoryWriteAction.IGNORE -> Unit
            }
        }
        if (calculation.roundedMinutes != repository.recognition.value.activeWorkMinutes) {
            repository.updateRecognition { it.copy(activeWorkMinutes = calculation.roundedMinutes) }
        }
    }

    private fun maskOverlay(bitmap: Bitmap, bounds: Bounds?, statusBounds: Bounds? = null) {
        val canvas = Canvas(bitmap)
        val paint = Paint().apply {
            color = Color.BLACK
            style = Paint.Style.FILL
        }
        // Clock, battery and notification icons are not product content. Remove
        // the top system strip before both fingerprints and OCR so time ticks
        // cannot reset debounce/history generation.
        val statusHeight = max(1f, bitmap.height * STATUS_BAR_MASK_FRACTION)
        canvas.drawRect(0f, 0f, bitmap.width.toFloat(), statusHeight, paint)
        if (bounds != null) {
            val screen = screenSize()
            val scaleX = bitmap.width.toFloat() / max(1, screen.x)
            val scaleY = bitmap.height.toFloat() / max(1, screen.y)
            val left = (bounds.left - 4) * scaleX
            val top = (bounds.top - 4) * scaleY
            val right = (bounds.right + 4) * scaleX
            val bottom = (bounds.bottom + 4) * scaleY
            canvas.drawRect(
                RectF(max(0f, left), max(0f, top), min(bitmap.width.toFloat(), right), min(bitmap.height.toFloat(), bottom)),
                paint
            )
        }
        if (statusBounds != null) {
            val screen = screenSize()
            val scaleX = bitmap.width.toFloat() / max(1, screen.x)
            val scaleY = bitmap.height.toFloat() / max(1, screen.y)
            val left = (statusBounds.left - 4) * scaleX
            val top = (statusBounds.top - 4) * scaleY
            val right = (statusBounds.right + 4) * scaleX
            val bottom = (statusBounds.bottom + 4) * scaleY
            canvas.drawRect(
                RectF(max(0f, left), max(0f, top), min(bitmap.width.toFloat(), right), min(bitmap.height.toFloat(), bottom)),
                paint
            )
        }
    }

    private fun queryDeviceLockState(): DeviceLockState {
        return runCatching {
            val power = getSystemService(PowerManager::class.java)
            val keyguard = getSystemService(KeyguardManager::class.java)
            val interactive = power?.isInteractive ?: true
            val locked = keyguard?.isDeviceLocked == true || keyguard?.isKeyguardLocked == true
            DeviceLockState(interactive = interactive, locked = locked)
        }.getOrDefault(DeviceLockState(interactive = true, locked = false))
    }

    private fun reconcileDeviceLockState() {
        val observed = queryDeviceLockState()
        lockStateTracker.updateFromSystem(observed)
        if (observed.blocksRecognition) enterDeviceLockedState() else leaveDeviceLockedState()
    }

    /**
     * BUG-D-205: freeze all processing and remove the overlay immediately on
     * screen-off/keyguard. The MediaProjection session is left untouched so a
     * still-valid session can resume after unlock; system onStop still follows
     * the normal full-release path.
     */
    private fun enterDeviceLockedState() {
        if (deviceLockedBlocked) return
        val current = repository.recognition.value
        if (!foregroundStarted && !current.foregroundAlive) return
        if (current.status == RecognitionStatus.IDLE) return
        deviceLockedBlocked = true
        lastSystemLockProbeAt = SystemClock.elapsedRealtime()
        lockPreviousStatus = current.status
        lockPreviousMessage = current.message
        overlayWasVisibleBeforeLock = overlay.isAttached && !overlayHidden
        awaitingConfirmation = true
        confirmedView = null
        displayAnchor = null
        lastPrice = null
        failureStreak = 0
        nextAllowedAt = 0L
        detector.reset()
        debouncer.reset()
        protectedFrameDetector.reset()
        invalidatePriceMemory(keepLatestSemantic = false)
        overlay.detach()
        statusBall.detach()
        repository.updateRecognition {
            it.copy(
                status = if (it.status == RecognitionStatus.RUNNING) RecognitionStatus.PAUSED else it.status,
                message = "屏幕已锁定，识别已暂停并隐藏卡片",
                activePrice = null,
                activeProduct = null,
                activeWorkMinutes = null,
                overlayAttached = false,
                foregroundAlive = true
            )
        }
        updateNotification()
    }

    private fun leaveDeviceLockedState() {
        if (!deviceLockedBlocked) return
        if (queryDeviceLockState().blocksRecognition) return
        val previous = lockPreviousStatus
        val previousMessage = lockPreviousMessage
        val restoreOverlay = overlayWasVisibleBeforeLock && !overlayHidden && Settings.canDrawOverlays(this)
        deviceLockedBlocked = false
        lockPreviousStatus = null
        lockPreviousMessage = null
        overlayWasVisibleBeforeLock = false
        if (previous == null) return

        if (previous == RecognitionStatus.ERROR) {
            if (restoreOverlay) {
                val prefs = repository.preferences.value
                overlay.updateAppearance(prefs.overlayOpacity, prefs.displayMode)
                if (overlay.attach()) overlay.showProtectedContentWarning()
            }
            repository.updateRecognition {
                it.copy(
                    status = RecognitionStatus.ERROR,
                    message = previousMessage ?: "当前页面不允许截屏，已停止识别；请切换到正常页面后重新开启",
                    activePrice = null,
                    activeProduct = null,
                    activeWorkMinutes = null,
                    overlayAttached = overlay.isAttached,
                    foregroundAlive = true
                )
            }
            updateNotification()
            return
        }
        if (mediaProjection == null || !foregroundStarted) return

        if (previous == RecognitionStatus.RUNNING) {
            capturePaused = false
            awaitingConfirmation = true
            confirmedView = null
            displayAnchor = null
            lastPrice = null
            failureStreak = 0
            nextAllowedAt = 0L
            lastCaptureAt = 0L
            detector.reset()
            debouncer.reset()
            protectedFrameDetector.reset()
            val ownForeground = OwnAppVisibility.isVisible() || SourceAppResolver.isOwnPackageForeground(this)
            if (restoreOverlay) {
                val prefs = repository.preferences.value
                overlay.updateAppearance(prefs.overlayOpacity, prefs.displayMode)
                if (overlay.attach()) {
                    if (ownForeground) overlay.showWaitingForOtherApp() else overlay.showSearching()
                }
            }
            repository.updateRecognition {
                it.copy(
                    status = RecognitionStatus.RUNNING,
                    message = if (overlayHidden) "屏幕已解锁，悬浮窗保持隐藏" else "屏幕已解锁，正在重新确认当前价格",
                    activePrice = null,
                    activeProduct = null,
                    activeWorkMinutes = null,
                    overlayAttached = overlay.isAttached,
                    foregroundAlive = true
                )
            }
            updateNotification()
            if (ownForeground) enterOwnForegroundBlocked(force = true)
        } else {
            // The user had manually paused before lock; unlocking never resumes it.
            if (restoreOverlay) {
                val prefs = repository.preferences.value
                overlay.updateAppearance(prefs.overlayOpacity, prefs.displayMode)
                if (overlay.attach()) overlay.showPaused()
            }
            repository.updateRecognition {
                it.copy(
                    status = RecognitionStatus.PAUSED,
                    message = "屏幕已解锁，识别仍保持暂停",
                    activePrice = null,
                    activeProduct = null,
                    activeWorkMinutes = null,
                    overlayAttached = overlay.isAttached,
                    foregroundAlive = true
                )
            }
            updateNotification()
        }
    }

    private fun handleSuspiciousBlackFrame(generation: Int) {
        if (generation != captureGeneration || capturePaused || overlayHidden || ownForegroundBlocked || deviceLockedBlocked) return
        if (repository.recognition.value.status != RecognitionStatus.RUNNING) return
        confirmedView = null
        displayAnchor = null
        lastPrice = null
        invalidatePriceMemory(keepLatestSemantic = false)
        if (!overlayHidden) overlay.showSearching()
        repository.updateRecognition {
            it.copy(
                message = "画面信息不足，正在确认页面是否可识别",
                activePrice = null,
                activeProduct = null,
                activeWorkMinutes = null,
                overlayAttached = overlay.isAttached
            )
        }
        updateNotification()
    }

    private fun handleProtectedContentDetected(generation: Int) {
        if (generation != captureGeneration || capturePaused || ownForegroundBlocked || deviceLockedBlocked) return
        if (repository.recognition.value.status != RecognitionStatus.RUNNING) return
        capturePaused = true
        awaitingConfirmation = true
        confirmedView = null
        displayAnchor = null
        lastPrice = null
        failureStreak = 0
        nextAllowedAt = 0L
        detector.reset()
        debouncer.reset()
        protectedFrameDetector.reset()
        invalidatePriceMemory(keepLatestSemantic = false)
        statusBall.detach()
        // Stop and release MediaProjection; do not attempt to bypass protected output.
        releaseCapture(stopProjection = true)
        if (!overlayHidden) overlay.showProtectedContentWarning()
        repository.updateRecognition {
            it.copy(
                status = RecognitionStatus.ERROR,
                message = "当前页面不允许截屏，已停止识别；请切换到正常页面后重新开启",
                activePrice = null,
                activeProduct = null,
                activeWorkMinutes = null,
                overlayAttached = overlay.isAttached,
                foregroundAlive = true
            )
        }
        updateNotification()
    }

    /**
     * The primary self-screen guard comes from Activity lifecycle callbacks and
     * needs no permission. An authorized UsageStats result can also enter this
     * state when it explicitly identifies our own package.
     */
    private fun enterOwnForegroundBlocked(force: Boolean = false) {
        if (deviceLockedBlocked) return
        if (mediaProjection == null || capturePaused || repository.recognition.value.status != RecognitionStatus.RUNNING) return
        if (ownForegroundBlocked && !force) return
        ownForegroundBlocked = true
        lastGuardCheckAt = SystemClock.elapsedRealtime()
        awaitingConfirmation = true
        confirmedView = null
        displayAnchor = null
        lastPrice = null
        failureStreak = 0
        nextAllowedAt = 0L
        detector.reset()
        debouncer.reset()
        protectedFrameDetector.reset()
        invalidatePriceMemory(keepLatestSemantic = false)
        statusBall.detach()
        if (!overlayHidden) overlay.showWaitingForOtherApp()
        repository.updateRecognition {
            it.copy(
                status = RecognitionStatus.RUNNING,
                message = "时价在前台，已暂停识别；打开购物或测试页面后自动开始",
                activePrice = null,
                activeProduct = null,
                activeWorkMinutes = null,
                overlayAttached = overlay.isAttached
            )
        }
        updateNotification()
    }

    private fun leaveOwnForegroundBlocked() {
        if (deviceLockedBlocked) return
        if (!ownForegroundBlocked) return
        ownForegroundBlocked = false
        if (mediaProjection == null || capturePaused || overlayHidden ||
            repository.recognition.value.status != RecognitionStatus.RUNNING
        ) return
        awaitingConfirmation = true
        pageRevision += 1
        confirmedView = null
        displayAnchor = null
        lastPrice = null
        failureStreak = 0
        nextAllowedAt = 0L
        lastCaptureAt = 0L
        detector.reset()
        debouncer.reset()
        protectedFrameDetector.reset()
        overlay.showSearching()
        applyStatus(StatusPresentationPolicy.searching(false, false, false))
        repository.updateRecognition {
            it.copy(
                status = RecognitionStatus.RUNNING,
                message = "已切换到其他应用，正在识别当前页面",
                activePrice = null,
                activeProduct = null,
                activeWorkMinutes = null,
                overlayAttached = overlay.isAttached
            )
        }
        updateNotification()
    }

    private fun pauseRecognition() {
        reconcileDeviceLockState()
        if (deviceLockedBlocked) return
        if (mediaProjection == null || repository.recognition.value.status != RecognitionStatus.RUNNING) return
        capturePaused = true
        awaitingConfirmation = true
        detector.reset()
        debouncer.reset()
        protectedFrameDetector.reset()
        invalidatePriceMemory(keepLatestSemantic = false)
        if (!overlayHidden) overlay.showPaused()
        applyStatus(StatusPresentationPolicy.paused())
        repository.updateRecognition {
            it.copy(
                status = RecognitionStatus.PAUSED,
                message = "识别已暂停，悬浮结果停止更新",
                overlayAttached = overlay.isAttached
            )
        }
        updateNotification()
    }

    private fun resumeRecognition() {
        reconcileDeviceLockState()
        if (deviceLockedBlocked) return
        if (mediaProjection == null || repository.recognition.value.status != RecognitionStatus.PAUSED) return
        capturePaused = false
        awaitingConfirmation = true
        detector.reset()
        debouncer.reset()
        protectedFrameDetector.reset()
        invalidatePriceMemory(keepLatestSemantic = false)
        applyStatus(StatusPresentationPolicy.searching(false, false, false))
        failureStreak = 0
        nextAllowedAt = 0L
        lastCaptureAt = 0L
        confirmedView = null
        displayAnchor = null
        lastPrice = null
        pageRevision += 1
        if (overlayHidden) {
            repository.updateRecognition {
                it.copy(
                    status = RecognitionStatus.RUNNING,
                    message = "悬浮窗已隐藏，识别服务继续运行",
                    activePrice = null,
                    activeProduct = null,
                    activeWorkMinutes = null,
                    overlayHidden = true,
                    overlayAttached = false
                )
            }
        } else {
            overlay.showSearching()
            repository.updateRecognition {
                it.copy(
                    status = RecognitionStatus.RUNNING,
                    message = "已恢复识别，正在确认当前价格",
                    activePrice = null,
                    activeProduct = null,
                    activeWorkMinutes = null,
                    overlayHidden = false,
                    overlayAttached = overlay.isAttached
                )
            }
        }
        updateNotification()
        if (OwnAppVisibility.isVisible() || SourceAppResolver.isOwnPackageForeground(this)) {
            enterOwnForegroundBlocked(force = true)
        }
    }

    private fun hideOverlay() {
        reconcileDeviceLockState()
        if (deviceLockedBlocked) return
        val current = repository.recognition.value.status
        if (current != RecognitionStatus.RUNNING && current != RecognitionStatus.PAUSED) return
        overlayHidden = true
        overlay.detach()
        detector.reset()
        debouncer.reset()
        protectedFrameDetector.reset()
        confirmedView = null
        displayAnchor = null
        lastPrice = null
        awaitingConfirmation = true
        invalidatePriceMemory(keepLatestSemantic = false)
        applyStatus(StatusPresentationPolicy.hidden())
        repository.updateRecognition {
            it.copy(
                message = if (it.status == RecognitionStatus.PAUSED) "已暂停，悬浮窗已隐藏"
                else "悬浮窗已隐藏，后台服务继续运行",
                activePrice = null,
                activeProduct = null,
                activeWorkMinutes = null,
                overlayHidden = true,
                overlayAttached = false
            )
        }
        updateNotification()
    }

    private fun showOverlay() {
        reconcileDeviceLockState()
        if (deviceLockedBlocked) return
        val current = repository.recognition.value.status
        if (current != RecognitionStatus.RUNNING && current != RecognitionStatus.PAUSED) return
        if (!Settings.canDrawOverlays(this)) {
            repository.updateRecognition { it.copy(message = "悬浮窗权限已被撤销，请重新授权") }
            updateNotification()
            return
        }
        overlayHidden = false
        val prefs = repository.preferences.value
        overlay.updateAppearance(prefs.overlayOpacity, prefs.displayMode)
        if (!overlay.attach()) {
            overlayHidden = true
            repository.updateRecognition { it.copy(message = "暂时无法显示悬浮卡片，请检查权限") }
            updateNotification()
            return
        }
        detector.reset()
        debouncer.reset()
        protectedFrameDetector.reset()
        awaitingConfirmation = true
        confirmedView = null
        displayAnchor = null
        lastPrice = null
        failureStreak = 0
        nextAllowedAt = 0L
        lastCaptureAt = 0L
        invalidatePriceMemory(keepLatestSemantic = false)
        if (current == RecognitionStatus.PAUSED) {
            overlay.showPaused()
            applyStatus(StatusPresentationPolicy.paused())
            repository.updateRecognition {
                it.copy(message = "已暂停，悬浮卡片已重新显示", overlayHidden = false, overlayAttached = true)
            }
        } else {
            overlay.showSearching()
            applyStatus(StatusPresentationPolicy.searching(false, false, false))
            repository.updateRecognition {
                it.copy(
                    message = "悬浮卡片已显示，正在重新确认价格",
                    activePrice = null,
                    activeProduct = null,
                    activeWorkMinutes = null,
                    overlayHidden = false,
                    overlayAttached = true
                )
            }
        }
        updateNotification()
        if (current == RecognitionStatus.RUNNING &&
            (OwnAppVisibility.isVisible() || SourceAppResolver.isOwnPackageForeground(this))
        ) {
            enterOwnForegroundBlocked(force = true)
        }
    }

    /** Explicit user or safety state changes must never resurrect an old label. */
    private fun clearActivePrice() {
        confirmedView = null
        displayAnchor = null
        lastPrice = null
        invalidatePriceMemory(keepLatestSemantic = false)
    }

    private fun refreshActiveMinutes() {
        val price = lastPrice ?: return
        val calc = WorkTimeCalculator.calculate(price, repository.settings.value)
        repository.updateRecognition { it.copy(activeWorkMinutes = calc.roundedMinutes) }
        applyStatus(StatusPresentationPolicy.identified(CompactWorkTimeFormatter.inlineDuration(calc.roundedMinutes)))
    }

    private fun stopFromUser() {
        terminating = true
        capturePaused = true
        ownForegroundBlocked = false
        deviceLockedBlocked = false
        lockPreviousStatus = null
        lockPreviousMessage = null
        captureGeneration += 1
        releaseCapture(stopProjection = true)
        invalidatePriceMemory(keepLatestSemantic = false)
        overlay.detach()
        statusBall.detach()
        overlayHidden = false
        confirmedView = null
        displayAnchor = null
        lastPrice = null
        repository.updatePreferences { it.copy(autoRecognition = false) }
        repository.setRecognition(RecognitionUiState(message = "自动识别已停止"))
        stopForeground(STOP_FOREGROUND_REMOVE)
        foregroundStarted = false
        stopSelf()
    }

    private fun handleSystemProjectionStop() {
        if (terminating) return
        terminating = true
        capturePaused = true
        captureGeneration += 1
        releaseCapture(stopProjection = false)
        invalidatePriceMemory(keepLatestSemantic = false)
        overlay.detach()
        statusBall.detach()
        overlayHidden = false
        confirmedView = null
        displayAnchor = null
        lastPrice = null
        repository.updatePreferences { it.copy(autoRecognition = false) }
        repository.setRecognition(
            RecognitionUiState(
                status = RecognitionStatus.ERROR,
                message = "屏幕捕获已被系统停止，请重新开启并授权",
                overlayHidden = false,
                overlayAttached = false
            )
        )
        stopForeground(STOP_FOREGROUND_REMOVE)
        foregroundStarted = false
        stopSelf()
    }

    private fun failBeforeStart(message: String) {
        terminating = true
        invalidatePriceMemory(keepLatestSemantic = false)
        statusBall.detach()
        repository.updatePreferences { it.copy(autoRecognition = false) }
        repository.setRecognition(RecognitionUiState(status = RecognitionStatus.ERROR, message = message))
        updateNotification()
        stopForeground(STOP_FOREGROUND_REMOVE)
        foregroundStarted = false
        stopSelf()
    }

    private fun failRunningSession(message: String) {
        terminating = true
        capturePaused = true
        captureGeneration += 1
        releaseCapture(stopProjection = true)
        invalidatePriceMemory(keepLatestSemantic = false)
        overlay.detach()
        statusBall.detach()
        repository.updatePreferences { it.copy(autoRecognition = false) }
        repository.setRecognition(RecognitionUiState(status = RecognitionStatus.ERROR, message = message))
        stopForeground(STOP_FOREGROUND_REMOVE)
        foregroundStarted = false
        stopSelf()
    }

    private fun releaseCapture(stopProjection: Boolean) {
        val projection = mediaProjection
        val callback = projectionCallback
        val reader = imageReader
        val display = virtualDisplay
        mediaProjection = null
        projectionCallback = null
        imageReader = null
        virtualDisplay = null
        runCatching { reader?.setOnImageAvailableListener(null, null) }
        runCatching { display?.release() }
        runCatching { reader?.close() }
        if (projection != null && callback != null) runCatching { projection.unregisterCallback(callback) }
        if (stopProjection) runCatching { projection?.stop() }
    }

    override fun onDestroy() {
        captureGeneration += 1
        capturePaused = true
        deviceLockedBlocked = false
        runCatching { unregisterReceiver(lockReceiver) }
        val active = repository.recognition.value.status
        if (!terminating && active != RecognitionStatus.IDLE) {
            repository.updatePreferences { it.copy(autoRecognition = false) }
            if (active == RecognitionStatus.ERROR) {
                repository.updateRecognition {
                    it.copy(
                        foregroundAlive = false,
                        overlayAttached = false,
                        activePrice = null,
                        activeProduct = null,
                        activeWorkMinutes = null
                    )
                }
            } else {
                repository.setRecognition(
                    RecognitionUiState(
                        status = RecognitionStatus.ERROR,
                        message = "识别服务意外停止，请重新开启并授权"
                    )
                )
            }
        }
        releaseCapture(stopProjection = true)
        invalidatePriceMemory(keepLatestSemantic = false)
        overlay.detach()
        statusBall.detach()
        runCatching { serviceScope.cancel() }
        runCatching { ocrEngine.close() }
        runCatching { frameThread.quitSafely() }
        super.onDestroy()
    }

    private fun screenSize(): Point {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = getSystemService(WindowManager::class.java).currentWindowMetrics.bounds
            Point(bounds.width(), bounds.height())
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            (getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
            Point(metrics.widthPixels, metrics.heightPixels)
        }
    }

    private fun ensureForeground(message: String) {
        val notification = buildNotification(message)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        foregroundStarted = true
    }

    private fun updateNotification() {
        if (!foregroundStarted) return
        runCatching { notificationManager?.notify(NOTIFICATION_ID, buildNotification(notificationText())) }
    }

    private fun notificationText(): String {
        if (deviceLockedBlocked) return "屏幕已锁定 · 识别已暂停，悬浮卡片已隐藏"
        val state = repository.recognition.value
        val price = state.activePrice
        val minutes = state.activeWorkMinutes
        val summary = if (price != null && minutes != null) {
            WorkTimeCalculator.formatCurrency(price) + " ≈ " + WorkTimeCalculator.formatDuration(minutes)
        } else {
            state.message
        }
        return when (state.status) {
            RecognitionStatus.PAUSED ->
                if (price != null && minutes != null) "已暂停 · " + summary else "已暂停 · 点击继续恢复识别"
            RecognitionStatus.RUNNING ->
                if (state.overlayHidden) "悬浮窗已隐藏 · 服务继续运行" else summary
            else -> summary
        }
    }

    private fun notificationTitle(): String = when {
        deviceLockedBlocked -> "时价已暂停 · 屏幕已锁定"
        repository.recognition.value.status == RecognitionStatus.ERROR -> "时价已停止识别"
        else -> "时价正在运行"
    }

    private fun buildNotification(text: String): Notification {
        val state = repository.recognition.value
        val status = state.status
        val toggleAction = if (status == RecognitionStatus.PAUSED) ACTION_RESUME else ACTION_PAUSE
        val toggleLabel = if (status == RecognitionStatus.PAUSED) "继续" else "暂停"
        val hideAction = if (state.overlayHidden) ACTION_SHOW else ACTION_HIDE
        val hideLabel = if (state.overlayHidden) "显示卡片" else "隐藏"
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Notification.Builder(this, CHANNEL_ID)
        else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val openIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        @Suppress("DEPRECATION")
        builder.setSmallIcon(R.drawable.ic_stat_timeprice)
            .setContentTitle(notificationTitle())
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
        if (deviceLockedBlocked || status == RecognitionStatus.ERROR) {
            builder.addAction(action(ACTION_STOP, "停止"))
        } else {
            builder.addAction(action(toggleAction, toggleLabel))
                .addAction(action(hideAction, hideLabel))
                .addAction(action(ACTION_STOP, "停止"))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        return builder.build()
    }

    @Suppress("DEPRECATION")
    private fun action(action: String, title: String): Notification.Action {
        val intent = Intent(this, ScreenCaptureService::class.java).setAction(action)
        val pending = PendingIntent.getService(
            this,
            action.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Action.Builder(R.drawable.ic_stat_timeprice, title, pending).build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(CHANNEL_ID, "识别服务状态", NotificationManager.IMPORTANCE_LOW).apply {
            description = "显示时价自动识别是否正在运行，并提供暂停和停止操作"
            setShowBadge(false)
        }
        notificationManager?.createNotificationChannel(channel)
    }

    override fun onPauseToggle() {
        if (repository.recognition.value.status == RecognitionStatus.PAUSED) resumeRecognition()
        else pauseRecognition()
    }

    override fun onHide() = hideOverlay()

    override fun onClose() = stopFromUser()

    override fun onDisplayModeToggle() {
        repository.updatePreferences {
            it.copy(displayMode = if (it.displayMode == DisplayMode.WORK_TIME) DisplayMode.WORK_DAYS else DisplayMode.WORK_TIME)
        }
    }

    override fun onPositionChanged(x: Int, y: Int) {
        repository.updatePreferences { it.copy(overlayX = x, overlayY = y) }
    }

    override fun onStatusBallTap() {
        val open = Intent(this, MainActivity::class.java).addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        )
        runCatching { startActivity(open) }
    }

    override fun onStatusBallMoved(x: Int, y: Int) {
        val update = { repository.updatePreferences { it.copy(ballX = x, ballY = y) } }
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) update()
        else Handler(android.os.Looper.getMainLooper()).post(update)
    }

    companion object {
        private const val TAG = "TimePriceService"
        private const val CHANNEL_ID = "timeprice_recognition"
        private const val NOTIFICATION_ID = 2101
        private const val MAX_OCR_EDGE = 1600
        private const val VERIFIED_CACHE_TTL_MS = 2200L
        private const val FAST_RECHECK_MS = 650L
        private val STRONG_PRICE_HINT = Regex("(?:¥|￥|CN¥|CNY|RMB|元|块|到手价|优惠价|活动价|券后价|会员价|特价|现价|售价|价格|补贴价|秒杀价|直播价|促销价|折后价)", RegexOption.IGNORE_CASE)
        private val PRICE_NUMBER_HINT = Regex("[0-9]")
        private const val ANCHOR_MISSING_GRACE_MS = 2400L
        private const val NO_PRICE_RETRY_MS = 1000L
        private const val QUICK_CHANGE_PROBE_MS = 500L
        private const val ACCESSIBILITY_SNAPSHOT_MAX_AGE_MS = 2500L
        private val STRONG_PRICE_REGEX = Regex("(?:¥|￥)\\s*[0-9]|[0-9]\\s*(?:元|块)|(?:到手价|活动价|现价|券后价|会员价)\\s*[:：]?\\s*[0-9]")
        private val ACCESSIBILITY_NUMBER = Regex("(?<![0-9])(?:[0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?:\\.[0-9]{1,2})?(?![0-9])")
        private const val GUARD_RECHECK_MS = 500L
        private const val LOCK_PROBE_MS = 250L
        private const val STATUS_BAR_MASK_FRACTION = 0.045f
        const val ACTION_START = "com.timeprice.app.action.START_RECOGNITION"
        const val ACTION_PAUSE = "com.timeprice.app.action.PAUSE_RECOGNITION"
        const val ACTION_RESUME = "com.timeprice.app.action.RESUME_RECOGNITION"
        const val ACTION_HIDE = "com.timeprice.app.action.HIDE_OVERLAY"
        const val ACTION_SHOW = "com.timeprice.app.action.SHOW_OVERLAY"
        const val ACTION_STOP = "com.timeprice.app.action.STOP_RECOGNITION"
        const val EXTRA_RESULT_CODE = "projection_result_code"
        const val EXTRA_RESULT_DATA = "projection_result_data"

        fun startIntent(context: Context, resultCode: Int, data: Intent): Intent =
            Intent(context, ScreenCaptureService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_RESULT_DATA, data)

        fun commandIntent(context: Context, action: String): Intent =
            Intent(context, ScreenCaptureService::class.java).setAction(action)

        fun dispatchCommand(context: Context, action: String) {
            runCatching { context.startService(commandIntent(context, action)) }
        }
    }
}

internal data class FastCacheDecision(
    val gate: CacheGate,
    val mayProbeCurrentFrame: Boolean,
    val mayUseFrozenFullFrameContext: Boolean
)

/**
 * The crop probe and the previously frozen whole-frame text are admissible
 * only when the current pixel grid is SAME. Any CHANGED/FIRST frame must run a
 * fresh full OCR and the normal ambiguity/stability rules.
 */
internal object FastCachePathPolicy {
    fun decide(
        change: ScreenChange,
        state: FastCacheState,
        hasStrongSemanticCandidate: Boolean,
        appIdentity: String,
        appIdentityKnown: Boolean,
        settingsVersion: String,
        nowMs: Long,
        elapsedSinceLastProbeMs: Long,
        recheckMs: Long
    ): FastCacheDecision {
        val sameFrame = change == ScreenChange.SAME
        val gate = TrustedCachePolicy.mayUse(
            state = state,
            hasStrongSemanticCandidate = hasStrongSemanticCandidate,
            screenChanged = !sameFrame,
            appIdentity = appIdentity,
            appIdentityKnown = appIdentityKnown,
            settingsVersion = settingsVersion,
            nowMs = nowMs
        )
        val allowed = sameFrame && state.accepting &&
            gate != CacheGate.FULL_CHECK_REQUIRED && gate != CacheGate.NON_PRICE &&
            elapsedSinceLastProbeMs >= recheckMs
        return FastCacheDecision(
            gate = gate,
            mayProbeCurrentFrame = allowed,
            mayUseFrozenFullFrameContext = allowed
        )
    }

    fun restoreFrozenContext(
        change: ScreenChange,
        frozenFullFrameLines: List<OcrLine>,
        cachedOutcome: PriceOutcome,
        parser: PriceParser,
        frameWidth: Int,
        frameHeight: Int
    ): List<OcrLine>? {
        if (change != ScreenChange.SAME) return null
        return OcrEngine.restoreContext(frozenFullFrameLines) { restored ->
            val strong = PriceSemanticClassifier.classify(restored).filter { it.strong }
            if (strong.size != 1) return@restoreContext false
            val reparsed = parser.parse(
                restored.map { com.timeprice.app.domain.parser.OcrBlock(it.text, it.bounds) },
                frameWidth, frameHeight
            )
            reparsed.type == PriceOutcomeType.PRICE &&
                reparsed.price != null && cachedOutcome.price != null &&
                PriceSemanticClassifier.normalized(reparsed.price!!) ==
                PriceSemanticClassifier.normalized(cachedOutcome.price!!) &&
                strong.single().line.bounds == reparsed.priceBounds
        }
    }
}
