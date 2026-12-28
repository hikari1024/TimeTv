package com.koreplay.tv.ui.widgets
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import coil.load
import com.koreplay.tv.R
import com.koreplay.tv.data.MediaItem
import com.koreplay.tv.data.TmdbRepository
import com.koreplay.tv.ui.asFocusCard
import com.koreplay.tv.ui.createFocusBorder
import com.koreplay.tv.ui.dp
import com.koreplay.tv.ui.roundCorners

/**  Netflix / Apple TV 风格海报卡片：2:3 高清海报 + 焦点描边 + 标题/评分浮层 */
class MediaCardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private val poster: ImageView
    private val titleView: TextView
    private val ratingView: TextView
    private val rankView: TextView
    private val bottomShade: View

    var item: MediaItem? = null
        private set

    init {
        val w = context.dp(168f)
        layoutParams = ViewGroup.LayoutParams(w, context.dp(250f))
        asFocusCard(1.09f)
        roundCorners(8f)

        poster = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = context.getDrawable(R.drawable.placeholder_poster)
            roundCorners(8f)
        }
        addView(poster, LayoutParams(MATCH_PARENT, MATCH_PARENT))

        bottomShade = View(context).apply {
            background = context.getDrawable(R.drawable.scrim_bottom)
        }
        addView(bottomShade, LayoutParams(MATCH_PARENT, context.dp(110f)).apply {
            gravity = Gravity.BOTTOM
        })

        rankView = TextView(context).apply {
            textSize = 44f
            setTextColor(Color.WHITE)
            setTypeface(null, android.graphics.Typeface.BOLD)
            setShadowLayer(6f, 0f, 0f, Color.BLACK)
            visibility = GONE
        }
        addView(rankView, LayoutParams(context.dp(64f), context.dp(64f)).apply {
            gravity = Gravity.BOTTOM or Gravity.START
            leftMargin = context.dp(-6f)
            bottomMargin = context.dp(-10f)
        })

        titleView = TextView(context).apply {
            textSize = 14f
            setTextColor(Color.WHITE)
            setTypeface(null, android.graphics.Typeface.BOLD)
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        addView(titleView, LayoutParams(MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.BOTTOM
            leftMargin = context.dp(10f)
            rightMargin = context.dp(10f)
            bottomMargin = context.dp(10f)
        })

        ratingView = TextView(context).apply {
            textSize = 11f
            setTextColor(Color.WHITE)
            setTypeface(null, android.graphics.Typeface.BOLD)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#CCF5C518"))
                cornerRadius = context.dp(4f).toFloat()
            }
            gravity = Gravity.CENTER
            setPadding(context.dp(6f), context.dp(2f), context.dp(6f), context.dp(2f))
        }
        addView(ratingView, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or Gravity.END
            topMargin = context.dp(8f)
            rightMargin = context.dp(8f)
        })

        addView(createFocusBorder(context, 8f), LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    fun bind(data: MediaItem, rank: Int? = null) {
        item = data
        titleView.text = data.title
        ratingView.text = "★ ${data.rating}"
        ratingView.visibility = if (data.voteAverage > 0) VISIBLE else GONE
        if (rank != null) {
            rankView.text = rank.toString()
            rankView.visibility = VISIBLE
        } else {
            rankView.visibility = GONE
        }
        val url = TmdbRepository.posterUrl(data.posterPath)
        if (url != null) {
            poster.load(url) {
                placeholder(R.drawable.placeholder_poster)
                error(R.drawable.placeholder_poster)
                crossfade(true)
            }
        } else {
            poster.setImageResource(R.drawable.placeholder_poster)
        }
    }
}
