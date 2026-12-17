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
import com.samyak.repostore.ui.cards.RankedAppRowCard

class RankedAppAdapter(
    private val onItemClick: (AppItem) -> Unit
) : ListAdapter<AppItem, RankedAppAdapter.AppViewHolder>(AppDiffCallback()) {

    companion object {
        const val PAYLOAD_RANK = "payload_rank"
    }

    private var attachedRecyclerView: RecyclerView? = null

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        super.onAttachedToRecyclerView(recyclerView)
        attachedRecyclerView = recyclerView
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        super.onDetachedFromRecyclerView(recyclerView)
        attachedRecyclerView = null
    }

    override fun onCurrentListChanged(previousList: List<AppItem>, currentList: List<AppItem>) {
        super.onCurrentListChanged(previousList, currentList)
        if (previousList.isNotEmpty() && currentList.isNotEmpty()) {
            attachedRecyclerView?.let { rv ->
                if (rv.isComputingLayout) {
                    rv.post {
                        if (itemCount > 0) notifyItemRangeChanged(0, itemCount, PAYLOAD_RANK)
                    }
                } else {
                    notifyItemRangeChanged(0, currentList.size, PAYLOAD_RANK)
                }
            } ?: notifyItemRangeChanged(0, currentList.size, PAYLOAD_RANK)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AppViewHolder {
        val composeView = ComposeView(parent.context).apply {
            layoutParams = RecyclerView.LayoutParams(
                RecyclerView.LayoutParams.MATCH_PARENT,
                RecyclerView.LayoutParams.WRAP_CONTENT
            )
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        }
        return AppViewHolder(composeView)
    }

    override fun onBindViewHolder(holder: AppViewHolder, position: Int) {
        holder.bind(getItem(position), position + 1)
    }

    override fun onBindViewHolder(holder: AppViewHolder, position: Int, payloads: MutableList<Any>) {
        if (payloads.contains(PAYLOAD_RANK)) {
            holder.updateRank(position + 1)
        } else {
            super.onBindViewHolder(holder, position, payloads)
        }
    }

    inner class AppViewHolder(
        composeView: ComposeView
    ) : RecyclerView.ViewHolder(composeView) {

        internal var boundItem by mutableStateOf<AppItem?>(null)
        internal var boundRank by mutableIntStateOf(1)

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

        fun updateRank(rank: Int) {
            boundRank = rank
        }

        fun bind(item: AppItem, rank: Int) {
            boundItem = item
            boundRank = rank
        }
    }

    class AppDiffCallback : DiffUtil.ItemCallback<AppItem>() {
        override fun areItemsTheSame(oldItem: AppItem, newItem: AppItem) =
            oldItem.repo.id == newItem.repo.id

        override fun areContentsTheSame(oldItem: AppItem, newItem: AppItem) =
            oldItem == newItem
    }
}
