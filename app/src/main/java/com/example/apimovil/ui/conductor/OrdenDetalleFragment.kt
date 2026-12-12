package com.example.apimovil.ui.conductor

import android.content.ContentValues
import android.content.Context
import android.content.DialogInterface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.core.content.ContextCompat
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.bumptech.glide.Glide
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.load.model.LazyHeaders
import com.example.apimovil.BuildConfig
import com.example.apimovil.R
import com.example.apimovil.data.ApiClient
import com.example.apimovil.data.RelojServidor
import com.example.apimovil.data.SessionManager
import com.example.apimovil.data.models.DetalleOrden
import com.example.apimovil.data.models.Orden
import com.example.apimovil.databinding.DialogJustificacionTardanzaBinding
import com.example.apimovil.databinding.FragmentOrdenDetalleBinding
import com.example.apimovil.databinding.ItemLineaEvidenciaBinding
import com.example.apimovil.ui.common.*
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request

class OrdenDetalleFragment : Fragment(R.layout.fragment_orden_detalle) {

    private val model: ConductorViewModel by viewModels()
    private var _binding: FragmentOrdenDetalleBinding? = null
    private val binding get() = _binding!!

    private var contador: CountDownTimer? = null
    private var ordenActual: Orden? = null
    private var ultimaRecargaVencimientoMs: Long = 0L
    private var contadorEnRojo: Boolean? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentOrdenDetalleBinding.bind(view)
        binding.btnVolver.setOnClickListener { findNavController().navigateUp() }

        val ordenId = arguments?.getInt("ordenId") ?: -1
        if (!Validadores.idValido(ordenId)) {
            Toast.makeText(requireContext(), R.string.error_abrir_pantalla, Toast.LENGTH_SHORT).show()
            findNavController().navigateUp()
            return
        }

