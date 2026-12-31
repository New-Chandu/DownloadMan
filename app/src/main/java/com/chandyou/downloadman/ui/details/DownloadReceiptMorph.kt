package com.chandyou.downloadman.ui.details

import android.content.Context
import android.text.format.Formatter
import androidx.compose.animation.core.spring
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal val ReceiptSpringOpen = spring<Float>(dampingRatio = 0.8f, stiffness = 380f)
internal val ReceiptSpringClose = spring<Float>(dampingRatio = 0.88f, stiffness = 500f)

internal data class SplitSize(val number: String, val unit: String)

data class ReceiptMorphSource(
    val id: java.util.UUID,
    val boundsInRoot: Rect,
    val fileName: String,
    val isCompleted: Boolean,
    val progressFraction: Float?,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val mimeType: String,
    val dateAdded: Long,
    val url: String
)

internal object ReceiptMorphMath {
    const val ROW_STAGGER_MS = 40L
    const val THREAD_STAGGER_MS = 15L
    const val COMPLETE_SEQUENCE_MS = 900L

    fun range(p: Float, start: Float, end: Float): Float =
        ((p - start) / (end - start)).coerceIn(0f, 1f)

    fun smoothStep(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return c * c * (3f - 2f * c)
    }

    /** 0.08 -> 0.55: row surface morphs from dark card into inverted white receipt card. */
    fun cardColorFactor(p: Float): Float = smoothStep(range(p, 0.08f, 0.55f))

    fun cardColor(p: Float, rowColor: Color, receiptColor: Color): Color =
        lerp(rowColor, receiptColor, cardColorFactor(p))

    fun lerpFloat(start: Float, end: Float, t: Float): Float = start + (end - start) * t

    fun lerpRect(start: Rect, end: Rect, t: Float): Rect = Rect(
        left = lerpFloat(start.left, end.left, t),
        top = lerpFloat(start.top, end.top, t),
        right = lerpFloat(start.right, end.right, t),
        bottom = lerpFloat(start.bottom, end.bottom, t)
    )

    /** Splits Formatter.formatFileSize(ctx, bytes) into numeric value ("143") + unit ("MB"). */
    fun splitFileSize(context: Context, bytes: Long): SplitSize {
        if (bytes < 0L) return SplitSize("—", "")
        val formatted = Formatter.formatFileSize(context, bytes).trim()
        val parts = formatted.split(Regex("\\s+"), limit = 2)
        return if (parts.size == 2) {
            SplitSize(parts[0], parts[1])
        } else {
            SplitSize(formatted, "")
        }
    }

    /** Compact count-up display formatted smoothly as bytes animate from 0 to totalBytes. */
    fun formatCountUpSize(context: Context, totalBytes: Long, progress: Float): SplitSize {
        if (totalBytes <= 0L) return splitFileSize(context, totalBytes)
        val clamped = progress.coerceIn(0f, 1f)
        val eased = 1f - (1f - clamped) * (1f - clamped) * (1f - clamped)
        val targetSplit = splitFileSize(context, totalBytes)
        val numericTarget = targetSplit.number.replace(",", "").toDoubleOrNull()
        return if (numericTarget != null) {
            val currentVal = numericTarget * eased
            val formattedNum = if (targetSplit.number.contains('.')) {
                String.format(Locale.getDefault(), "%.2f", currentVal)
            } else {
                currentVal.toLong().toString()
            }
            SplitSize(formattedNum, targetSplit.unit)
        } else {
            splitFileSize(context, (totalBytes * eased).toLong())
        }
    }

    fun formatShortDateTime(millis: Long): String {
        val fmt = SimpleDateFormat("MMM d, h:mm a", Locale.getDefault())
        return fmt.format(Date(millis))
    }

    fun fileTypeLabel(fileName: String, mimeType: String): String {
        val ext = fileName.substringAfterLast('.', "").trim()
        if (ext.isNotEmpty() && ext.length <= 6 && !ext.equals(fileName, ignoreCase = true)) {
            return ext.uppercase(Locale.getDefault())
        }
        val sub = mimeType.substringAfter('/', "").substringBefore(';').trim()
        return if (sub.isNotEmpty()) sub.uppercase(Locale.getDefault()).take(8) else "FILE"
    }

    /** Short leaf folder name (e.g. "/storage/emulated/0/Download" -> "Download"). */
    fun shortFolderName(rawPath: String): String {
        val cleaned = rawPath.trim().trimEnd('/', '\\')
        if (cleaned.isEmpty()) return "—"
        val leaf = cleaned.substringAfterLast('/').substringAfterLast('\\').substringAfterLast(':').trim()
        return leaf.ifEmpty { cleaned }
    }

    /** Short receipt-drop bounce curve (0 -> down 10dp -> up 3dp -> 0) on 0..1. */
    fun receiptDropOffsetFactor(t: Float): Float {
        val c = t.coerceIn(0f, 1f)
        return kotlin.math.sin(c * kotlin.math.PI * 2.0).toFloat() * (1f - c) * 0.9f +
            kotlin.math.sin(c * kotlin.math.PI).toFloat() * (1f - c) * 0.45f
    }
}
