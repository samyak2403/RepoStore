package com.samyak.repostore.ui.adapter

import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.samyak.repostore.data.model.AppItem
import com.samyak.repostore.ui.cards.AppTileCard
import com.samyak.repostore.ui.cards.PlayStoreAppCard

/**
 * Adapter for both Play Store shelf styles. [AppShelf.Style.ROWS] renders
 * compact rows carrying a category line and download size; [AppShelf.Style.TILES]
 * renders artwork tiles with just the name and rating.
 */
class PlayStoreAppAdapter(
    private val style: AppShelf.Style = AppShelf.Style.ROWS,
    private val onItemClick: (AppItem) -> Unit
) : ListAdapter<AppItem, PlayStoreAppAdapter.ShelfViewHolder>(AppDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ShelfViewHolder {
        val width = when (style) {
            AppShelf.Style.ROWS -> AppShelf.rowWidthPx(parent.context)
            AppShelf.Style.TILES -> RecyclerView.LayoutParams.WRAP_CONTENT
        }
        val composeView = ComposeView(parent.context).apply {
            layoutParams = RecyclerView.LayoutParams(
                width,
                RecyclerView.LayoutParams.WRAP_CONTENT
            )
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        }
        return ShelfViewHolder(composeView)
    }

    override fun onBindViewHolder(holder: ShelfViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ShelfViewHolder(
        composeView: ComposeView
    ) : RecyclerView.ViewHolder(composeView) {

        private var boundItem by mutableStateOf<AppItem?>(null)

        init {
            composeView.setContent {
                val item = boundItem ?: return@setContent
                when (style) {
                    AppShelf.Style.ROWS -> PlayStoreAppCard(
                        item = item,
                        onClick = { onItemClick(item) }
                    )

                    AppShelf.Style.TILES -> AppTileCard(
                        item = item,
                        onClick = { onItemClick(item) }
                    )
                }
            }
        }

        fun bind(item: AppItem) {
            boundItem = item
        }
    }

    class AppDiffCallback : DiffUtil.ItemCallback<AppItem>() {
        override fun areItemsTheSame(oldItem: AppItem, newItem: AppItem) =
            oldItem.repo.id == newItem.repo.id

        override fun areContentsTheSame(oldItem: AppItem, newItem: AppItem) =
            oldItem == newItem
    }
}
