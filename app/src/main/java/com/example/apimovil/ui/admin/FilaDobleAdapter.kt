package com.example.apimovil.ui.admin

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.load.model.LazyHeaders
import com.example.apimovil.R
import com.example.apimovil.data.SessionManager
import com.example.apimovil.databinding.ItemFilaDobleBinding
import com.example.apimovil.ui.common.esUrlDeApi
import com.example.apimovil.ui.common.normalizarUrlApi

// Modelo simple para mostrar filas de dos lineas de texto
data class FilaDoble(
    val id: Int = 0,
    val titulo: String,
    val subtitulo: String,
    val iconRes: Int = R.drawable.ic_nav_catalogos,
    val tintRes: Int? = null,
    val tintColor: Int? = null,
    val imagenUrl: String? = null
)

// Adapter para listas de catalogos y reportes simples
class FilaDobleAdapter(
    private val items: List<FilaDoble>,
    private val onItemClick: ((Int, String) -> Unit)? = null
) : RecyclerView.Adapter<FilaDobleAdapter.Holder>() {

    class Holder(val binding: ItemFilaDobleBinding) : RecyclerView.ViewHolder(binding.root) {
        val origWidth = binding.imgIcono.layoutParams.width
        val origHeight = binding.imgIcono.layoutParams.height
        val origBackground = binding.imgIcono.background
        val origPaddingLeft = binding.imgIcono.paddingLeft
        val origPaddingTop = binding.imgIcono.paddingTop
        val origPaddingRight = binding.imgIcono.paddingRight
        val origPaddingBottom = binding.imgIcono.paddingBottom
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemFilaDobleBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return Holder(binding)
    }

    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        val context = holder.binding.root.context
        holder.binding.textTitulo.text = item.titulo
        holder.binding.textSubtitulo.text = item.subtitulo

        Glide.with(context).clear(holder.binding.imgIcono)

        val urlNorm = if (!item.imagenUrl.isNullOrBlank()) normalizarUrlApi(item.imagenUrl) else null
        if (!urlNorm.isNullOrBlank() && esUrlDeApi(urlNorm)) {
            holder.binding.imgIcono.imageTintList = null
            holder.binding.imgIcono.background = null
            holder.binding.imgIcono.setPadding(0, 0, 0, 0)

            val params = holder.binding.imgIcono.layoutParams
            val p40dp = (40 * context.resources.displayMetrics.density).toInt()
            params.width = p40dp
            params.height = p40dp
            holder.binding.imgIcono.layoutParams = params

            val token = SessionManager.token
            val glideUrl = GlideUrl(
                urlNorm,
                LazyHeaders.Builder()
                    .addHeader("Authorization", "Bearer $token")
                    .build()
            )

            Glide.with(context)
                .load(glideUrl)
                .circleCrop()
                .placeholder(item.iconRes)
                .error(item.iconRes)
                .into(holder.binding.imgIcono)
        } else {
            val params = holder.binding.imgIcono.layoutParams
            params.width = holder.origWidth
            params.height = holder.origHeight
            holder.binding.imgIcono.layoutParams = params

            holder.binding.imgIcono.background = holder.origBackground
            holder.binding.imgIcono.setPadding(
                holder.origPaddingLeft,
                holder.origPaddingTop,
                holder.origPaddingRight,
                holder.origPaddingBottom
            )
            holder.binding.imgIcono.setImageResource(item.iconRes)

            val resolvedColor = when {
                item.tintColor != null -> item.tintColor
                item.tintRes != null -> ContextCompat.getColor(context, item.tintRes)
                else -> ContextCompat.getColor(context, R.color.marca)
            }
            holder.binding.imgIcono.imageTintList = ColorStateList.valueOf(resolvedColor)
        }

        holder.binding.root.setOnClickListener {
            onItemClick?.invoke(item.id, item.titulo)
        }
    }

    override fun onViewRecycled(holder: Holder) {
        super.onViewRecycled(holder)
        Glide.with(holder.itemView.context).clear(holder.binding.imgIcono)
    }
}
