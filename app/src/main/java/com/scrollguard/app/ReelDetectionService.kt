
package com.scrollguard.app

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlin.math.abs
import android.os.HandlerThread
import java.util.Calendar
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView

class ReelDetectionService : AccessibilityService() {

    companion object {
        private const val TAG = "ScrollGuard"

        private const val YOUTUBE_PACKAGE =
            "com.google.android.youtube"

        private const val INSTAGRAM_PACKAGE =
            "com.instagram.android"

        // Keep the provisional gesture threshold unchanged during validation.
        private const val YOUTUBE_SCROLL_THRESHOLD = 150
        private const val TRACKING_GRACE_PERIOD_MS = 1200L
        private const val CONTENT_EVENT_DEBOUNCE_MS = 150L
        private const val RESTRICTION_RETRY_INTERVAL_MS = 600L
    }

    private var lastDetectedState: String? = null

    // Preserve counting baselines across brief accessibility-tree detection gaps.
    // This timer affects tracking continuity only, never restriction eligibility.
    private val trackingGraceRunnable = Runnable {
        lastInstagramReelIndex = null
        resetYouTubeGestureTracking()
        resetYouTubeIdentityTracking(clearBaseline = true)
        Log.d(TAG, "Short-form tracking baselines cleared after detection grace period")
    }

    private fun scheduleTrackingReset() {
        bubbleHandler.removeCallbacks(trackingGraceRunnable)
        bubbleHandler.postDelayed(trackingGraceRunnable, TRACKING_GRACE_PERIOD_MS)
    }

    // Floating counter bubble
    private var windowManager: WindowManager? = null
    private var counterBubble: TextView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private val bubbleHandler = Handler(Looper.getMainLooper())
    private val bubbleHideRunnable = Runnable {
        hideCounterBubbleNow()
    }

    private fun scheduleBubbleHide() {
        bubbleHandler.removeCallbacks(bubbleHideRunnable)
        bubbleHandler.postDelayed(bubbleHideRunnable, 2000)
    }

    private fun cancelBubbleHide() {
        bubbleHandler.removeCallbacks(bubbleHideRunnable)
    }

    private fun scheduleRestrictionRetry() {
        if (restrictionRetryScheduled) return
        restrictionRetryScheduled = true
        bubbleHandler.postDelayed(restrictionRetryRunnable, RESTRICTION_RETRY_INTERVAL_MS)
    }

    private fun cancelRestrictionRetry() {
        bubbleHandler.removeCallbacks(restrictionRetryRunnable)
        restrictionRetryScheduled = false
    }

    private var restrictionTriggered = false
    private var restrictionRetryScheduled = false
    private val restrictionRetryRunnable = object : Runnable {
        override fun run() {
            restrictionRetryScheduled = false
            when (isRestrictedShortFormViewerVisible()) {
                true -> {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    restrictionRetryScheduled = true
                    bubbleHandler.postDelayed(this, RESTRICTION_RETRY_INTERVAL_MS)
                }
                false -> restrictionTriggered = false
                null -> {
                    restrictionRetryScheduled = true
                    bubbleHandler.postDelayed(this, RESTRICTION_RETRY_INTERVAL_MS)
                }
            }
        }
    }
    private var lastVideoSnapshot: String? = null

    // YouTube identity confirmation (diagnostic-only first stage).
    // Kept separate from lastVideoSnapshot, which is used by Instagram diagnostics.
    private val youtubeSnapshotHandler = Handler(Looper.getMainLooper())
    private var youtubeIdentityBaseline: String? = null
    private var youtubeFirstSample: String? = null
    private var lastYoutubeUnavailableLogAt = 0L

    // Instagram tracking
    private var lastInstagramReelIndex: Int? = null
    private var lastContentDetectionAt = 0L
    private var counterBubbleCreationPending = false

    // YouTube Shorts gesture tracking
    private val youtubeGestureThread =
        HandlerThread("YouTubeGestureTimer").apply {
            start()
        }

    private val youtubeGestureHandler =
        Handler(youtubeGestureThread.looper)

    private var youtubeGesturePending = false
    private var youtubeGestureMaxScroll = 0

