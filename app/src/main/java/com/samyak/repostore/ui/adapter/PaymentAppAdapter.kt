package com.samyak.repostore.ui.adapter

import android.graphics.drawable.Drawable
import android.view.ViewGroup
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.recyclerview.widget.RecyclerView
import com.samyak.repostore.ui.cards.PaymentAppCard

data class PaymentAppInfo(
    val appName: String,
    val packageName: String,
    val icon: Drawable
)

class PaymentAppAdapter(
    private val apps: List<PaymentAppInfo>,
    private val onPayClick: (PaymentAppInfo) -> Unit
) : RecyclerView.Adapter<PaymentAppAdapter.ViewHolder>() {

    inner class ViewHolder(composeView: ComposeView) :
        RecyclerView.ViewHolder(composeView) {

        private var boundApp by mutableStateOf<PaymentAppInfo?>(null)

        init {
            composeView.setContent {
                val app = boundApp ?: return@setContent
                PaymentAppCard(
                    app = app,
                    onPayClick = { onPayClick(app) }
                )
            }
        }

        fun bind(app: PaymentAppInfo) {
            boundApp = app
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
        holder.bind(apps[position])
    }

    override fun getItemCount(): Int = apps.size
}
