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
import com.samyak.repostore.data.model.ReleaseAsset
import com.samyak.repostore.ui.cards.ReleaseVariantCard

class ReleaseVariantAdapter(
    private val onAssetClicked: (ReleaseAsset) -> Unit
) : ListAdapter<ReleaseAsset, ReleaseVariantAdapter.ViewHolder>(AssetDiffCallback()) {

    private val recommendedAssetIdState = mutableStateOf<Long?>(null)
    private val selectedAssetIdState = mutableStateOf<Long?>(null)

    fun setRecommendedAssetId(id: Long?) {
        recommendedAssetIdState.value = id
    }

    fun setSelectedAssetId(id: Long?) {
        selectedAssetIdState.value = id
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val composeView = ComposeView(parent.context).apply {
            layoutParams = RecyclerView.LayoutParams(
                RecyclerView.LayoutParams.MATCH_PARENT,
                RecyclerView.LayoutParams.WRAP_CONTENT
            )
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        }
        return ViewHolder(composeView)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(composeView: ComposeView) :
        RecyclerView.ViewHolder(composeView) {

        private var boundAsset by mutableStateOf<ReleaseAsset?>(null)

        init {
            composeView.setContent {
                val asset = boundAsset ?: return@setContent
                ReleaseVariantCard(
                    asset = asset,
                    isRecommended = asset.id == recommendedAssetIdState.value,
                    isSelected = asset.id == selectedAssetIdState.value,
                    onClick = { onAssetClicked(asset) }
                )
            }
        }

        fun bind(asset: ReleaseAsset) {
            boundAsset = asset
        }
    }

    private class AssetDiffCallback : DiffUtil.ItemCallback<ReleaseAsset>() {
        override fun areItemsTheSame(oldItem: ReleaseAsset, newItem: ReleaseAsset): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: ReleaseAsset, newItem: ReleaseAsset): Boolean {
            return oldItem == newItem
        }
    }
}
