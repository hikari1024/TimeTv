package com.koreplay.tv.ui.widgets
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.koreplay.tv.R
import com.koreplay.tv.ui.asFocusCard
import com.koreplay.tv.ui.dp

/** 遥控器方向键可操作的屏幕键盘，用于搜索与设置项输入 */
class TvKeyboardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private val display: TextView
    private val hintView: TextView
    private val rowsContainer: LinearLayout
    private var mode = Mode.LOWER
    private var builder = StringBuilder()
    var onTextChange: ((String) -> Unit)? = null
    var onSubmit: ((String) -> Unit)? = null
    /** 敏感输入（如 API Key）时可只显示圆点，避免大屏泄露 */
    var maskInput: Boolean = false

    private enum class Mode { LOWER, UPPER, NUMBER, SYMBOL }

    init {
        orientation = VERTICAL
        setPadding(context.dp(12f), context.dp(12f), context.dp(12f), context.dp(12f))
        background = GradientDrawable().apply {
            setColor(Color.parseColor("#161922"))
            cornerRadius = context.dp(12f).toFloat()
            setStroke(1, Color.parseColor("#2A2F3D"))
        }

        display = TextView(context).apply {
            textSize = 20f
            setTextColor(Color.WHITE)
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(context.dp(14f), context.dp(10f), context.dp(14f), context.dp(10f))
            setSingleLine(true)
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        addView(display, LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        hintView = TextView(context).apply {
            textSize = 12f
            setTextColor(Color.parseColor("#8A93A6"))
            setPadding(context.dp(14f), 0, context.dp(14f), context.dp(10f))
            setText(R.string.hint_keyboard)
        }
        addView(hintView, LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        rowsContainer = LinearLayout(context).apply { orientation = VERTICAL }
        addView(rowsContainer, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        renderKeys()
    }

    fun setText(value: String) {
        builder.clear()
        builder.append(value)
        refreshDisplay()
    }

    fun text(): String = builder.toString()

    fun handlePhysicalKey(keyCode: Int): Boolean {
        if (keyCode == KeyEvent.KEYCODE_DEL) {
            deleteLast(); return true
        }
        if (keyCode == KeyEvent.KEYCODE_ENTER) {
            onSubmit?.invoke(builder.toString()); return true
        }
        val mapped = when (keyCode) {
            in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z -> ('a' + (keyCode - KeyEvent.KEYCODE_A)).toString()
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> ('0' + (keyCode - KeyEvent.KEYCODE_0)).toString()
            KeyEvent.KEYCODE_SPACE -> " "
            KeyEvent.KEYCODE_PERIOD -> "."
            KeyEvent.KEYCODE_COMMA -> ","
            KeyEvent.KEYCODE_MINUS -> "-"
            KeyEvent.KEYCODE_SLASH -> "/"
            KeyEvent.KEYCODE_AT -> "@"
            else -> null
        }
        if (mapped != null) {
            builder.append(mapped); refreshDisplay(); return true
        }
        return false
    }

    private fun refreshDisplay() {
        display.text = when {
            builder.isEmpty() -> "…"
            maskInput -> "•".repeat(builder.length)
            else -> builder.toString()
        }
        onTextChange?.invoke(builder.toString())
    }

    private fun insert(s: String) {
        builder.append(s)
        refreshDisplay()
    }

    private fun deleteLast() {
        if (builder.isNotEmpty()) {
            builder.deleteCharAt(builder.length - 1)
            refreshDisplay()
        }
    }

    private fun renderKeys() {
        rowsContainer.removeAllViews()
        val rows: List<List<Pair<String, (() -> Unit)?>>> = when (mode) {
            Mode.LOWER -> listOf(
                "qwertyuiop".map { it.toString() to null },
                "asdfghjkl".map { it.toString() to null },
                "zxcvbnm,.".map { it.toString() to null },
                specialRow("ABC", Mode.UPPER, "123", Mode.NUMBER)
            )
            Mode.UPPER -> listOf(
                "QWERTYUIOP".map { it.toString() to null },
                "ASDFGHJKL".map { it.toString() to null },
                "ZXCVBNM,.".map { it.toString() to null },
                specialRow("abc", Mode.LOWER, "123", Mode.NUMBER)
            )
            Mode.NUMBER -> listOf(
                "1234567890".map { it.toString() to null },
                "-/:;@&_#%+".map { it.toString() to null },
                "()[]!*'\"?".map { it.toString() to null },
                specialRow("ABC", Mode.LOWER, "#+=", Mode.SYMBOL)
            )
            Mode.SYMBOL -> listOf(
                "~^|\\<>{}$".map { it.toString() to null },
                "€£¥©®™°±×÷".map { it.toString() to null },
                "._-=+/?!#@".map { it.toString() to null },
                specialRow("ABC", Mode.LOWER, "123", Mode.NUMBER)
            )
        }

        val keyViews = mutableListOf<List<View>>()
        rows.forEach { row ->
            val rowLayout = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, context.dp(4f), 0, 0)
            }
            val views = mutableListOf<View>()
            row.forEach { (label, action) ->
                val key = TextView(context).apply {
                    text = label
                    gravity = Gravity.CENTER
                    textSize = if (label.length > 2) 14f else 18f
                    setTextColor(Color.WHITE)
                    setTypeface(null, android.graphics.Typeface.BOLD)
                    background = GradientDrawable().apply {
                        setColor(when (label) {
                            "OK" -> Color.parseColor("#E50914")
                            "DEL", "SPACE", "CLEAR" -> Color.parseColor("#2A3040")
                            else -> Color.parseColor("#1E2330")
                        })
                        cornerRadius = context.dp(8f).toFloat()
                        setStroke(1, Color.parseColor("#343B4D"))
                    }
                    isFocusable = true
                    asFocusCard(1.08f)
                    setOnClickListener {
                        when (label) {
                            "DEL" -> deleteLast()
                            "CLEAR" -> { builder.clear(); refreshDisplay() }
                            "SPACE" -> insert(" ")
                            "OK" -> onSubmit?.invoke(builder.toString())
                            else -> action?.invoke() ?: insert(label)
                        }
                    }
                }
                val lp = LinearLayout.LayoutParams(0, context.dp(52f), 1f).apply {
                    leftMargin = context.dp(3f)
                    rightMargin = context.dp(3f)
                }
                rowLayout.addView(key, lp)
                views.add(key)
            }
            rowsContainer.addView(rowLayout, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            keyViews.add(views)
        }

        // 显式指定上下焦点，解决不同行按键数量不一致造成的焦点跳跃
        for (r in 0 until keyViews.size - 1) {
            keyViews[r].forEachIndexed { c, v ->
                v.nextFocusDownId = keyViews[r + 1][minOf(c, keyViews[r + 1].size - 1)].id
            }
            keyViews[r + 1].forEachIndexed { c, v ->
                v.nextFocusUpId = keyViews[r][minOf(c, keyViews[r].size - 1)].id
            }
        }
    }

    private fun specialRow(
        alphaLabel: String,
        alphaMode: Mode,
        numLabel: String,
        numMode: Mode
    ): List<Pair<String, (() -> Unit)?>> = listOf(
        alphaLabel to { mode = alphaMode; renderKeys() },
        numLabel to { mode = numMode; renderKeys() },
        "SPACE" to null,
        "DEL" to null,
        "OK" to null
    )
}
