package com.samyak.repostore.ui.adapter

import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.recyclerview.widget.RecyclerView
import com.samyak.repostore.data.model.AppCategory
import com.samyak.repostore.ui.cards.CategoryChipCard

class CategoryAdapter(
    private val onCategorySelected: (AppCategory) -> Unit
) : RecyclerView.Adapter<CategoryAdapter.CategoryViewHolder>() {

    private val categories = AppCategory.entries.toList()
    private val selectedCategoryState = mutableStateOf(AppCategory.ALL)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CategoryViewHolder {
        val composeView = ComposeView(parent.context).apply {
            layoutParams = RecyclerView.LayoutParams(
                RecyclerView.LayoutParams.WRAP_CONTENT,
                RecyclerView.LayoutParams.WRAP_CONTENT
            )
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        }
        return CategoryViewHolder(composeView)
    }

    override fun onBindViewHolder(holder: CategoryViewHolder, position: Int) {
        holder.bind(categories[position])
    }

    override fun getItemCount() = categories.size

    fun setSelectedCategory(category: AppCategory) {
        selectedCategoryState.value = category
    }

    inner class CategoryViewHolder(
        composeView: ComposeView
    ) : RecyclerView.ViewHolder(composeView) {

        private var boundCategory by mutableStateOf<AppCategory?>(null)

        init {
            composeView.setContent {
                val category = boundCategory ?: return@setContent
                CategoryChipCard(
                    category = category,
                    selected = category == selectedCategoryState.value,
                    onClick = { onCategorySelected(category) }
                )
            }
        }

        fun bind(category: AppCategory) {
            boundCategory = category
        }
    }
}
