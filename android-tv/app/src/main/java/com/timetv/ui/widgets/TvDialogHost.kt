package com.timetv.ui.widgets

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.timetv.R
import com.timetv.ui.asFocusCard
import com.timetv.ui.dp

/**
 * 电视端统一弹窗宿主：
 *  - 输入弹窗只有一个 EditText，聚焦后唤起系统输入法（不再内置屏幕键盘）
 *  - 弹窗显示时屏蔽底层视图焦点，方向键只在弹窗内部移动
 *  - 显式指定输入框与按钮的上下焦点映射，保证遥控器可控
 *  - 后续可在此扩展「手机扫码输入」入口（扫码后回填 EditText）
 */
class TvDialogHost(
    private val activity: Activity,
    private val root: FrameLayout
) {
    private var overlay: FrameLayout? = null
    private var input: EditText? = null
    private var statusView: TextView? = null
    private var restoreFocus: View? = null
    private val blocked = mutableListOf<Pair<ViewGroup, Int>>()

    val isShowing: Boolean get() = overlay != null

    fun showInput(
        title: String,
        hint: String,
        initial: String = "",
        password: Boolean = false,
        status: String = "",
        onSubmit: (String) -> Unit
    ) {
        dismissInternal(restore = false)
        captureFocusability()
        restoreFocus = activity.currentFocus

        val layer = FrameLayout(activity).apply {
            setBackgroundColor(Color.parseColor("#E6000000"))
            isFocusable = true
            isFocusableInTouchMode = true
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        }
        overlay = layer
        root.addView(layer, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))

        val panel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(activity.dp(32f), activity.dp(26f), activity.dp(32f), activity.dp(26f))
            background = GradientDrawable().apply {
                setColor(activity.getColor(R.color.tv_surface))
                cornerRadius = activity.dp(12f).toFloat()
            }
        }
        layer.addView(panel, FrameLayout.LayoutParams(activity.dp(940f),
            FrameLayout.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.CENTER })

        panel.addView(TextView(activity).apply {
            text = title
            textSize = 24f
            setTextColor(Color.WHITE)
            setTypeface(Typeface.DEFAULT_BOLD)
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = activity.dp(10f) })

        statusView = TextView(activity).apply {
            id = R.id.editor_status
            text = status
            textSize = 13f
            setTextColor(activity.getColor(R.color.tv_text_secondary))
            minHeight = activity.dp(28f)
        }
        panel.addView(statusView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = activity.dp(10f) })

        var masked = password
        val edit = EditText(activity).apply {
            id = R.id.editor_input
            this.hint = hint
            setHintTextColor(Color.parseColor("#7A8296"))
            setText(initial)
            setSelection(text.length)
            textSize = 19f
            setTextColor(Color.WHITE)
            setSingleLine(true)
            isFocusable = true
            isFocusableInTouchMode = true
            imeOptions = EditorInfo.IME_ACTION_DONE
            setPadding(activity.dp(18f), activity.dp(14f), activity.dp(18f), activity.dp(14f))
            nextFocusDownId = R.id.editor_save
        }
        fun applyMask() {
            edit.inputType = if (masked)
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            else
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            edit.setSelection(edit.text.length)
        }
        applyMask()
        edit.background = GradientDrawable().apply {
            setColor(Color.parseColor("#11151F"))
            cornerRadius = activity.dp(8f).toFloat()
            setStroke(activity.dp(2f), Color.parseColor("#3A4356"))
        }
        edit.setOnFocusChangeListener { _, focused ->
            (edit.background as? GradientDrawable)?.setStroke(
                activity.dp(2f),
                Color.parseColor(if (focused) "#E50914" else "#3A4356")
            )
        }
        val commit = { onSubmit(edit.text.toString()) }
        edit.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_GO) {
                commit(); true
            } else false
        }
        // 遥控器 OK 落在输入框时唤起输入法，而不是触发按钮点击
        edit.setOnKeyListener { _, code, ev ->
            if (ev.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
            when (code) {
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                    showIme(); true
                }
                // EditText 可能自己消费方向下键用于移动光标，显式把焦点送到按钮行
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    activity.findViewById<View>(R.id.editor_save)?.requestFocus()
                    true
                }
                else -> false
            }
        }
        edit.setOnClickListener { showIme() }
        input = edit
        panel.addView(edit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = activity.dp(18f) })

        val actions = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        panel.addView(actions, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT))

        fun button(label: String, id: Int? = null, onClick: () -> Unit) {
            val b = android.widget.Button(activity).apply {
                text = label
                textSize = 14f
                setTextColor(Color.WHITE)
                asFocusCard(1.06f)
                nextFocusUpId = R.id.editor_input
                if (id != null) this.id = id
                setOnClickListener { onClick() }
            }
            actions.addView(b, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { rightMargin = activity.dp(12f) })
        }

        button("保存", R.id.editor_save) { commit() }
        if (password) {
            button("显示/隐藏", R.id.editor_toggle_mask) {
                masked = !masked
                applyMask()
                showIme()
            }
        }
        button("清除") {
            edit.setText("")
            edit.setSelection(0)
            setStatus("已清空，按保存将清除此项配置")
        }
        button("取消") { dismiss() }

        layer.post {
            edit.requestFocus()
            showIme()
        }
    }

    /** 方向键可控的列表弹窗，用于站点 / 订阅管理 */
    fun showList(title: String, items: List<String>, status: String = "", onPick: (Int) -> Unit) {
        dismissInternal(restore = false)
        captureFocusability()
        restoreFocus = activity.currentFocus

        val layer = FrameLayout(activity).apply {
            setBackgroundColor(Color.parseColor("#E6000000"))
            isFocusable = true
            isFocusableInTouchMode = true
            descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        }
        overlay = layer
        root.addView(layer, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ))

        val panel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(activity.dp(28f), activity.dp(24f), activity.dp(28f), activity.dp(24f))
            background = GradientDrawable().apply {
                setColor(activity.getColor(R.color.tv_surface))
                cornerRadius = activity.dp(12f).toFloat()
            }
        }
        layer.addView(panel, FrameLayout.LayoutParams(activity.dp(940f),
            FrameLayout.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.CENTER })

        panel.addView(TextView(activity).apply {
            text = title
            textSize = 24f
            setTextColor(Color.WHITE)
            setTypeface(Typeface.DEFAULT_BOLD)
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = activity.dp(8f) })
        if (status.isNotBlank()) {
            statusView = TextView(activity).apply {
                id = R.id.editor_status
                text = status
                textSize = 13f
                setTextColor(activity.getColor(R.color.tv_text_secondary))
            }
            panel.addView(statusView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = activity.dp(10f) })
        } else {
            statusView = null
        }

        var firstRow: View? = null
        items.forEachIndexed { index, label ->
            val row = TextView(activity).apply {
                text = label
                textSize = 16f
                setTextColor(Color.WHITE)
                setPadding(activity.dp(16f), activity.dp(12f), activity.dp(16f), activity.dp(12f))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#1B2130"))
                    cornerRadius = activity.dp(8f).toFloat()
                }
                asFocusCard(1.02f)
                setOnClickListener {
                    dismissInternal(restore = true)
                    root.post { onPick(index) }
                }
            }
            panel.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = activity.dp(8f) })
            if (firstRow == null) firstRow = row
        }
        if (items.isEmpty()) {
            panel.addView(TextView(activity).apply {
                text = "（暂无内容）"
                textSize = 15f
                setTextColor(activity.getColor(R.color.tv_text_secondary))
            })
        }
        layer.post { firstRow?.requestFocus() }
    }

    fun setStatus(text: String, error: Boolean = false) {
        statusView?.text = text
        statusView?.setTextColor(
            if (error) Color.parseColor("#FF6B6B")
            else activity.getColor(R.color.tv_accent_soft)
        )
    }

    private fun showIme() {
        val v = input ?: return
        v.requestFocus()
        val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun captureFocusability() {
        blocked.clear()
        for (i in 0 until root.childCount) {
            val child = root.getChildAt(i)
            if (child is ViewGroup && child !== overlay) {
                blocked.add(child to child.descendantFocusability)
                child.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            }
        }
    }

    private fun restoreFocusability() {
        blocked.forEach { (v, mode) -> v.descendantFocusability = mode }
        blocked.clear()
    }

    /** 返回键由 Activity 转发到这里 */
    fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (!isShowing) return false
        if (keyCode == KeyEvent.KEYCODE_BACK && event?.repeatCount == 0) {
            dismiss()
            return true
        }
        return false
    }

    fun dismiss() = dismissInternal(restore = true)

    private fun dismissInternal(restore: Boolean) {
        val layer = overlay ?: return
        input?.let {
            val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(it.windowToken, 0)
        }
        root.removeView(layer)
        overlay = null
        input = null
        statusView = null
        restoreFocusability()
        val target = restoreFocus
        restoreFocus = null
        if (restore) {
            root.post {
                val fallback = target?.takeIf { it.isAttachedToWindow && it.isFocusable }
                    ?: findFocusable(root)
                fallback?.requestFocus()
            }
        }
    }

    private fun findFocusable(v: View): View? {
        if (v.isFocusable && v.visibility == View.VISIBLE) return v
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) {
                findFocusable(v.getChildAt(i))?.let { return it }
            }
        }
        return null
    }
}
