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
import com.samyak.repostore.data.model.FavoriteApp
import com.samyak.repostore.ui.cards.RankedAppRowCard

class FavoriteAppAdapter(
    private val onItemClick: (FavoriteApp) -> Unit
) : ListAdapter<FavoriteApp, FavoriteAppAdapter.FavoriteViewHolder>(FavoriteDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): FavoriteViewHolder {
        val composeView = ComposeView(parent.context).apply {
            layoutParams = RecyclerView.LayoutParams(
                RecyclerView.LayoutParams.MATCH_PARENT,
                RecyclerView.LayoutParams.WRAP_CONTENT
            )
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        }
        return FavoriteViewHolder(composeView)
    }

    override fun onBindViewHolder(holder: FavoriteViewHolder, position: Int) {
        holder.bind(getItem(position), position + 1)
    }

    inner class FavoriteViewHolder(
        composeView: ComposeView
    ) : RecyclerView.ViewHolder(composeView) {

        private var boundItem by mutableStateOf<FavoriteApp?>(null)
        private var boundRank by mutableIntStateOf(1)

        init {
            composeView.setContent {
                val item = boundItem ?: return@setContent
                RankedAppRowCard(
                    item = item,
                    rank = boundRank,
                    onClick = { onItemClick(item) }
                )
            }
        }

        fun bind(item: FavoriteApp, rank: Int) {
            boundItem = item
            boundRank = rank
        }
    }

    class FavoriteDiffCallback : DiffUtil.ItemCallback<FavoriteApp>() {
        override fun areItemsTheSame(oldItem: FavoriteApp, newItem: FavoriteApp) =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: FavoriteApp, newItem: FavoriteApp) =
            oldItem == newItem
    }
}
