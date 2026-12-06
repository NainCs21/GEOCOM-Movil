package com.example.apimovil.ui.common

import android.content.Context
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.apimovil.R
import com.example.apimovil.data.models.Solicitud
import com.example.apimovil.databinding.ItemSolicitudBinding

private val DIFF = object : DiffUtil.ItemCallback<Solicitud>() {
    override fun areItemsTheSame(old: Solicitud, new: Solicitud) = old.id == new.id
    override fun areContentsTheSame(old: Solicitud, new: Solicitud) = old == new
}

private fun etiquetaDestino(tipo: String): String = when (tipo) {
    "vehiculo" -> "VEHÍCULO"
    "mgp" -> "MGP"
    "ambos" -> "VEHÍCULO + MGP"
    else -> tipo.uppercase()
}

// Texto del estado de una solicitud para el conductor
private fun etiquetaEstadoSolicitud(context: Context, estado: String): String = when (estado) {
    "pendiente" -> context.getString(R.string.estado_solicitud_pendiente)
    "aprobada" -> context.getString(R.string.estado_solicitud_aprobada)
    "rechazada" -> context.getString(R.string.estado_solicitud_rechazada)
    else -> estado.replaceFirstChar { it.uppercase() }
}

// Calcula la antiguedad de la solicitud
private fun antiguedad(context: Context, createdAt: String?): String {
    if (createdAt.isNullOrBlank()) return ""
    return try {
        val fecha = parseFechaIso(createdAt).time
        val minutos = ((System.currentTimeMillis() - fecha) / 60000).coerceAtLeast(0)
        when {
            minutos < 60 -> context.getString(R.string.hace_n_min, minutos.toInt())
            else -> context.getString(R.string.hace_n_h, (minutos / 60).toInt())
        }
    } catch (_: Exception) {
        ""
    }
}

// Adapter para la lista de solicitudes pendientes
class SolicitudAdapter(
    private val mostrarAccionAsignar: Boolean = true,
    private val mostrarEstado: Boolean = false,
    private val onRechazar: ((Solicitud) -> Unit)? = null,
    private val onClick: (Solicitud) -> Unit
) : ListAdapter<Solicitud, SolicitudAdapter.Holder>(DIFF) {

    class Holder(val binding: ItemSolicitudBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemSolicitudBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return Holder(binding)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val solicitud = getItem(position)
        val ctx = holder.binding.root.context

        holder.binding.textCodigoSolicitud.text = ctx.getString(R.string.solicitud_codigo, solicitud.id.toString())
        holder.binding.textAntiguedad.text = antiguedad(ctx, solicitud.created_at)
        // En la lista del conductor el nombre sobra (son todas suyas): se muestra el estado
        holder.binding.textConductor.text = if (mostrarEstado) {
            etiquetaEstadoSolicitud(ctx, solicitud.estado)
        } else {
            solicitud.conductor?.usuario?.name ?: ctx.getString(R.string.conductor_numero, solicitud.conductor_id)
        }
        holder.binding.textDestino.text = etiquetaDestino(solicitud.tipo_destino)
        holder.binding.textActividad.text = solicitud.descripcion_actividad
        holder.binding.textAsignarMonto.isVisible = mostrarAccionAsignar
        holder.binding.textRechazar.isVisible = mostrarAccionAsignar
        holder.binding.textRechazar.setOnClickListener { onRechazar?.invoke(solicitud) }

        holder.binding.textEditar.isVisible = false

        holder.binding.textAsignarMonto.setOnClickListener { onClick(solicitud) }
        holder.binding.root.setOnClickListener(null)
    }
}
