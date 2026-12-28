package com.koreplay.tv.ui

import android.animation.ObjectAnimator
import android.app.Activity
import android.content.Context
import android.graphics.Outline
import android.graphics.Rect
import android.os.Build
import android.util.TypedValue
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.ViewParent
import android.widget.ScrollView
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.koreplay.tv.R

fun Context.dp(value: Float): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics).toInt()

fun Context.dp(value: Int): Int = dp(value.toFloat())

fun Context.toast(message: String) {
    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}

fun View.roundCorners(radiusDp: Float) {
    val r = context.dp(radiusDp).toFloat()
    clipToOutline = true
    outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(0, 0, view.width, view.height, r)
        }
    }
}

/** 标记一个支持 TV 焦点放大反馈的卡片 */
fun View.asFocusCard(scale: Float = 1.07f) {
    setTag(R.id.tv_focus_card, true)
    setTag(R.id.tv_focus_scale, scale)
    isFocusable = true
    (this as? ViewGroup)?.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
}

fun View.applyFocusVisual(focused: Boolean) {
    val scale = (getTag(R.id.tv_focus_scale) as? Float) ?: 1.07f
    ObjectAnimator.ofFloat(this, "scaleX", if (focused) scale else 1f).apply { duration = 150; start() }
    ObjectAnimator.ofFloat(this, "scaleY", if (focused) scale else 1f).apply { duration = 150; start() }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
        val elevation = if (focused) context.dp(16).toFloat() else 0f
        ObjectAnimator.ofFloat(this, "elevation", elevation).apply { duration = 150; start() }
    }
    findViewWithTag<View>("focus_border")?.visibility = if (focused) View.VISIBLE else View.GONE
}

/** 横向行：焦点进入时平滑居中 */
fun RecyclerView.enableTvFocusScroll(centerBias: Float = 0.5f) {
    isFocusable = false
    descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
    setTag(R.id.tv_focus_scroll, centerBias)
}

/** 纵向滚动容器：焦点移动时自动跟随 */
fun ScrollView.enableTvScrollContainer() {
    setTag(R.id.tv_scroll_container, true)
}

/** 全局焦点引擎：统一处理焦点视觉、横向居中、纵向跟随，避免与控件自身监听器冲突 */
fun installTvFocusEngine(activity: Activity) {
    activity.window.decorView.viewTreeObserver.addOnGlobalFocusChangeListener { oldFocus, newFocus ->
        if (oldFocus != null && oldFocus.getTag(R.id.tv_focus_card) == true) {
            oldFocus.applyFocusVisual(false)
        }
        if (newFocus == null) return@addOnGlobalFocusChangeListener
        if (newFocus.getTag(R.id.tv_focus_card) == true) {
            newFocus.applyFocusVisual(true)
        }

        // 横向居中 / 纵向跟随
        val rv = findParent(newFocus, RecyclerView::class.java)
        val bias = rv?.getTag(R.id.tv_focus_scroll) as? Float
        if (rv != null && bias != null && rv.layoutManager is LinearLayoutManager) {
            val targetLeft = (rv.width * bias - newFocus.width / 2f).toInt()
            val delta = newFocus.left - targetLeft
            if (kotlin.math.abs(delta) > rv.context.dp(6)) {
                rv.smoothScrollBy(delta, 0)
            }
        } else if (rv != null) {
            rv.post {
                val rect = Rect()
                newFocus.getDrawingRect(rect)
                rv.offsetDescendantRectToMyCoords(newFocus, rect)
                val bounds = Rect()
                rv.getDrawingRect(bounds)
                val margin = rv.context.dp(48)
                when {
                    rect.bottom > bounds.bottom - margin ->
                        rv.smoothScrollBy(0, rect.bottom - bounds.bottom + margin)
                    rect.top < bounds.top + margin ->
                        rv.smoothScrollBy(0, rect.top - bounds.top - margin)
                }
            }
        }

        // 纵向跟随
        val scrollView = findParent(newFocus, ScrollView::class.java)
        if (scrollView != null && scrollView.getTag(R.id.tv_scroll_container) == true) {
            scrollView.post {
                val rect = Rect()
                newFocus.getDrawingRect(rect)
                scrollView.offsetDescendantRectToMyCoords(newFocus, rect)
                val bounds = Rect()
                scrollView.getDrawingRect(bounds)
                val margin = scrollView.context.dp(72)
                when {
                    rect.bottom > bounds.bottom - margin ->
                        scrollView.smoothScrollBy(0, rect.bottom - bounds.bottom + margin)
                    rect.top < bounds.top + margin ->
                        scrollView.smoothScrollBy(0, rect.top - bounds.top - margin)
                }
            }
        }
    }
}

private fun <T : View> findParent(view: View, clazz: Class<T>): T? {
    var p: ViewParent? = view.parent
    while (p != null) {
        if (clazz.isInstance(p)) return clazz.cast(p)
        p = p.parent
    }
    return null
}

fun isConfirm(keyCode: Int): Boolean =
    keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER

fun createFocusBorder(context: Context, radiusDp: Float = 10f): View = View(context).apply {
    tag = "focus_border"
    background = context.getDrawable(R.drawable.focus_frame)
    visibility = View.GONE
    roundCorners(radiusDp)
}
