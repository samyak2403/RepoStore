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
import com.samyak.repostore.data.model.AppItem
import com.samyak.repostore.ui.cards.FeaturedAppCard

class FeaturedAppAdapter(
    private val onItemClick: (AppItem) -> Unit
) : ListAdapter<AppItem, FeaturedAppAdapter.FeaturedViewHolder>(AppDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FeaturedViewHolder {
        val composeView = ComposeView(parent.context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        }
        return FeaturedViewHolder(composeView)
    }

    override fun onBindViewHolder(holder: FeaturedViewHolder, position: Int) {
        holder.bind(getItem(position), position)
    }

    inner class FeaturedViewHolder(
        composeView: ComposeView
    ) : RecyclerView.ViewHolder(composeView) {

        private var boundItem by mutableStateOf<AppItem?>(null)
        private var boundPosition by mutableIntStateOf(0)

        init {
            composeView.setContent {
                val item = boundItem ?: return@setContent
                FeaturedAppCard(
                    item = item,
                    position = boundPosition,
                    onClick = { onItemClick(item) }
                )
            }
        }

        fun bind(item: AppItem, position: Int) {
            boundItem = item
            boundPosition = position
        }
    }

    class AppDiffCallback : DiffUtil.ItemCallback<AppItem>() {
        override fun areItemsTheSame(oldItem: AppItem, newItem: AppItem) =
            oldItem.repo.id == newItem.repo.id

        override fun areContentsTheSame(oldItem: AppItem, newItem: AppItem) =
            oldItem == newItem
    }
}
