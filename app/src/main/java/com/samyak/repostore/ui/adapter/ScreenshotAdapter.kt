package com.samyak.repostore.ui.adapter

import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.samyak.repostore.ui.cards.ScreenshotCard

class ScreenshotAdapter(
    private val onScreenshotClick: (String, Int) -> Unit
) : ListAdapter<String, ScreenshotAdapter.ScreenshotViewHolder>(ScreenshotDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ScreenshotViewHolder {
        val composeView = ComposeView(parent.context).apply {
            layoutParams = RecyclerView.LayoutParams(
                RecyclerView.LayoutParams.WRAP_CONTENT,
                RecyclerView.LayoutParams.WRAP_CONTENT
            )
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        }
        return ScreenshotViewHolder(composeView)
    }

    override fun onBindViewHolder(holder: ScreenshotViewHolder, position: Int) {
        holder.bind(getItem(position), position)
    }

    inner class ScreenshotViewHolder(
        composeView: ComposeView
    ) : RecyclerView.ViewHolder(composeView) {

        private var boundUrl by mutableStateOf<String?>(null)
        private var boundPosition by mutableIntStateOf(0)

        init {
            composeView.setContent {
                val url = boundUrl ?: return@setContent
                ScreenshotCard(
                    imageUrl = url,
                    onClick = { onScreenshotClick(url, boundPosition) }
                )
            }
        }

        fun bind(imageUrl: String, position: Int) {
            boundUrl = imageUrl
            boundPosition = position
        }
    }

    class ScreenshotDiffCallback : DiffUtil.ItemCallback<String>() {
        override fun areItemsTheSame(oldItem: String, newItem: String) = oldItem == newItem
        override fun areContentsTheSame(oldItem: String, newItem: String) = oldItem == newItem
    }
}
