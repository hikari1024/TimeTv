package com.koreplay.tv.ui
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.koreplay.tv.R
import com.koreplay.tv.data.MediaItem
import com.koreplay.tv.data.SettingsStore
import com.koreplay.tv.ui.widgets.MediaCardView
import com.koreplay.tv.ui.asFocusCard
import com.koreplay.tv.ui.dp

class WatchlistActivity : BaseTvActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var emptyBox: LinearLayout
    private var items: List<MediaItem> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this).apply { setBackgroundColor(getColor(R.color.tv_bg)) }
        setContentView(root)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(48f), dp(16f), dp(48f), dp(12f))
            setBackgroundColor(getColor(R.color.tv_surface))
        }
        root.addView(header, FrameLayout.LayoutParams(MATCH_PARENT, dp(64f)).apply { gravity = Gravity.TOP })

        val back = Button(this).apply {
            text = "←  返回"
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(dp(14f), dp(6f), dp(14f), dp(6f))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.parseColor("#2A3040")); cornerRadius = dp(6f).toFloat()
            }
            asFocusCard(1.06f)
            setOnClickListener { finish() }
        }
        header.addView(back, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { rightMargin = dp(24f) })

        header.addView(TextView(this).apply {
            text = "我的片单"
            textSize = 22f
            setTextColor(Color.WHITE)
            setTypeface(Typeface.DEFAULT_BOLD)
        })

        recyclerView = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@WatchlistActivity, 5, GridLayoutManager.VERTICAL, false)
            clipToPadding = false
            setPadding(dp(48f), dp(28f), dp(48f), dp(48f))
        }
        root.addView(recyclerView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT).apply { topMargin = dp(64f) })

        recyclerView.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder =
                object : RecyclerView.ViewHolder(MediaCardView(parent.context)) {}

            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                val item = items[position]
                (holder.itemView as MediaCardView).bind(item)
                holder.itemView.setOnClickListener { openDetail(item) }
            }

            override fun getItemCount(): Int = items.size
        }

        emptyBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            addView(TextView(context).apply {
                text = "片单还是空的"
                textSize = 22f
                setTextColor(Color.WHITE)
            }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { bottomMargin = dp(12f) })
            addView(TextView(context).apply {
                text = "在首页或详情页按 OK 即可加入收藏"
                textSize = 14f
                setTextColor(getColor(R.color.tv_text_secondary))
            }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { bottomMargin = dp(24f) })
            addView(Button(context).apply {
                text = "去首页逛逛"
                asFocusCard(1.06f)
                setOnClickListener {
                    startActivity(Intent(this@WatchlistActivity, MainActivity::class.java))
                    finish()
                }
            })
        }
        root.addView(emptyBox, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT).apply { topMargin = dp(64f) })

        refresh()
        back.requestFocus()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        items = SettingsStore.watchlist()
        recyclerView.adapter?.notifyDataSetChanged()
        emptyBox.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        recyclerView.visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
    }
}
