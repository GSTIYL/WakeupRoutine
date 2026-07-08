package com.wakeupapp.routine

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat

// 취침~기상~루틴 항목 전체를 하나의 세로 눈금자로 표시.
//
// 동작 원리 (단순화):
// - 드래그하는 동안에는 오직 화면(미리보기)만 움직이고, 실제 저장은 절대 하지 않음.
// - 손가락을 떼는 순간에만 onSeek 콜백을 딱 1번 호출해서 그 값을 적용함.
// 이렇게 하면 드래그 중 반복 저장으로 인한 방향 꼬임/불안정 문제가 근본적으로 없어짐.
class RoutineTrackView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var totalMinutes: Int = 60
    private var sleepMinutes: Int = 0
    private var itemLabels: List<String> = emptyList()
    private var itemBoundaries: List<Int> = emptyList()
    private var elapsedMinutes: Float = 0f   // 실제(서버 기준) 진행 상태

    private var previewMinute: Int? = null   // 드래그 중 미리보기 값 (저장 전)
    private var downY: Float = 0f
    private var dragStarted = false
    private val touchSlop = android.view.ViewConfiguration.get(context).scaledTouchSlop.toFloat()

    private val density = resources.displayMetrics.density
    private val cornerRadius = 12f * density

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.card_border)
    }
    private val sleepFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.violet_start)
    }
    private val itemFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.gold_end)
    }
    private val previewFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_main)
        alpha = 140
    }
    private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.bg_black)
        strokeWidth = 1.5f * density
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_muted)
        strokeWidth = 1.5f * density
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_main)
        textAlign = Paint.Align.CENTER
        textSize = 11f * resources.displayMetrics.scaledDensity
        isFakeBoldText = true
    }
    private val previewLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_main)
        strokeWidth = 2.5f * density
    }
    private val previewTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_main)
        textAlign = Paint.Align.CENTER
        textSize = 12f * resources.displayMetrics.scaledDensity
        isFakeBoldText = true
    }

    /** 손을 뗀 순간, 최종 확정된 분(minute) 값 1번만 전달 */
    var onSeek: ((minute: Int) -> Unit)? = null

    fun setModel(sleepMin: Int, items: List<RoutineItem>, elapsedMin: Float) {
        sleepMinutes = sleepMin.coerceAtLeast(0)
        val boundaries = mutableListOf<Int>()
        var cum = 0
        for (item in items) {
            cum += item.offsetMin
            boundaries.add(cum)
        }
        itemBoundaries = boundaries
        itemLabels = items.map { it.label }
        totalMinutes = (sleepMinutes + cum).coerceAtLeast(1)
        elapsedMinutes = elapsedMin.coerceIn(0f, totalMinutes.toFloat())
        invalidate()
    }

    private fun pxPerMinute(): Float {
        val h = height.toFloat()
        if (h <= 0f || totalMinutes <= 0) return 1f
        return h / totalMinutes
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val ppm = pxPerMinute()
        val rect = RectF(0f, 0f, w, h)

        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, bgPaint)

        canvas.save()
        val clipPath = Path().apply { addRoundRect(rect, cornerRadius, cornerRadius, Path.Direction.CW) }
        canvas.clipPath(clipPath)

        val preview = previewMinute
        if (preview != null) {
            // 드래그 중: 미리보기 값 그대로 채워서 보여줌 (손가락 위치 = 채워지는 위치)
            canvas.drawRect(0f, 0f, w, preview * ppm, previewFillPaint)
        } else {
            val sleepY = sleepMinutes * ppm
            val sleepElapsed = elapsedMinutes.coerceAtMost(sleepMinutes.toFloat())
            if (sleepElapsed > 0) {
                canvas.drawRect(0f, 0f, w, sleepElapsed * ppm, sleepFillPaint)
            }
            if (elapsedMinutes > sleepMinutes) {
                val itemElapsed = elapsedMinutes - sleepMinutes
                canvas.drawRect(0f, sleepY, w, sleepY + itemElapsed * ppm, itemFillPaint)
            }
        }
        canvas.restore()

        if (sleepMinutes > 0 && itemBoundaries.isNotEmpty()) {
            canvas.drawLine(0f, sleepMinutes * ppm, w, sleepMinutes * ppm, dividerPaint)
        }
        for (b in itemBoundaries.dropLast(1)) {
            val y = (sleepMinutes + b) * ppm
            canvas.drawLine(0f, y, w, y, dividerPaint)
        }

        var hourMin = 60
        while (hourMin < totalMinutes) {
            val y = hourMin * ppm
            canvas.drawLine(0f, y, 7f * density, y, tickPaint)
            hourMin += 60
        }

        if (sleepMinutes > 0) {
            drawCenteredLabel(canvas, "취침", 0f, sleepMinutes * ppm, w)
        }
        var prevBoundary = 0
        for (i in itemBoundaries.indices) {
            val startY = (sleepMinutes + prevBoundary) * ppm
            val endY = (sleepMinutes + itemBoundaries[i]) * ppm
            drawCenteredLabel(canvas, itemLabels.getOrElse(i) { "" }, startY, endY, w)
            prevBoundary = itemBoundaries[i]
        }

        // 드래그 중 위치 표시선 + 값 텍스트
        if (preview != null) {
            val y = preview * ppm
            canvas.drawLine(0f, y, w, y, previewLinePaint)
            val label = formatMinuteLabel(preview)
            val textY = if (y > 24f * density) y - 8f * density else y + 20f * density
            canvas.drawText(label, w / 2f, textY, previewTextPaint)
        }
    }

    private fun formatMinuteLabel(min: Int): String {
        val h = min / 60
        val m = min % 60
        return if (h > 0) "${h}시간 ${m}분" else "${m}분"
    }

    private fun drawCenteredLabel(canvas: Canvas, text: String, startY: Float, endY: Float, w: Float) {
        if (text.isBlank()) return
        val zoneHeight = endY - startY
        val fm = labelPaint.fontMetrics
        val textHeight = fm.descent - fm.ascent
        if (zoneHeight < textHeight * 1.3f) return

        val maxWidth = w - 12f * density
        val displayText = truncateToWidth(text, maxWidth)
        val centerY = startY + zoneHeight / 2f
        val baselineY = centerY - (fm.descent + fm.ascent) / 2f
        canvas.drawText(displayText, w / 2f, baselineY, labelPaint)
    }

    private fun truncateToWidth(text: String, maxWidth: Float): String {
        if (labelPaint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 0 && labelPaint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return if (end <= 0) "" else text.substring(0, end) + "…"
    }

    private fun yToMinute(y: Float): Int {
        val clampedY = y.coerceIn(0f, height.toFloat())
        val ppm = pxPerMinute()
        return (clampedY / ppm).toInt().coerceIn(0, totalMinutes)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                downY = event.y
                dragStarted = false
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragStarted) {
                    if (kotlin.math.abs(event.y - downY) < touchSlop) return true
                    dragStarted = true
                }
                previewMinute = yToMinute(event.y)
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (dragStarted) {
                    val minute = yToMinute(event.y)
                    previewMinute = null
                    invalidate()
                    onSeek?.invoke(minute)
                } else {
                    previewMinute = null
                    invalidate()
                }
                dragStarted = false
                parent?.requestDisallowInterceptTouchEvent(false)
                performClick()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                dragStarted = false
                previewMinute = null
                invalidate()
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
