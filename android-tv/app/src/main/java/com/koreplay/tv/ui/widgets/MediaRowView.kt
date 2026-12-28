package com.koreplay.tv.ui.widgets
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.koreplay.tv.R
import com.koreplay.tv.data.MediaItem
import com.koreplay.tv.data.MediaRow
import com.koreplay.tv.ui.dp
import com.koreplay.tv.ui.enableTvFocusScroll

class MediaRowView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private val titleView: TextView
    private val recyclerView: RecyclerView
    private val adapter = CardAdapter()
    var onItemClick: ((MediaItem) -> Unit)? = null

    init {
        orientation = VERTICAL
        setPadding(0, context.dp(10f), 0, context.dp(10f))

        titleView = TextView(context).apply {
            textSize = 21f
            setTextColor(Color.parseColor("#F5F7FA"))
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(context.dp(56f), 0, context.dp(56f), context.dp(10f))
        }
        addView(titleView, LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        recyclerView = RecyclerView(context).apply {
            id = R.id.media_row_recycler
            layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
            adapter = this@MediaRowView.adapter
            setPadding(context.dp(48f), context.dp(8f), context.dp(48f), context.dp(12f))
            clipToPadding = false
            enableTvFocusScroll(0.42f)
        }
        addView(recyclerView, LayoutParams(MATCH_PARENT, context.dp(280f)))
    }

    fun bind(row: MediaRow, onClick: (MediaItem) -> Unit) {
        onItemClick = onClick
        titleView.text = row.title
        adapter.submit(row.items, row.ranked)
    }

    fun firstCard(): MediaCardView? = recyclerView.findViewHolderForAdapterPosition(0)?.itemView as? MediaCardView

    private inner class CardAdapter : RecyclerView.Adapter<CardAdapter.VH>() {
        private var items: List<MediaItem> = emptyList()
        private var ranked = false

        fun submit(data: List<MediaItem>, isRanked: Boolean) {
            items = data
            ranked = isRanked
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
            VH(MediaCardView(parent.context))

        override fun onBindViewHolder(holder: VH, position: Int) {
            holder.card.bind(items[position], if (ranked) position + 1 else null)
            holder.card.setOnClickListener { onItemClick?.invoke(items[position]) }
        }

        override fun getItemCount(): Int = items.size

        inner class VH(val card: MediaCardView) : RecyclerView.ViewHolder(card)
    }
}
