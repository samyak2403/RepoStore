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
import com.samyak.repostore.ui.cards.AppUpdateCard
import com.samyak.repostore.ui.viewmodel.AppUpdate

class AppUpdateAdapter(
    private val onUpdateClick: (AppUpdate) -> Unit,
    private val onItemClick: (AppUpdate) -> Unit
) : ListAdapter<AppUpdate, AppUpdateAdapter.UpdateViewHolder>(DiffCallback()) {

    /** Per-package download progress state, keyed by packageName. */
    sealed class ItemState {
        data object Idle : ItemState()
        data class Downloading(val progress: Int) : ItemState()
        data object Installing : ItemState()
    }

    private val states = mutableMapOf<String, ItemState>()

    fun setItemState(packageName: String, state: ItemState) {
        states[packageName] = state
        val index = currentList.indexOfFirst { it.packageName == packageName }
        if (index != RecyclerView.NO_POSITION && index >= 0) {
            notifyItemChanged(index)
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): UpdateViewHolder {
        val composeView = ComposeView(parent.context).apply {
            layoutParams = RecyclerView.LayoutParams(
                RecyclerView.LayoutParams.MATCH_PARENT,
                RecyclerView.LayoutParams.WRAP_CONTENT
            )
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        }
        return UpdateViewHolder(composeView)
    }

    override fun onBindViewHolder(holder: UpdateViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class UpdateViewHolder(
        composeView: ComposeView
    ) : RecyclerView.ViewHolder(composeView) {

        private var boundItem by mutableStateOf<AppUpdate?>(null)
        private var boundState by mutableStateOf<ItemState>(ItemState.Idle)

        init {
            composeView.setContent {
                val item = boundItem ?: return@setContent
                AppUpdateCard(
                    item = item,
                    state = boundState,
                    onItemClick = { onItemClick(item) },
                    onUpdateClick = { onUpdateClick(item) }
                )
            }
        }

        fun bind(item: AppUpdate) {
            boundItem = item
            boundState = states[item.packageName] ?: ItemState.Idle
        }
    }

    class DiffCallback : DiffUtil.ItemCallback<AppUpdate>() {
        override fun areItemsTheSame(oldItem: AppUpdate, newItem: AppUpdate) =
            oldItem.packageName == newItem.packageName

        override fun areContentsTheSame(oldItem: AppUpdate, newItem: AppUpdate) =
            oldItem == newItem
    }
}