        model.cargarOrdenPorId(ordenId)

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.ordenEscaneada.collect { estado ->
                    binding.progress.isVisible = estado.loading
                    binding.btnEscanearDesdeDetalle.isEnabled = !estado.loading

                    // Para el conductor la API responde 404 cuando la orden ya venció (RF-16/RF-17)
                    if (estado.codigo == 404 && ordenActual != null) {
                        binding.textError.isVisible = false
                        mostrarOrdenNoDisponible()
                        return@collect
                    }

                    binding.textError.isVisible = estado.error != null
                    binding.textError.text = estado.error

                    estado.data?.let { orden ->
                        if (ordenActual?.id != orden.id) {
                            ultimaRecargaVencimientoMs = 0L
                        }
                        ordenActual = orden
                        pintarOrden(orden)
                    }
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.evidencia.collect { estado ->
                    if (estado.data != null) {
                        ordenActual = estado.data
                        pintarOrden(estado.data)
                        model.limpiarEvidencia()
                    }
                    if (estado.error != null) {
                        binding.textError.isVisible = true
                        binding.textError.text = estado.error
                        ordenActual?.id?.let { model.cargarOrdenPorId(it) }
                        model.limpiarEvidencia()
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        ordenActual?.id?.let { model.cargarOrdenPorId(it) }
    }

    private fun pintarOrden(orden: Orden) {
        binding.textNumeroOrden.text = getString(R.string.orden_numero, orden.numero_orden)

        binding.textEstado.text = etiquetaDeEstado(requireContext(), orden.estado)
        binding.textEstado.setBackgroundResource(fondoBadgeDeEstado(orden.estado))
        binding.textEstado.setTextColor(colorDeEstado(requireContext(), orden.estado))

        contador?.cancel()

        if (orden.estado == "pendiente") {
            binding.contenedorProtegido.isVisible = true
            binding.contenedorDetalleRevelado.isVisible = false
            binding.contenedorContador.isVisible = false
            binding.textMensajeFinal.isVisible = false
            binding.textAvisoRehabilitacion.isVisible = false
            binding.textPlazoRetiro.text = getString(
                R.string.plazo_de_retiro, formatoLegible(orden.vence_asignacion)
            )

            if (orden.sin_qr) {
                binding.textAyudaProtegida.text = getString(R.string.ayuda_orden_sin_qr)
                binding.btnEscanearDesdeDetalle.text = getString(R.string.abrir_orden)
                binding.btnEscanearDesdeDetalle.setOnClickListener {
                    MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.titulo_dialogo_abrir_orden)
                        .setMessage(R.string.mensaje_dialogo_abrir_orden)
                        .setPositiveButton(R.string.boton_abrir) { _, _ ->
                            model.abrirOrden(orden.id)
                        }
                        .setNegativeButton(R.string.cancelar, null)
                        .show()
                }
            } else {
                binding.textAyudaProtegida.text = getString(R.string.el_monto_y_gasolinera_tras_qr)
                binding.btnEscanearDesdeDetalle.text = getString(R.string.escanear_qr_de_gasolinera)
                binding.btnEscanearDesdeDetalle.setOnClickListener {
                    findNavController().navegarSeguro(R.id.escanearQrFragment)
                }
            }
            return
        }

        binding.contenedorProtegido.isVisible = false
        binding.contenedorDetalleRevelado.isVisible = true
        binding.textGasolinera.text = orden.gasolinera?.nombre ?: getString(R.string.no_disponible)
        binding.textDireccionGasolinera.text = orden.gasolinera?.direccion.orEmpty()

        val lineas = orden.detalles.orEmpty()
        val montoTotal = lineas.sumOf { it.monto }
        binding.textMontoTotal.text = getString(R.string.monto_total_lempiras, montoTotal)
        binding.textCantidadLineas.text = getString(R.string.distribuido_en_n_lineas, lineas.size)

        binding.contenedorLineas.removeAllViews()
        lineas.forEach { linea -> agregarVistaDeLinea(linea) }

        val todasLineasCompletas = lineas.isNotEmpty() && lineas.all { l ->
            val tiposSubidos = l.evidencias.map { it.tipo }.toSet()
            tiposSubidos.contains("bomba") && tiposSubidos.contains("tablero") && tiposSubidos.contains("tanque") && tiposSubidos.contains("factura")
        }

        when {
            esCompletada(orden.estado) -> {
                binding.contenedorContador.isVisible = false
                binding.textMensajeFinal.isVisible = true
                binding.textMensajeFinal.text = if (orden.estado == "completada_tarde") {
                    getString(R.string.orden_completada_tardio_mensaje)
                } else {
                    getString(R.string.orden_completada_mensaje)
                }
            }
            esAbierta(orden.estado) -> {
                if (todasLineasCompletas) {
                    binding.contenedorContador.isVisible = false
                    binding.textMensajeFinal.isVisible = true
                    binding.textMensajeFinal.text = getString(R.string.orden_completada_mensaje)
                } else {
                    binding.contenedorContador.isVisible = true
                    binding.textMensajeFinal.isVisible = false
                    iniciarContador(orden.vence_apertura)
                }
            }
            orden.estado == "vencida" -> {
                binding.contenedorContador.isVisible = false
                binding.textMensajeFinal.isVisible = true
                binding.textMensajeFinal.text = getString(R.string.orden_vencida_mensaje)
            }
            else -> {
                binding.contenedorContador.isVisible = false
                binding.textMensajeFinal.isVisible = false
            }
        }

        if (orden.estado == "abierta_tarde") {
            binding.textAvisoRehabilitacion.isVisible = true
            val aviso = getString(R.string.aviso_orden_rehabilitada_conductor)
            val motivo = if (!orden.justificacion.isNullOrBlank()) {
                "\n" + getString(R.string.motivo_rehabilitacion, orden.justificacion)
            } else ""
            binding.textAvisoRehabilitacion.text = "$aviso$motivo"
        } else {
            binding.textAvisoRehabilitacion.isVisible = false
        }
    }

    private fun agregarVistaDeLinea(linea: DetalleOrden) {
        val itemBinding = ItemLineaEvidenciaBinding.inflate(LayoutInflater.from(requireContext()), binding.contenedorLineas, false)

        val esMgp = linea.tipo_destino == "mgp" || linea.vehiculo_id == null
        val etiquetaDestino = if (!esMgp) {
            linea.vehiculo?.placa ?: getString(R.string.vehiculo)
        } else {
            linea.descripcion_mgp ?: getString(R.string.planta_generadora)
        }

        itemBinding.textDestino.text = "$etiquetaDestino (${linea.tipo_combustible})"
        itemBinding.textMonto.text = getString(R.string.monto_lempiras, linea.monto)

        val lineasList = ordenActual?.detalles.orEmpty()
        val todasCompletas = lineasList.isNotEmpty() && lineasList.all { l ->
            val tiposSubidos = l.evidencias.map { it.tipo }.toSet()
            tiposSubidos.contains("bomba") && tiposSubidos.contains("tablero") && tiposSubidos.contains("tanque") && tiposSubidos.contains("factura")
        }
        val isOpen = esAbierta(ordenActual?.estado) && !todasCompletas

        val evidenciasMap = linea.evidencias.associateBy { it.tipo }

        fun isSubido(tipo: String): Boolean {
            return evidenciasMap.containsKey(tipo)
        }

        fun getUrlOrUri(tipo: String): Any? {
            val ev = evidenciasMap[tipo]
            return ev?.url
        }

        val bombaSubida = isSubido("bomba")
        val tableroSubida = isSubido("tablero")
        val tanqueSubida = isSubido("tanque")
        val facturaSubida = isSubido("factura")

        // 1. Bomba
        itemBinding.btnBomba.isVisible = isOpen && !bombaSubida
        itemBinding.textBombaListo.isVisible = bombaSubida
        itemBinding.textBombaListo.text = if (bombaSubida) getString(R.string.ver_evidencia) else ""
        itemBinding.btnBomba.setOnClickListener { pedirPermisoYAbrirCamara(linea.id, "bomba", esMgp) }
        itemBinding.textBombaListo.setOnClickListener {
            getUrlOrUri("bomba")?.let { target -> mostrarDialogoVerEvidencia(target) }
        }

        // 2. Tablero
        itemBinding.textTableroLabel.text = getString(R.string.foto_tablero)
        itemBinding.btnTablero.isVisible = isOpen && !tableroSubida
        itemBinding.textTableroListo.isVisible = tableroSubida
        itemBinding.textTableroListo.text = if (tableroSubida) getString(R.string.ver_evidencia) else ""
        itemBinding.btnTablero.setOnClickListener { pedirPermisoYAbrirCamara(linea.id, "tablero", esMgp) }
        itemBinding.textTableroListo.setOnClickListener {
            getUrlOrUri("tablero")?.let { target -> mostrarDialogoVerEvidencia(target) }
        }

        // 3. Tanque
        itemBinding.btnTanque.isVisible = isOpen && !tanqueSubida
        itemBinding.textTanqueListo.isVisible = tanqueSubida
        itemBinding.textTanqueListo.text = if (tanqueSubida) getString(R.string.ver_evidencia) else ""
        itemBinding.btnTanque.setOnClickListener { pedirPermisoYAbrirCamara(linea.id, "tanque", esMgp) }
        itemBinding.textTanqueListo.setOnClickListener {
            getUrlOrUri("tanque")?.let { target -> mostrarDialogoVerEvidencia(target) }
        }

        // 4. Factura
        itemBinding.btnFactura.isVisible = isOpen && !facturaSubida
        itemBinding.textFacturaListo.isVisible = facturaSubida
        itemBinding.textFacturaListo.text = if (facturaSubida) getString(R.string.ver_evidencia) else ""
        itemBinding.btnFactura.setOnClickListener { pedirPermisoYAbrirCamara(linea.id, "factura", esMgp) }
        itemBinding.textFacturaListo.setOnClickListener {
            getUrlOrUri("factura")?.let { target -> mostrarDialogoVerEvidencia(target) }
        }

        binding.contenedorLineas.addView(itemBinding.root)
    }

    private fun mostrarDialogoVerEvidencia(target: Any) {
        val context = requireContext()
        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 48, 48, 48)
        }

