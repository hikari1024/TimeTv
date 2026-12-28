package com.koreplay.tv.ui.widgets
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.koreplay.tv.R
import com.koreplay.tv.ui.dp

class TopNavBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private val tabs = mutableListOf<TextView>()
    var onTabClick: ((Int) -> Unit)? = null
    var selected: Int = 0
        private set

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(context.dp(48f), context.dp(14f), context.dp(48f), context.dp(10f))
        setBackgroundColor(Color.parseColor("#E60B0D12"))

        val logo = TextView(context).apply {
            text = "KOREPLAY"
            textSize = 20f
            setTextColor(Color.parseColor("#E50914"))
            setTypeface(Typeface.DEFAULT_BOLD)
            letterSpacing = 0.08f
        }
        addView(logo, LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { rightMargin = context.dp(44f) })

        val labels = listOf(
            R.string.nav_home, R.string.nav_movies, R.string.nav_tv,
            R.string.nav_search, R.string.nav_watchlist, R.string.nav_settings
        )
        labels.forEachIndexed { index, res ->
            val tab = TextView(context).apply {
                text = context.getString(res)
                textSize = 16f
                setTypeface(Typeface.DEFAULT_BOLD)
                setPadding(context.dp(16f), context.dp(8f), context.dp(16f), context.dp(8f))
                isFocusable = true
                setOnClickListener { onTabClick?.invoke(index) }
                setOnFocusChangeListener { _, focused ->
                    scaleX = if (focused) 1.08f else 1f
                    scaleY = if (focused) 1.08f else 1f
                    setTextColor(if (focused || index == selected) Color.WHITE else Color.parseColor("#A8B0C0"))
                }
            }
            tabs.add(tab)
            addView(tab, LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { rightMargin = context.dp(8f) })
        }
        setSelected(0)
    }

    fun setSelected(index: Int) {
        selected = index
        tabs.forEachIndexed { i, tab ->
            tab.setTextColor(if (i == index) Color.WHITE else Color.parseColor("#A8B0C0"))
            tab.setBackgroundColor(if (i == index) Color.parseColor("#33E50914") else Color.TRANSPARENT)
        }
    }

    fun focusTab(index: Int) {
        tabs.getOrNull(index)?.requestFocus()
    }
}