    private val youtubeGestureSettleRunnable = Runnable {

        if (!youtubeGesturePending) return@Runnable

        val movement = youtubeGestureMaxScroll

        if (movement >= YOUTUBE_SCROLL_THRESHOLD) {

            Log.d(
                TAG,
                "YOUTUBE SWIPE CANDIDATE | MAX_SCROLL=$movement"
            )

        } else {

            Log.d(
                TAG,
                "YOUTUBE SWIPE IGNORED | MAX_SCROLL=$movement"
            )
        }

        youtubeGesturePending = false
        youtubeGestureMaxScroll = 0
    }

    private fun showCounterBubble() {
        if (counterBubble != null || counterBubbleCreationPending) return
        counterBubbleCreationPending = true

        bubbleHandler.post {
            counterBubbleCreationPending = false
            cancelBubbleHide()
            if (!android.provider.Settings.canDrawOverlays(this)) {
                return@post
            }

            if (counterBubble != null) {
                updateCounterBubble()
                return@post
            }

            windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

            val commitment = CommitmentStorage.getActive(this)
                ?: return@post

            val bubble = TextView(this).apply {
                textSize = 14f
                setTextColor(android.graphics.Color.WHITE)
                gravity = Gravity.CENTER
                setPadding(16, 12, 16, 12)

                background = GradientDrawable().apply {
                    setColor(android.graphics.Color.rgb(35, 35, 35))
                    cornerRadius = 40f
                    setStroke(2, android.graphics.Color.WHITE)
                }

                text = "${DailyCounterStorage.getCount(this@ReelDetectionService)} / ${commitment.dailyLimit}"

                elevation = 10f
            }

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.END
                x = 20
                y = 180
            }

            // Allow the user to drag the bubble.
            bubble.setOnTouchListener(object : View.OnTouchListener {
                private var initialX = 0
                private var initialY = 0
                private var initialTouchX = 0f
                private var initialTouchY = 0f

                override fun onTouch(view: View, event: MotionEvent): Boolean {
                    when (event.action) {
                        MotionEvent.ACTION_DOWN -> {
                            initialX = params.x
                            initialY = params.y
                            initialTouchX = event.rawX
                            initialTouchY = event.rawY
                            return true
                        }

                        MotionEvent.ACTION_MOVE -> {
                            params.x = initialX -
                                    (event.rawX - initialTouchX).toInt()
                            params.y = initialY +
                                    (event.rawY - initialTouchY).toInt()

                            windowManager?.updateViewLayout(bubble, params)
                            return true
                        }
                    }
                    return false
                }
            })

            try {
                windowManager?.addView(bubble, params)
                counterBubble = bubble
                bubbleParams = params
                Log.d(TAG, "Floating counter bubble displayed")
            } catch (e: Exception) {
                Log.e(TAG, "Unable to display floating bubble", e)
            }
        }
    }

    private fun updateCounterBubble() {
        val update = Runnable {
            val commitment = CommitmentStorage.getActive(this) ?: return@Runnable
            val count = DailyCounterStorage.getCount(this)
            counterBubble?.text = "$count / ${commitment.dailyLimit}"
        }

        if (Looper.myLooper() == Looper.getMainLooper()) {
            update.run()
        } else {
            bubbleHandler.post(update)
        }
    }

    private fun hideCounterBubble() {
        bubbleHandler.post {
            scheduleBubbleHide()
        }
    }

    private fun hideCounterBubbleNow() {
        val bubble = counterBubble ?: return

        try {
            windowManager?.removeView(bubble)
        } catch (e: Exception) {
            Log.e(TAG, "Unable to remove floating bubble", e)
        }

        counterBubble = null
        bubbleParams = null

        Log.d(TAG, "Floating counter bubble hidden")
    }

    override fun onServiceConnected() {
        super.onServiceConnected()

        Log.d(TAG, "ScrollGuard Accessibility Service connected")
    }

    // ---------------------------------------------------------
    // SCROLL DIAGNOSTICS
    // ---------------------------------------------------------

    private fun logScrollDiagnostics(event: AccessibilityEvent) {

        // Content-change events are extremely noisy in Instagram's Reel viewer.
        // Keep diagnostics focused on actual scroll transitions.
        if (event.eventType != AccessibilityEvent.TYPE_VIEW_SCROLLED) return

        val packageName = event.packageName?.toString() ?: return

        if (
            packageName != INSTAGRAM_PACKAGE &&
            packageName != YOUTUBE_PACKAGE
        ) return

        val eventType = when (event.eventType) {

            AccessibilityEvent.TYPE_VIEW_SCROLLED ->
                "VIEW_SCROLLED"

            AccessibilityEvent.TYPE_VIEW_SELECTED ->
                "VIEW_SELECTED"

            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ->
                "WINDOW_STATE_CHANGED"

            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ->
                "WINDOW_CONTENT_CHANGED"

            else -> return
        }

        var source: AccessibilityNodeInfo? = null

        try {

            source = event.source

            val sourceId =
                source?.viewIdResourceName ?: "null"

            val sourceClass =
                source?.className?.toString() ?: "null"

            Log.d(
                TAG,
                "EVENT=$eventType | APP=$packageName | " +
                        "EVENT_CLASS=${event.className} | " +
                        "SOURCE_ID=$sourceId | " +
                        "SOURCE_CLASS=$sourceClass | " +
                        "FROM=${event.fromIndex} | " +
                        "TO=${event.toIndex} | " +
                        "COUNT=${event.itemCount} | " +
                        "SCROLL_Y=${event.scrollY} | " +
                        "MAX_SCROLL_Y=${event.maxScrollY}"
            )

        } catch (e: Exception) {

            Log.e(TAG, "Scroll diagnostic error", e)

        } finally {

            source?.recycle()
        }
    }

    // ---------------------------------------------------------
    // INSTAGRAM REELS COUNTER
    // ---------------------------------------------------------

    private fun isInsideInstagramReelPager(source: AccessibilityNodeInfo?): Boolean {
        val pagerViewId = "com.instagram.android:id/clips_viewer_view_pager"
        var node = source
        var ownedParent: AccessibilityNodeInfo? = null

        repeat(8) {
            val current = node ?: run {
                ownedParent?.recycle()
                return false
            }

            if (current.viewIdResourceName == pagerViewId) {
                ownedParent?.recycle()
                return true
            }

            val parent = current.parent
            ownedParent?.recycle()
            ownedParent = parent
            node = parent
        }

        ownedParent?.recycle()
        return false
    }

    private fun trackInstagramReelScroll(event: AccessibilityEvent) {

        if (
            event.eventType !=
            AccessibilityEvent.TYPE_VIEW_SCROLLED
        ) {
            return
        }

        if (
            event.packageName?.toString() != INSTAGRAM_PACKAGE
        ) {
            return
        }

        var source: AccessibilityNodeInfo? = null

        try {

            source = event.source

            val sourceId = source?.viewIdResourceName
            val isViewPagerScroll =
                event.className?.toString() == "androidx.viewpager.widget.ViewPager"
            val sourceMatchesPager =
                sourceId == "com.instagram.android:id/clips_viewer_view_pager" ||
                        (sourceId != null && isInsideInstagramReelPager(source))

            // Instagram often omits the source view ID on ViewPager scroll events.
            // The caller only invokes this while the Reel pager is visible in the tree.
            if (!sourceMatchesPager && !isViewPagerScroll) {
                return
            }

            val currentIndex = event.toIndex

            if (
                currentIndex < 0 ||
                event.itemCount <= 0 ||
                currentIndex >= event.itemCount
            ) {
                return
            }

            val previousIndex = lastInstagramReelIndex

            // First index establishes the baseline.
            if (previousIndex == null) {

                lastInstagramReelIndex = currentIndex

                Log.d(
                    TAG,
                    "Instagram counter baseline: $currentIndex"
                )

                return
            }

            // Ignore duplicate events for the same Reel.
            if (currentIndex == previousIndex) {
                return
            }

            // A changed index means a completed Reel transition.
            lastInstagramReelIndex = currentIndex

            val total = DailyCounterStorage.increment(this)
            updateCounterBubble()

            Log.d(
                TAG,
                "INSTAGRAM REEL COUNTED | " +
                        "FROM=$previousIndex | " +
                        "TO=$currentIndex | " +
                        "TOTAL=$total"
            )
            enforceDailyQuotaAfterCount()

        } catch (e: Exception) {

            Log.e(TAG, "Instagram counter error", e)

        } finally {

            source?.recycle()
        }
    }

    // ---------------------------------------------------------
    // YOUTUBE SHORTS GESTURE TRACKING
    // ---------------------------------------------------------

    private fun trackYouTubeScrollGesture(event: AccessibilityEvent) {

        if (
            event.eventType !=
            AccessibilityEvent.TYPE_VIEW_SCROLLED
        ) {
            return
        }

        if (
            event.packageName?.toString() != YOUTUBE_PACKAGE
        ) {
            return
        }

        var source: AccessibilityNodeInfo? = null

        try {

            source = event.source

            val sourceId = source?.viewIdResourceName

            // Only process scroll events from the Shorts player.
            if (
                sourceId !=
                "com.google.android.youtube:id/reel_player_underlay"
            ) {
                return
            }

            val currentScroll = abs(event.scrollY)

            youtubeGesturePending = true

            // Keep the maximum displacement during this gesture.
            youtubeGestureMaxScroll = maxOf(
                youtubeGestureMaxScroll,
                currentScroll
            )

            // Restart settling timer for each new event.
            youtubeGestureHandler.removeCallbacks(
                youtubeGestureSettleRunnable
            )

            youtubeGestureHandler.postDelayed(
                youtubeGestureSettleRunnable,
                500
            )

        } catch (e: Exception) {

            Log.e(
                TAG,
                "YouTube gesture tracking error",
                e
            )

        } finally {

            source?.recycle()
        }
    }

    // ---------------------------------------------------------
    // YOUTUBE SHORTS IDENTITY SAMPLER (DIAGNOSTIC-ONLY STAGE)
    // ---------------------------------------------------------

    private val youtubeIdentityFirstSampleRunnable = Runnable {
        val first = readYouTubeShortIdentity()
        youtubeFirstSample = first

        if (first == null) {
            logYouTubeIdentityUnavailable()
            return@Runnable
        }

        // Require the same identity in a second sample before accepting it.
        youtubeSnapshotHandler.postDelayed(
            youtubeIdentitySecondSampleRunnable,
            300
        )
    }

    private val youtubeIdentitySecondSampleRunnable = Runnable {
        val first = youtubeFirstSample
        val second = readYouTubeShortIdentity()
        youtubeFirstSample = null

        if (first == null || second == null) {
            logYouTubeIdentityUnavailable()
            return@Runnable
        }

        if (first != second) {
            Log.d(TAG, "YOUTUBE IDENTITY UNSTABLE | FIRST=$first | SECOND=$second")
            return@Runnable
        }

        val previous = youtubeIdentityBaseline

        if (previous == null) {
            youtubeIdentityBaseline = second
            Log.d(TAG, "YOUTUBE IDENTITY BASELINE SET | $second")
            return@Runnable
        }

        // Count only when the YouTube Short identity actually changes.
        if (previous != second) {
            val total = DailyCounterStorage.increment(this)

            updateCounterBubble()

            Log.d(
                TAG,
                "YOUTUBE SHORT COUNTED | " +
                        "FROM=$previous | " +
                        "TO=$second | " +
                        "TOTAL=$total"
            )
            enforceDailyQuotaAfterCount()
        } else {
            Log.d(
                TAG,
                "YOUTUBE DUPLICATE IDENTITY IGNORED | IDENTITY=$second"
            )
        }

        // Always update the baseline.
        youtubeIdentityBaseline = second
    }

    private fun scheduleYouTubeIdentitySample() {
        youtubeSnapshotHandler.removeCallbacks(youtubeIdentityFirstSampleRunnable)
        youtubeSnapshotHandler.removeCallbacks(youtubeIdentitySecondSampleRunnable)
        youtubeFirstSample = null

        // Debounce bursts of accessibility events, then sample after the UI settles.
        youtubeSnapshotHandler.postDelayed(
            youtubeIdentityFirstSampleRunnable,
            450
        )
    }

    private fun readYouTubeShortIdentity(): String? {
        val root = rootInActiveWindow ?: return null
        var pageNodes: List<AccessibilityNodeInfo>? = null

        return try {
            if (root.packageName?.toString() != YOUTUBE_PACKAGE) return null

            pageNodes = root.findAccessibilityNodeInfosByViewId(
                "com.google.android.youtube:id/reel_player_page_container"
            )

            val page = pageNodes?.firstOrNull { it.isVisibleToUser } ?: return null
            val creators = linkedSetOf<String>()
            val captions = linkedSetOf<String>()
            var visited = 0

            fun walk(node: AccessibilityNodeInfo, depth: Int) {
                if (depth > 16 || visited >= 120) return
                visited++

                if (node.isVisibleToUser) {
                    val text = node.text?.toString()?.trim().orEmpty()
                    val description = node.contentDescription?.toString()?.trim().orEmpty()

                    for (value in listOf(text, description)) {
                        if (value.isBlank()) continue

                        Regex("""@[\w.]+""").findAll(value).forEach {
                            creators.add(it.value)
                        }

                        val normalized = value.replace(Regex("\\s+"), " ").trim()
                        if (
                            normalized.length in 8..220 &&
                            !normalized.startsWith("Go to channel", true) &&
                            !normalized.startsWith("Subscribe", true) &&
                            !normalized.startsWith("Like", true) &&
                            !normalized.startsWith("Share", true) &&
                            !normalized.startsWith("Remix", true) &&
                            !normalized.startsWith("Comments", true) &&
                            !normalized.startsWith("Navigate", true) &&
                            !normalized.startsWith("More", true) &&
                            !normalized.startsWith("See more", true) &&
                            !normalized.contains("videos using this sound", true) &&
                            !normalized.equals("Original audio", true)
                        ) {
                            captions.add(normalized)
                        }
                    }
                }

                for (index in 0 until node.childCount) {
                    if (visited >= 120) break
                    val child = node.getChild(index) ?: continue
                    try {
                        walk(child, depth + 1)
                    } finally {
                        child.recycle()
                    }
                }
            }

            walk(page, 0)

            val creator = creators.sorted().firstOrNull() ?: return null
            val caption = captions.sortedByDescending { it.length }.firstOrNull() ?: return null
            "$creator | $caption"
        } catch (e: Exception) {
            Log.e(TAG, "YouTube identity read error", e)
            null
        } finally {
            pageNodes?.forEach { it.recycle() }
            root.recycle()
        }
    }

    private fun logYouTubeIdentityUnavailable() {
        val now = System.currentTimeMillis()
        if (now - lastYoutubeUnavailableLogAt >= 3000) {
            lastYoutubeUnavailableLogAt = now
            Log.d(TAG, "YOUTUBE IDENTITY UNAVAILABLE | no stable creator/caption found")
        }
    }

    private fun resetYouTubeIdentityTracking(clearBaseline: Boolean) {
        youtubeSnapshotHandler.removeCallbacks(youtubeIdentityFirstSampleRunnable)
        youtubeSnapshotHandler.removeCallbacks(youtubeIdentitySecondSampleRunnable)
        youtubeFirstSample = null
        if (clearBaseline) youtubeIdentityBaseline = null
    }

    private fun resetYouTubeGestureTracking() {

        youtubeGestureHandler.removeCallbacks(
            youtubeGestureSettleRunnable
        )

        youtubeGesturePending = false
        youtubeGestureMaxScroll = 0
    }

    // ---------------------------------------------------------
    // VISIBLE VIEW DETECTION
    // ---------------------------------------------------------

    private fun hasVisibleViewId(
        root: AccessibilityNodeInfo,
        viewId: String
    ): Boolean {

        val nodes =
            root.findAccessibilityNodeInfosByViewId(viewId)

        val found = nodes?.any { node ->

            val bounds = Rect()

            node.getBoundsInScreen(bounds)

            node.isVisibleToUser && !bounds.isEmpty

        } == true

        nodes?.forEach {
            it.recycle()
        }

        return found
    }

    // ---------------------------------------------------------
    // YOUTUBE SHORTS DETECTION
    // ---------------------------------------------------------

    private fun detectYouTube(
        root: AccessibilityNodeInfo
    ): String {

        val hasReelRecycler = hasVisibleViewId(
            root,
            "com.google.android.youtube:id/reel_recycler"
        )

        val hasReelPage = hasVisibleViewId(
            root,
            "com.google.android.youtube:id/reel_player_page_container"
        )

        return if (
            hasReelRecycler && hasReelPage
        ) {
            "YOUTUBE_SHORTS"
        } else {
            "YOUTUBE_NORMAL"
        }
    }

    // ---------------------------------------------------------
    // INSTAGRAM REELS DETECTION
    // ---------------------------------------------------------

    private fun detectInstagram(
        root: AccessibilityNodeInfo
    ): String {

        val hasClipsPager = hasVisibleViewId(
            root,
            "com.instagram.android:id/clips_viewer_view_pager"
        )

        val hasClipsMedia = hasVisibleViewId(
            root,
            "com.instagram.android:id/clips_media_component"
        )

        val hasClipsVideo = hasVisibleViewId(
            root,
            "com.instagram.android:id/clips_video_container"
        )

        return if (
            hasClipsPager &&
            hasClipsMedia &&
            hasClipsVideo
        ) {
            "INSTAGRAM_REELS"
        } else {
            "INSTAGRAM_NORMAL"
        }
    }

    // ---------------------------------------------------------
    // DETECTION STATE LOGGING
    // ---------------------------------------------------------

    private fun updateDetectedState(currentState: String) {

        if (currentState == lastDetectedState) return

        lastDetectedState = currentState

        when (currentState) {

            "YOUTUBE_SHORTS" ->
                Log.d(TAG, "YOUTUBE SHORTS DETECTED")

            "YOUTUBE_NORMAL" ->
                Log.d(TAG, "YouTube - Normal screen")

            "INSTAGRAM_REELS" ->
                Log.d(TAG, "INSTAGRAM REELS DETECTED")

            "INSTAGRAM_NORMAL" ->
                Log.d(TAG, "Instagram - Normal screen")
        }
    }

    // ---------------------------------------------------------
    // VIDEO SNAPSHOT DIAGNOSTICS
    // ---------------------------------------------------------

    private fun inspectVideoSnapshot(
        root: AccessibilityNodeInfo,
        platform: String
    ) {

        val entries = mutableListOf<String>()
        val creators = mutableSetOf<String>()
        val captions = mutableSetOf<String>()

        fun traverse(
            node: AccessibilityNodeInfo,
            depth: Int
        ) {

            if (
                depth > 18 ||
                entries.size >= 100
            ) return

            if (node.isVisibleToUser) {

                val text =
                    node.text?.toString()?.trim().orEmpty()

                val description =
                    node.contentDescription
                        ?.toString()
                        ?.trim()
                        .orEmpty()

                val values = listOf(text, description)
                    .filter { it.isNotBlank() }

                values.forEach { value ->

                    // Identify creator username.
                    val creatorMatch = Regex(
                        """@[\w.]+"""
                    ).find(value)

                    if (creatorMatch != null) {
                        creators.add(creatorMatch.value)
                    }

                    // Collect possible video captions.
                    if (
                        value.length >= 30 &&
                        !value.startsWith("Go to channel") &&
                        !value.startsWith("Subscribe to") &&
                        !value.startsWith("like this video") &&
                        !value.startsWith("View ") &&
                        !value.startsWith("Share") &&
                        !value.startsWith("Remix") &&
                        !value.startsWith("See more") &&
                        !value.startsWith("Navigate") &&
                        !value.startsWith("Add ")
                    ) {
                        captions.add(value)
                    }
                }

                if (
                    values.isNotEmpty() &&
                    entries.size < 100
                ) {

                    entries.add(
                        "TEXT=$text | DESC=$description"
                    )
                }
            }

            for (i in 0 until node.childCount) {

                if (entries.size >= 100) break

                val child = node.getChild(i) ?: continue

                try {

                    traverse(child, depth + 1)

                } finally {

                    child.recycle()
                }
            }
        }

        traverse(root, 0)

        if (platform == "YOUTUBE") {

            val creator =
                creators.firstOrNull() ?: "UNKNOWN"

            val caption =
                captions.firstOrNull() ?: "UNKNOWN"

            val identity = "$creator | $caption"

            if (identity == lastVideoSnapshot) return

            lastVideoSnapshot = identity

            Log.d(
                TAG,
                "========== YOUTUBE VIDEO IDENTITY =========="
            )

            Log.d(TAG, "CREATOR: $creator")
            Log.d(TAG, "CAPTION: $caption")

            Log.d(
                TAG,
                "============================================"
            )

        } else {

            // Keep existing Instagram diagnostics.
            val snapshot = entries.joinToString("\n")

            if (snapshot.isBlank()) return
            if (snapshot == lastVideoSnapshot) return

            lastVideoSnapshot = snapshot

            Log.d(
                TAG,
                "========== INSTAGRAM VIDEO SNAPSHOT =========="
            )

            entries.forEach {
                Log.d(TAG, it)
            }

            Log.d(
                TAG,
                "========== END INSTAGRAM SNAPSHOT =========="
            )
        }
    }

    private fun isOutsideAllowedHours(): Boolean {
        val commitment = CommitmentStorage.getActive(this)
            ?: return false

        val currentHour = Calendar.getInstance()
            .get(Calendar.HOUR_OF_DAY)

        return currentHour < commitment.startHour ||
                currentHour >= commitment.endHour
    }

    private fun enforceDailyQuotaAfterCount() {
        val commitment = CommitmentStorage.getActive(this) ?: return
        if (DailyCounterStorage.getCount(this) < commitment.dailyLimit) return
        if (restrictionTriggered) return

        restrictionTriggered = true
        Log.d(TAG, "DAILY VIDEO LIMIT REACHED | LIMIT=${commitment.dailyLimit}")
        resetYouTubeGestureTracking()
        resetYouTubeIdentityTracking(clearBaseline = true)
        performGlobalAction(GLOBAL_ACTION_BACK)
        scheduleRestrictionRetry()
    }

    private fun isRestrictedShortFormViewerVisible(): Boolean? {
        val commitment = CommitmentStorage.getActive(this) ?: return false
        val quotaReached = DailyCounterStorage.getCount(this) >= commitment.dailyLimit
        if (!quotaReached && !isOutsideAllowedHours()) return false

        val root = rootInActiveWindow ?: return null
        return try {
            when (root.packageName?.toString()) {
                INSTAGRAM_PACKAGE ->
                    hasVisibleViewId(root, "com.instagram.android:id/clips_viewer_view_pager") ||
                            detectInstagram(root) == "INSTAGRAM_REELS"
                YOUTUBE_PACKAGE -> detectYouTube(root) == "YOUTUBE_SHORTS"
                else -> false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Restriction retry detection error", e)
            null
        } finally {
            root.recycle()
        }
    }

    // ---------------------------------------------------------
    // MAIN ACCESSIBILITY EVENT HANDLER
    // ---------------------------------------------------------

    override fun onAccessibilityEvent(event: AccessibilityEvent) {

        logScrollDiagnostics(event)

        val packageName =
            event.packageName?.toString() ?: return

        // Ignore unrelated apps.
        if (
            packageName != YOUTUBE_PACKAGE &&
            packageName != INSTAGRAM_PACKAGE
        ) {

            if (
                lastDetectedState == "INSTAGRAM_REELS" ||
                lastDetectedState == "INSTAGRAM_NORMAL"
            ) {

                Log.d(TAG, "Instagram Closed or left")
            }

            lastDetectedState = null

            lastVideoSnapshot = null

            lastInstagramReelIndex = null

            hideCounterBubble()

            bubbleHandler.removeCallbacks(trackingGraceRunnable)
            cancelRestrictionRetry()
            restrictionTriggered = false
            resetYouTubeGestureTracking()
            resetYouTubeIdentityTracking(clearBaseline = true)

            return
        }

        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastContentDetectionAt < CONTENT_EVENT_DEBOUNCE_MS) return
            lastContentDetectionAt = now
        }

        val rootNode = rootInActiveWindow ?: return

        try {

            val activePackage =
                rootNode.packageName?.toString()

            if (activePackage != packageName) {
                return
            }

            val currentState = when (packageName) {

                YOUTUBE_PACKAGE ->
                    detectYouTube(rootNode)

                INSTAGRAM_PACKAGE ->
                    detectInstagram(rootNode)

                else -> return
            }

            updateDetectedState(currentState)

            val isShortFormContent =
                currentState == "INSTAGRAM_REELS" ||
                        currentState == "YOUTUBE_SHORTS"

            // Instagram's media/video nodes disappear during transitions even while
            // its Reel pager remains visible. Preserve tracking continuity from the
            // pager, but keep restriction decisions tied to isShortFormContent.
            val isInstagramReelPagerVisible =
                packageName == INSTAGRAM_PACKAGE &&
                        hasVisibleViewId(
                            rootNode,
                            "com.instagram.android:id/clips_viewer_view_pager"
                        )

            if (isShortFormContent || isInstagramReelPagerVisible) {
                bubbleHandler.removeCallbacks(trackingGraceRunnable)
            } else {
                scheduleTrackingReset()
            }

            val isShortFormViewer =
                isShortFormContent || isInstagramReelPagerVisible

            val shouldShowCounterBubble = isShortFormViewer

            if (shouldShowCounterBubble) {
                cancelBubbleHide()
                if (counterBubble == null) showCounterBubble()
            } else if (counterBubble != null) {
                hideCounterBubble()
            }

            // The visible Instagram Reel pager is also a positive viewer signal
            // during brief gaps in the other accessibility nodes.
            val commitment = CommitmentStorage.getActive(this)
            val dailyLimitReached = commitment != null &&
                    DailyCounterStorage.getCount(this) >= commitment.dailyLimit
            val outsideAllowedHours = isOutsideAllowedHours()

            if (isShortFormViewer && (outsideAllowedHours || dailyLimitReached)) {
                if (!restrictionTriggered) {
                    restrictionTriggered = true

                    if (dailyLimitReached) {
                        Log.d(TAG, "DAILY VIDEO LIMIT REACHED | LIMIT=${commitment.dailyLimit}")
                    } else {
                        Log.d(TAG, "VIEWING TIME RESTRICTED")
                    }

                    resetYouTubeGestureTracking()
                    resetYouTubeIdentityTracking(clearBaseline = true)
                    performGlobalAction(GLOBAL_ACTION_BACK)
                }

                scheduleRestrictionRetry()
                return
            } else {
                cancelRestrictionRetry()
                restrictionTriggered = false
            }

            // Count Reel pager transitions even if other Instagram nodes make the
            // broader screen detector temporarily report a normal screen.
            if (isInstagramReelPagerVisible) {
                trackInstagramReelScroll(event)
            }

            // YouTube gesture detector.
            if (currentState == "YOUTUBE_SHORTS") {

                trackYouTubeScrollGesture(event)

            }

            // Inspect content only while a short-form viewer is active.
            when (currentState) {

                "YOUTUBE_SHORTS" -> {
                    // Debounced, two-sample identity check. Diagnostic only:
                    // this does not increment DailyCounterStorage yet.
                    if (
                        event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED ||
                        event.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ||
                        event.eventType == AccessibilityEvent.TYPE_VIEW_SELECTED ||
                        event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                    ) {
                        scheduleYouTubeIdentitySample()
                    }
                }

                "INSTAGRAM_REELS" -> {
                    if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
                        inspectVideoSnapshot(rootNode, "INSTAGRAM")
                    }
                }

                else -> {
                    lastVideoSnapshot = null
                }
            }

        } catch (e: Exception) {

            Log.e(
                TAG,
                "Detection error: ${e.message}",
                e
            )

        } finally {

            rootNode.recycle()
        }
    }

    // ---------------------------------------------------------
    // SERVICE INTERRUPTED
    // ---------------------------------------------------------

    override fun onInterrupt() {

        Log.d(TAG, "Accessibility Service interrupted")

        lastInstagramReelIndex = null

        bubbleHandler.removeCallbacks(trackingGraceRunnable)
        cancelRestrictionRetry()
        restrictionTriggered = false
        resetYouTubeGestureTracking()
        resetYouTubeIdentityTracking(clearBaseline = true)

        lastDetectedState = null
        lastVideoSnapshot = null
        hideCounterBubble()
    }
}
