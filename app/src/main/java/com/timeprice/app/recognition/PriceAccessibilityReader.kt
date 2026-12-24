package com.timeprice.app.recognition

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityManager
import com.timeprice.app.domain.parser.AccessibilityPriceLineAssembler
import com.timeprice.app.domain.parser.Bounds
import com.timeprice.app.domain.parser.OcrBlock
import com.timeprice.app.domain.parser.PriceParser
import com.timeprice.app.domain.recognition.AccessibilitySnapshotPolicy

/**
 * Optional, local source of already-rendered price text. Used only after the
 * user explicitly enables this service in Android settings, so an opaque time
 * block can stay accurate without uncovering the original price.
 *
 * It does not perform gestures, read editable fields, or upload anything.
 */
class PriceAccessibilityReader : AccessibilityService() {
    private val refreshHandler = Handler(Looper.getMainLooper())

    private val refreshRunnable = object : Runnable {
        override fun run() {
            if (!connected) return
            refreshFromRoot(latest?.packageName.orEmpty(), 0)
            refreshHandler.postDelayed(this, REFRESH_INTERVAL_MS)
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!connected) return
        val packageName = event?.packageName?.toString().orEmpty()
        if (packageName.isEmpty() || packageName == applicationContext.packageName) return
        refreshFromRoot(packageName, event?.eventType ?: 0)
    }

    override fun onInterrupt() = Unit

    override fun onServiceConnected() {
        super.onServiceConnected()
        connected = true
        attachedAt = System.currentTimeMillis()
        latest = null
        refreshHandler.removeCallbacks(refreshRunnable)
        refreshHandler.postDelayed(refreshRunnable, REFRESH_INTERVAL_MS)
    }

    override fun onDestroy() {
        connected = false
        latest = null
        refreshHandler.removeCallbacks(refreshRunnable)
        super.onDestroy()
    }

    private fun refreshFromRoot(packageNameHint: String, eventType: Int) {
        if (!connected) return
        val now = System.currentTimeMillis()
        val root = runCatching { rootInActiveWindow }.getOrNull()
        if (root == null) {
            if (packageNameHint.isNotEmpty()) latest = Snapshot(packageNameHint, emptyList(), now, eventType)
            return
        }
        val packageName = root.packageName?.toString().orEmpty()
        if (packageName.isEmpty() || packageName == applicationContext.packageName) return
        if (packageNameHint.isNotEmpty() && packageName != packageNameHint) {
            latest = Snapshot(packageName, emptyList(), now, eventType)
            return
        }
        val raw = mutableListOf<OcrBlock>()
        runCatching { collect(root, raw, depth = 0) }
        latest = Snapshot(packageName, AccessibilityPriceLineAssembler.assemble(raw), now, eventType)
    }

    private fun collect(node: AccessibilityNodeInfo, output: MutableList<OcrBlock>, depth: Int) {
        if (depth > MAX_DEPTH || output.size >= MAX_NODES) return
        val editable = runCatching { node.isEditable }.getOrDefault(false)
        val password = runCatching { node.isPassword }.getOrDefault(false)
        val className = node.className?.toString().orEmpty()
        val sensitive = className.contains("EditText", ignoreCase = true) ||
            className.contains("Password", ignoreCase = true) || className.contains("WebView", ignoreCase = true)
        if (!editable && !password && !sensitive) {
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val visible = runCatching { node.isVisibleToUser }.getOrDefault(false)
            if (visible) {
                val value = when {
                    looksLikePriceNode(text) -> text
                    looksLikePriceNode(desc) -> desc
                    else -> ""
                }
                if (value.isNotEmpty()) {
                    val rect = android.graphics.Rect()
                    if (runCatching { node.getBoundsInScreen(rect) }.isSuccess && !rect.isEmpty) {
                        output += OcrBlock(value, Bounds(rect.left, rect.top, rect.right, rect.bottom))
                    }
                }
            }
        }
        val count = runCatching { node.childCount }.getOrDefault(0).coerceAtMost(MAX_CHILDREN)
        for (i in 0 until count) {
            val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
            collect(child, output, depth + 1)
        }
    }

    private fun looksLikePriceNode(value: String): Boolean {
        if (value.isEmpty() || value.length > MAX_TEXT || value.contains('\n')) return false
        if (PriceParser.standaloneLabelKind(value) != null) return true
        if (PRICE_HINT.containsMatchIn(value) && DIGIT.containsMatchIn(value)) return true
        if (CURRENCY_ONLY.matches(value.trim())) return true
        // Bare numeric siblings are collected only so the assembler can pair
        // them with an adjacent explicit price label. Long IDs are rejected.
        val digits = value.count { it.isDigit() }
        return digits in 1..9 && BARE_NUMBER.matches(value.trim())
    }

    data class Snapshot(val packageName: String, val blocks: List<OcrBlock>, val at: Long, val eventType: Int = 0)

    companion object {
        @Volatile private var connected = false
        @Volatile private var latest: Snapshot? = null
        @Volatile private var attachedAt = 0L

        const val DEFAULT_MAX_AGE_MS = 2500L
        const val REFRESH_INTERVAL_MS = 1000L

        fun isConnected(): Boolean = connected

        /** Standard public API: tells UI whether the user enabled this service. */
        fun isEnabled(context: Context): Boolean {
            val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager ?: return false
            return runCatching {
                @Suppress("DEPRECATION")
                manager.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                    .any { info ->
                        val serviceInfo = info.resolveInfo?.serviceInfo ?: return@any false
                        serviceInfo.packageName == context.packageName &&
                            serviceInfo.name.endsWith("PriceAccessibilityReader")
                    }
            }.getOrDefault(false)
        }
        /** A missing event stream must not keep an expired price alive forever. */
        fun snapshot(maxAgeMs: Long = DEFAULT_MAX_AGE_MS): Snapshot? {
            if (!connected) return null
            val s = latest ?: return null
            if (!AccessibilitySnapshotPolicy.isFresh(attachedAt, s.at, System.currentTimeMillis(), maxAgeMs)) return null
            return s
        }
        fun clear() { latest = null }

        private const val MAX_DEPTH = 20
        private const val MAX_NODES = 500
        private const val MAX_CHILDREN = 80
        private const val MAX_TEXT = 100
        private val DIGIT = Regex("[0-9]")
        private val BARE_NUMBER = Regex("^(?:[0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?:\\.[0-9]{1,2})?$")
        private val CURRENCY_ONLY = Regex("^(?:¥|￥|CN¥|CNY|RMB)$", RegexOption.IGNORE_CASE)
        private val PRICE_HINT = Regex("(?:¥|￥|CN¥|CNY|RMB|到手价|活动价|现价|售价|券后|会员价|价格|原价|划线价|运费|优惠券|优惠价|促销价|特价|元|块)", RegexOption.IGNORE_CASE)
    }
}

