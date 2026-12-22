package com.timeprice.app.recognition

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.timeprice.app.domain.parser.Bounds
import com.timeprice.app.domain.parser.OcrBlock

/**
 * Optional, local source of already-rendered price text. Used only after the
 * user explicitly enables this service in Android settings, so an opaque time
 * block can stay accurate without uncovering the original price.
 *
 * It does not perform gestures, read editable fields, or upload anything.
 */
class PriceAccessibilityReader : AccessibilityService() {
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!connected) return
        val packageName = event?.packageName?.toString().orEmpty()
        if (packageName.isEmpty() || packageName == applicationContext.packageName) return
        val root = runCatching { rootInActiveWindow }.getOrNull()
        if (root == null) {
            latest = Snapshot(packageName, emptyList(), System.currentTimeMillis(), event?.eventType ?: 0)
            return
        }
        if (root.packageName?.toString() != packageName) return
        val blocks = mutableListOf<OcrBlock>()
        runCatching { collect(root, blocks, depth = 0) }
        latest = Snapshot(packageName, blocks, System.currentTimeMillis(), event?.eventType ?: 0)
    }

    override fun onInterrupt() = Unit

    override fun onServiceConnected() {
        super.onServiceConnected()
        connected = true
        attachedAt = System.currentTimeMillis()
        latest = null
    }

    override fun onDestroy() {
        connected = false
        latest = null
        super.onDestroy()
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
                    looksLikePrice(text) -> text
                    looksLikePrice(desc) -> desc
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

    private fun looksLikePrice(value: String): Boolean {
        if (value.isEmpty() || value.length > MAX_TEXT || value.contains('\n')) return false
        return PRICE_HINT.containsMatchIn(value) && DIGIT.containsMatchIn(value)
    }

    data class Snapshot(val packageName: String, val blocks: List<OcrBlock>, val at: Long, val eventType: Int = 0)

    companion object {
        @Volatile private var connected = false
        @Volatile private var latest: Snapshot? = null
        @Volatile private var attachedAt = 0L

        fun isConnected(): Boolean = connected
        fun snapshot(maxAgeMs: Long = 0L): Snapshot? {
            if (!connected) return null
            val s = latest ?: return null
            // A static shopping page may emit no new accessibility events. Its
            // last confirmed price remains valid until the package/window
            // changes; we only drop snapshots from a previous service session.
            return s.takeIf { it.at >= attachedAt && s.at > 0L }
        }
        fun clear() { latest = null }

        private const val MAX_DEPTH = 20
        private const val MAX_NODES = 500
        private const val MAX_CHILDREN = 80
        private const val MAX_TEXT = 100
        private val DIGIT = Regex("[0-9]")
        private val PRICE_HINT = Regex("(?:¥|￥|到手价|活动价|现价|售价|券后|会员价|价格|元|块)")
    }
}

