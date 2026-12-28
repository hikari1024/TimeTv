package com.koreplay.tv.ui.widgets
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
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
import com.koreplay.tv.data.CastMember
import com.koreplay.tv.data.EpisodeInfo
import com.koreplay.tv.data.TmdbRepository
import com.koreplay.tv.ui.asFocusCard
import com.koreplay.tv.ui.createFocusBorder
import com.koreplay.tv.ui.dp
import com.koreplay.tv.ui.roundCorners

/** 高清剧照卡片 */
class BackdropCardView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {
    private val image: ImageView

    init {
        layoutParams = ViewGroup.LayoutParams(context.dp(300f), context.dp(170f))
        asFocusCard(1.08f)
        roundCorners(8f)
        image = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = context.getDrawable(R.drawable.placeholder_poster)
            roundCorners(8f)
        }
        addView(image, LayoutParams(MATCH_PARENT, MATCH_PARENT))
        addView(createFocusBorder(context, 8f), LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    fun bind(path: String) {
        image.load(TmdbRepository.backdropUrl(path, high = true)) {
            placeholder(R.drawable.placeholder_poster)
            error(R.drawable.placeholder_poster)
            crossfade(true)
        }
    }
}

/** 剧集卡片：剧照 + 集数 + 标题 + 评分 */
class EpisodeCardView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {
    private val still: ImageView
    private val epNo: TextView
    private val epName: TextView
    private val epMeta: TextView
    private val epDesc: TextView

    init {
        layoutParams = ViewGroup.LayoutParams(context.dp(320f), context.dp(236f))
        asFocusCard(1.06f)
        roundCorners(8f)
        background = GradientDrawable().apply {
            setColor(Color.parseColor("#161922"))
            cornerRadius = context.dp(8f).toFloat()
        }

        val column = android.widget.LinearLayout(context).apply { orientation = android.widget.LinearLayout.VERTICAL }
        addView(column, LayoutParams(MATCH_PARENT, MATCH_PARENT))

        still = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = context.getDrawable(R.drawable.placeholder_poster)
        }
        column.addView(still, android.widget.LinearLayout.LayoutParams(MATCH_PARENT, context.dp(150f)))

        val textBox = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(context.dp(12f), context.dp(8f), context.dp(12f), context.dp(8f))
        }
        column.addView(textBox, android.widget.LinearLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        epNo = TextView(context).apply {
            textSize = 11f
            setTextColor(Color.parseColor("#E50914"))
            setTypeface(Typeface.DEFAULT_BOLD)
        }
        textBox.addView(epNo, android.widget.LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        epName = TextView(context).apply {
            textSize = 14f
            setTextColor(Color.WHITE)
            setTypeface(Typeface.DEFAULT_BOLD)
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        textBox.addView(epName, android.widget.LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        epMeta = TextView(context).apply {
            textSize = 11f
            setTextColor(Color.parseColor("#F5C518"))
        }
        textBox.addView(epMeta, android.widget.LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        epDesc = TextView(context).apply {
            textSize = 11f
            setTextColor(Color.parseColor("#A8B0C0"))
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        textBox.addView(epDesc, android.widget.LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        addView(createFocusBorder(context, 8f), LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    fun bind(ep: EpisodeInfo) {
        epNo.text = "S${ep.seasonNumber} · E${ep.episodeNumber}"
        epName.text = ep.name
        epMeta.text = buildString {
            if (ep.voteAverage > 0) append("★ ${String.format("%.1f", ep.voteAverage)}")
            if (ep.runtime > 0) append("   ${ep.runtime} 分钟")
        }
        epDesc.text = ep.overview.ifBlank { "暂无简介" }
        val url = TmdbRepository.backdropUrl(ep.stillPath)
        if (url != null) still.load(url) {
            placeholder(R.drawable.placeholder_poster); error(R.drawable.placeholder_poster)
        } else still.setImageResource(R.drawable.placeholder_poster)
    }
}

/** 演员卡片：圆形头像 + 姓名 */
class CastCardView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {
    private val avatar: ImageView
    private val nameView: TextView

    init {
        layoutParams = ViewGroup.LayoutParams(context.dp(104f), context.dp(154f))
        asFocusCard(1.08f)
        val column = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        addView(column, LayoutParams(MATCH_PARENT, MATCH_PARENT))

        avatar = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = context.getDrawable(R.drawable.placeholder_poster)
            roundCorners(48f)
        }
        column.addView(avatar, android.widget.LinearLayout.LayoutParams(context.dp(88f), context.dp(88f)))

        nameView = TextView(context).apply {
            textSize = 12f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(context.dp(4f), context.dp(6f), context.dp(4f), 0)
        }
        column.addView(nameView, android.widget.LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    fun bind(cast: CastMember) {
        nameView.text = cast.name
        val url = TmdbRepository.profileUrl(cast.profilePath)
        if (url != null) avatar.load(url) {
            placeholder(R.drawable.placeholder_poster); error(R.drawable.placeholder_poster)
        } else avatar.setImageResource(R.drawable.placeholder_poster)
    }
}