        val imageView = ImageView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                750
            ).apply {
                setMargins(0, 0, 0, 32)
            }
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
        }

        if (target is String) {
            val urlNormalizada = normalizarUrlApi(target)
            if (!esUrlDeApi(urlNormalizada)) {
                Toast.makeText(context, R.string.error_foto_direccion_invalida, Toast.LENGTH_SHORT).show()
                return
            }

            val token = SessionManager.token
            val glideUrl = GlideUrl(
                urlNormalizada,
                LazyHeaders.Builder()
                    .addHeader("Authorization", "Bearer $token")
                    .build()
            )
            Glide.with(context)
                .load(glideUrl)
                .placeholder(android.R.drawable.ic_menu_gallery)
                .error(android.R.drawable.ic_dialog_alert)
                .into(imageView)
        } else if (target is Uri) {
            Glide.with(context)
                .load(target)
                .placeholder(android.R.drawable.ic_menu_gallery)
                .error(android.R.drawable.ic_dialog_alert)
                .into(imageView)
        }

        layout.addView(imageView)

        if (target is String) {
            val urlNormalizada = normalizarUrlApi(target)
            if (esUrlDeApi(urlNormalizada)) {
                val btnDescargar = MaterialButton(context).apply {
                    text = getString(R.string.descargar_foto)
                    setIconResource(android.R.drawable.ic_menu_save)
                    setOnClickListener {
                        descargarFoto(urlNormalizada)
                    }
                }
                layout.addView(btnDescargar)
            }
        }

        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.evidencia)
            .setView(layout)
            .setPositiveButton(R.string.aceptar, null)
            .show()
    }

    private fun descargarFoto(urlEvidencia: String) {
        val urlNormalizada = normalizarUrlApi(urlEvidencia)
        if (!esUrlDeApi(urlNormalizada)) {
            Toast.makeText(requireContext(), R.string.error_foto_direccion_invalida, Toast.LENGTH_SHORT).show()
            return
        }

        val context = requireContext()
        Toast.makeText(context, R.string.descargando_foto, Toast.LENGTH_SHORT).show()

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val token = SessionManager.token
                val request = Request.Builder()
                    .url(urlNormalizada)
                    .addHeader("Authorization", "Bearer $token")
                    .build()
                val response = ApiClient.client.newCall(request).execute()
                if (response.isSuccessful) {
                    val body = response.body
                    if (body != null) {
                        val bytes = body.bytes()
                        val filename = nombreArchivoSeguro("evidencia_${System.currentTimeMillis()}") + ".jpg"
                        val saved = saveImageToGalleryOrDownloads(context, bytes, filename)
                        withContext(Dispatchers.Main) {
                            if (saved) {
                                Toast.makeText(context, R.string.foto_descargada_exito, Toast.LENGTH_LONG).show()
                            } else {
                                Toast.makeText(context, R.string.error_guardar_foto, Toast.LENGTH_SHORT).show()
                            }
                        }
                    } else {
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, R.string.respuesta_sin_datos, Toast.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, context.getString(R.string.error_descargar_codigo, response.code), Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                if (BuildConfig.DEBUG) {
                    Log.w("OrdenDetalleFragment", "Error al descargar foto: ${e.javaClass.simpleName}")
                }
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, context.getString(R.string.error_generico, mensajeDeError(e)), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun saveImageToGalleryOrDownloads(context: Context, bytes: ByteArray, filename: String): Boolean {
        return try {
            val contentValues = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/GestcomEvidencias")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { outputStream ->
                    outputStream.write(bytes)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    contentValues.clear()
                    contentValues.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, contentValues, null, null)
                }
                true
            } else {
                false
            }
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.w("OrdenDetalleFragment", "Error al guardar en galería: ${e.javaClass.simpleName}")
            }
            false
        }
    }

    private fun pedirPermisoYAbrirCamara(detalleId: Int, tipo: String, esPlanta: Boolean = false) {
        val orden = ordenActual
        if (orden?.estado == "abierta_tarde" && orden.justificacion.isNullOrBlank()) {
            val context = requireContext()
            val dialogBinding = DialogJustificacionTardanzaBinding.inflate(LayoutInflater.from(context))

            dialogBinding.inputJustificacion.addTextChangedListener {
                dialogBinding.layoutJustificacion.error = null
            }

            val dialog = MaterialAlertDialogBuilder(context)
                .setView(dialogBinding.root)
                .setPositiveButton(R.string.continuar, null)
                .setNegativeButton(R.string.cancelar, null)
                .create()

            dialog.setOnShowListener {
                val btnContinuar = dialog.getButton(DialogInterface.BUTTON_POSITIVE)
                btnContinuar.setOnClickListener {
                    val justifInput = dialogBinding.inputJustificacion.text?.toString()
                    val resJustif = Validadores.textoLibre(justifInput, "la justificación de la entrega tardía", 5, 500, esObligatorio = true)
                    if (!resJustif.esOk) {
                        dialogBinding.layoutJustificacion.error = resJustif.mensajeError()
                        return@setOnClickListener
                    }
                    dialogBinding.layoutJustificacion.error = null
                    dialog.dismiss()
                    irAInstruccion(detalleId, tipo, resJustif.valorOrNull(), esPlanta)
                }
            }
            dialog.show()
        } else {
            irAInstruccion(detalleId, tipo, null, esPlanta)
        }
    }

    private fun irAInstruccion(
        detalleId: Int,
        tipo: String,
        justificacion: String?,
        esPlanta: Boolean = false
    ) {
        val bundle = Bundle().apply {
            putInt("detalleId", detalleId)
            putInt("ordenId", ordenActual?.id ?: -1)
            putString("tipo", tipo)
            putString("justificacionTardanza", justificacion)
            putBoolean("esPlanta", esPlanta)
        }
        findNavController().navegarSeguro(R.id.instruccionEvidenciaFragment, bundle)
    }

    private fun recargarPorVencimiento() {
        val ahora = System.currentTimeMillis()
        if (ahora - ultimaRecargaVencimientoMs >= 5000L) {
            ultimaRecargaVencimientoMs = ahora
            ordenActual?.id?.let { model.cargarOrdenPorId(it) }
        }
    }

    // La orden venció mientras el conductor la tenía abierta: se quitan los botones de subir
    private fun mostrarOrdenNoDisponible() {
        contador?.cancel()
        val b = _binding ?: return
        b.textEstado.text = etiquetaDeEstado(requireContext(), "vencida")
        b.textEstado.setBackgroundResource(fondoBadgeDeEstado("vencida"))
        b.textEstado.setTextColor(colorDeEstado(requireContext(), "vencida"))
        b.contenedorContador.isVisible = false
        b.contenedorProtegido.isVisible = false
        b.contenedorDetalleRevelado.isVisible = false
        b.textAvisoRehabilitacion.isVisible = false
        b.textMensajeFinal.isVisible = true
        b.textMensajeFinal.text = getString(R.string.orden_ya_no_disponible)
    }

    private fun iniciarContador(venceAperturaIso: String?) {
        if (venceAperturaIso == null) return
        val venceEn = parseFechaIso(venceAperturaIso).time
        // Se usa la hora del servidor (RF-15): si el reloj del teléfono está mal, el contador no se corre
        val restante = venceEn - RelojServidor.ahoraMs()

        if (restante <= 0) {
            actualizarEstiloContador(urgente = true)
            binding.textContador.text = getString(R.string.tiempo_agotado)
            recargarPorVencimiento()
            return
        }

        actualizarEstiloContador(urgente = restante <= 5L * 60L * 1000L)
        contador = object : CountDownTimer(restante, 1000) {
            override fun onTick(msRestante: Long) {
                actualizarEstiloContador(urgente = msRestante <= 5L * 60L * 1000L)
                val minutos = (msRestante / 1000) / 60
                val segundos = (msRestante / 1000) % 60
                binding.textContador.text = getString(
                    R.string.tiempo_restante,
                    minutos.toString().padStart(2, '0'),
                    segundos.toString().padStart(2, '0')
                )
            }

            override fun onFinish() {
                actualizarEstiloContador(urgente = true)
                binding.textContador.text = getString(R.string.tiempo_agotado)
                recargarPorVencimiento()
            }
        }.start()
    }

    private fun actualizarEstiloContador(urgente: Boolean) {
        if (contadorEnRojo == urgente) return
        contadorEnRojo = urgente

        val colorFondo = ContextCompat.getColor(
            requireContext(),
            if (urgente) R.color.estado_vencida_fondo else R.color.advertencia_fondo,
        )
        val colorTexto = ContextCompat.getColor(
            requireContext(),
            if (urgente) R.color.estado_vencida else R.color.advertencia_texto,
        )
        val colorSecundario = ContextCompat.getColor(
            requireContext(),
            if (urgente) R.color.contador_urgente_texto_secundario else R.color.advertencia_texto_secundario,
        )

        binding.contenedorContador.setCardBackgroundColor(colorFondo)
        binding.iconContador.imageTintList = android.content.res.ColorStateList.valueOf(colorTexto)
        binding.textContador.setTextColor(colorTexto)
        binding.textDetalleContador.setTextColor(colorSecundario)
        binding.textExpiraContador.setTextColor(colorSecundario)
    }

    override fun onDestroyView() {
        contador?.cancel()
        contadorEnRojo = null
        ultimaRecargaVencimientoMs = 0L
        _binding = null
        super.onDestroyView()
    }
}
