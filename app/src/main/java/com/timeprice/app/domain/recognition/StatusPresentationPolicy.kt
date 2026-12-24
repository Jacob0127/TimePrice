package com.timeprice.app.domain.recognition

import com.timeprice.app.domain.parser.PriceCandidate
import java.math.BigDecimal

/** App-owned semantic status. The Android screen-cast indicator is not controlled here. */
enum class LiveRecognitionState {
    SEARCHING, IDENTIFIED, UNAVAILABLE, AMBIGUOUS, PAUSED
}

enum class StatusTone { ACTIVE, SUCCESS, QUIET, WARNING, PAUSED }

data class StatusPresentation(
    val state: LiveRecognitionState,
    val label: String,
    val detail: String?,
    val tone: StatusTone
)

/**
 * Converts recognition results into short, truthful app status text. A result
 * is not replaced with "searching" while the next frame is merely being read:
 * the caller decides when a confirmed result has actually left the screen.
 */
object StatusPresentationPolicy {
    fun searching(hasConfirmedResult: Boolean, hasPriceCandidate: Boolean, cached: Boolean): StatusPresentation =
        when {
            hasConfirmedResult -> StatusPresentation(LiveRecognitionState.IDENTIFIED, "已转换", null, StatusTone.SUCCESS)
            cached -> StatusPresentation(LiveRecognitionState.IDENTIFIED, "已转换", null, StatusTone.SUCCESS)
            hasPriceCandidate -> StatusPresentation(LiveRecognitionState.SEARCHING, "确认价格中", null, StatusTone.ACTIVE)
            else -> StatusPresentation(LiveRecognitionState.SEARCHING, "正在识别", null, StatusTone.ACTIVE)
        }

    fun identified(formattedWork: String, fromCache: Boolean = false): StatusPresentation =
        StatusPresentation(
            state = LiveRecognitionState.IDENTIFIED,
            label = "已转换",
            detail = formattedWork,
            tone = StatusTone.SUCCESS
        )

    fun unavailable(): StatusPresentation =
        StatusPresentation(LiveRecognitionState.UNAVAILABLE, "未识别到价格", null, StatusTone.QUIET)

    fun conflict(): StatusPresentation =
        StatusPresentation(LiveRecognitionState.AMBIGUOUS, "多个价格待确认", null, StatusTone.WARNING)

    /** Formal ambiguity result: retain every close candidate and the reason. */
    fun conflict(candidates: List<PriceCandidate>, reason: String? = null): StatusPresentation {
        val detail = ambiguityDetail(candidates).ifBlank {
            reason?.takeIf { it.isNotBlank() } ?: "检测到多个当前售价，无法确定实付价"
        }
        return StatusPresentation(
            state = LiveRecognitionState.AMBIGUOUS,
            label = "多个价格待确认",
            detail = detail,
            tone = StatusTone.WARNING
        )
    }

    fun ambiguityDetail(candidates: List<PriceCandidate>): String {
        if (candidates.size < 2) return ""
        val listed = candidates.take(4).joinToString("、") { candidate ->
            val label = candidate.label?.takeIf { it.isNotBlank() } ?: "候选价"
            val amount = BigDecimal.valueOf(candidate.value).stripTrailingZeros().toPlainString()
            "$label ¥$amount"
        }
        val suffix = if (candidates.size > 4) "等 ${candidates.size} 个售价" else listed
        return "检测到$suffix，无法确定实付价"
    }

    fun paused(): StatusPresentation =
        StatusPresentation(LiveRecognitionState.PAUSED, "已暂停", null, StatusTone.PAUSED)

    fun accessibilityReady(): String = "已识别 · 等待可读新价"

    fun hidden(): StatusPresentation =
        StatusPresentation(LiveRecognitionState.PAUSED, "已隐藏标注", null, StatusTone.PAUSED)

    fun error(message: String): StatusPresentation =
        StatusPresentation(LiveRecognitionState.UNAVAILABLE, "识别已停止", message, StatusTone.WARNING)

    fun accessibilityPending(): StatusPresentation =
        StatusPresentation(LiveRecognitionState.SEARCHING, "等待可读价格", null, StatusTone.ACTIVE)

    fun unavailableAfterError(): StatusPresentation =
        StatusPresentation(LiveRecognitionState.UNAVAILABLE, "暂时无法识别", "稍后会自动重试", StatusTone.WARNING)

    fun notificationText(presentation: StatusPresentation): String = when (presentation.state) {
        LiveRecognitionState.IDENTIFIED -> presentation.detail?.takeIf { it.isNotBlank() }?.let { "已转换 · $it" } ?: "已转换"
        LiveRecognitionState.UNAVAILABLE -> presentation.detail ?: "未识别到价格"
        LiveRecognitionState.AMBIGUOUS -> "多个价格待确认"
        LiveRecognitionState.PAUSED -> "已暂停"
        LiveRecognitionState.SEARCHING -> presentation.label
    }
}

/** The system-shaped sentence shown by the app, not a claim that system UI was changed. */
object SystemScreenCastLimitation {
    const val CLIENT_STATUS =
        "屏幕顶部的共享/录屏胶囊与时长由当前 Android 系统显示；时价不能保证移除或改写它。应用自己的语义状态显示在悬浮球和通知中。"
}
