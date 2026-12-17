package com.samyak.repostore.ui.adapter

import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.recyclerview.widget.RecyclerView
import com.samyak.repostore.ui.cards.LicenseCard

data class LibraryInfo(
    val name: String,
    val author: String,
    val license: String,
    val url: String,
    val description: String? = null
)

class LicenseAdapter(
    private val libraries: List<LibraryInfo>,
    private val onItemClick: (LibraryInfo) -> Unit
) : RecyclerView.Adapter<LicenseAdapter.ViewHolder>() {

    inner class ViewHolder(composeView: ComposeView) :
        RecyclerView.ViewHolder(composeView) {

        private var boundLibrary by mutableStateOf<LibraryInfo?>(null)

        init {
            composeView.setContent {
                val library = boundLibrary ?: return@setContent
                LicenseCard(
                    library = library,
                    onClick = { onItemClick(library) }
                )
            }
        }

        fun bind(library: LibraryInfo) {
            boundLibrary = library
        }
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
        holder.bind(libraries[position])
    }

    override fun getItemCount(): Int = libraries.size
}
