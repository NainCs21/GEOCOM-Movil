package com.example.apimovil.ui.admin

import android.content.ContentValues
import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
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
import com.example.apimovil.data.SessionManager
import com.example.apimovil.data.models.DetalleOrden
import com.example.apimovil.data.models.LecturaRendimientoVehiculo
import com.example.apimovil.data.models.Orden
import com.example.apimovil.databinding.DialogRehabilitarOrdenBinding
import com.example.apimovil.databinding.FragmentOrdenDetalleBinding
import com.example.apimovil.databinding.ItemLineaEvidenciaBinding
import com.example.apimovil.ui.common.*
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.util.Locale

class OrdenDetalleAdminFragment : Fragment(R.layout.fragment_orden_detalle) {

    private val model: AdminViewModel by viewModels()
    private var _binding: FragmentOrdenDetalleBinding? = null
    private val binding get() = _binding!!

    private var pdfFacturaTemporal: File? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentOrdenDetalleBinding.bind(view)
        binding.btnVolver.setOnClickListener { findNavController().navigateUp() }

        val ordenId = arguments?.getInt("ordenId") ?: -1
        if (!Validadores.idValido(ordenId)) {
            Toast.makeText(requireContext(), R.string.error_abrir_pantalla, Toast.LENGTH_SHORT).show()
            findNavController().navigateUp()
            return
        }

        cargarOrden(ordenId)
    }

    private fun cargarOrden(ordenId: Int) {
        viewLifecycleOwner.lifecycleScope.launch {
            binding.progress.isVisible = true
            binding.textError.isVisible = false
            try {
                val orden = withContext(Dispatchers.IO) { ApiClient.api.verOrden(ordenId) }
                val b = _binding ?: return@launch
                b.progress.isVisible = false
                pintarOrden(orden)
            } catch (e: CancellationException) {
                // Se salió de la pantalla mientras cargaba: no se toca la vista (antes crasheaba)
                throw e
            } catch (e: Exception) {
                val b = _binding ?: return@launch
                b.progress.isVisible = false
                b.textError.isVisible = true
                b.textError.text = mensajeDeError(e)
            }
        }
    }

    private fun pintarOrden(orden: Orden) {
        binding.textNumeroOrden.text = getString(R.string.orden_numero, orden.numero_orden)

        binding.textEstado.text = etiquetaDeEstado(requireContext(), orden.estado)
        binding.textEstado.setBackgroundResource(fondoBadgeDeEstado(orden.estado))
        binding.textEstado.setTextColor(colorDeEstado(requireContext(), orden.estado))

        binding.contenedorContador.isVisible = false
        binding.contenedorProtegido.isVisible = false
        binding.contenedorDetalleRevelado.isVisible = true

        binding.textGasolinera.text = orden.gasolinera?.nombre ?: getString(R.string.no_disponible)
        binding.textDireccionGasolinera.text = orden.gasolinera?.direccion.orEmpty()

        val lineas = orden.detalles.orEmpty()
        val montoTotal = lineas.sumOf { it.monto }
        val totalGalones = lineas.mapNotNull { it.galones_estimados }.sum()
        val montoStr = getString(R.string.monto_total_lempiras, montoTotal)
        binding.textMontoTotal.text = if (totalGalones > 0.0) {
            "$montoStr\n${getString(R.string.estimacion_total_galones, totalGalones)}"
        } else {
            montoStr
        }
        binding.textCantidadLineas.text = getString(R.string.distribuido_en_n_lineas, lineas.size)

        binding.contenedorLineas.removeAllViews()
        lineas.forEach { linea -> agregarVistaDeLinea(linea) }

        // Rehabilitar es acción de administrador (RF-18); el supervisor solo consulta (RF-02)
        binding.btnRehabilitar.isVisible = orden.estado == "vencida" && SessionManager.esAdmin
        binding.btnRehabilitar.setOnClickListener {
            mostrarDialogoRehabilitar(orden.id)
        }

        // Solo el administrador corrige órdenes, y solo mientras están pendientes (antes de que el conductor la abra)
        binding.btnEditarOrden.isVisible = orden.estado == "pendiente" && SessionManager.esAdmin
        binding.btnEditarOrden.setOnClickListener {
            val bundle = Bundle().apply { putInt("ordenId", orden.id) }
            findNavController().navegarSeguro(R.id.asignarMontoFragment, bundle)
        }

        if (esCompletada(orden.estado)) {
            binding.textMensajeFinal.isVisible = true
            binding.textMensajeFinal.text = if (orden.estado == "completada_tarde") {
                getString(R.string.orden_completada_tardio_mensaje)
            } else {
                getString(R.string.orden_completada_mensaje)
            }
        } else if (orden.estado == "vencida") {
            binding.textMensajeFinal.isVisible = true
            binding.textMensajeFinal.text = getString(R.string.orden_vencida_mensaje)
        } else {
            binding.textMensajeFinal.isVisible = false
        }

        if (!orden.justificacion.isNullOrBlank() && esTarde(orden.estado)) {
            binding.textJustificacionRehabilitacion.isVisible = true
            binding.textJustificacionRehabilitacion.text = getString(R.string.justificacion_conductor_label, orden.justificacion)
        } else if (orden.estado == "abierta_tarde" && orden.justificacion.isNullOrBlank()) {
            binding.textJustificacionRehabilitacion.isVisible = true
            binding.textJustificacionRehabilitacion.text = getString(R.string.conductor_aun_no_justificacion)
        } else {
            binding.textJustificacionRehabilitacion.isVisible = false
        }

        if (esCompletada(orden.estado)) {
            configurarBotonFacturaPdf(orden)
        } else {
            binding.btnExportarPdf.isVisible = false
            binding.btnVerFacturaPdf.isVisible = false
        }
    }

    private fun configurarBotonFacturaPdf(orden: Orden) {
        val abrirFacturaPdf = {
            viewLifecycleOwner.lifecycleScope.launch {
                binding.btnExportarPdf.isEnabled = false
                binding.btnVerFacturaPdf.isEnabled = false

                val pdfFile = pdfFacturaTemporal ?: generarFacturaPdf(requireContext(), orden)
                pdfFacturaTemporal = pdfFile

                if (pdfFile != null && pdfFile.exists()) {
                    val numSeguro = nombreArchivoSeguro(orden.numero_orden)
                    guardarFacturaEnDescargas(requireContext(), pdfFile, numSeguro)
                    try {
                        val uri = FileProvider.getUriForFile(
                            requireContext(),
                            "${requireContext().packageName}.fileprovider",
                            pdfFile
                        )
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/pdf"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(intent, "Compartir Factura PDF"))
                    } catch (_: Exception) {
                        Toast.makeText(requireContext(), R.string.error_abrir_pdf, Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Toast.makeText(requireContext(), R.string.error_generar_factura_pdf, Toast.LENGTH_SHORT).show()
                }

                binding.btnExportarPdf.isEnabled = true
                binding.btnVerFacturaPdf.isEnabled = true
            }
        }

        binding.btnExportarPdf.isVisible = true
        binding.btnExportarPdf.setOnClickListener { abrirFacturaPdf() }

        binding.btnVerFacturaPdf.isVisible = true
        binding.btnVerFacturaPdf.setOnClickListener { abrirFacturaPdf() }
    }

    private fun guardarFacturaEnDescargas(context: Context, sourceFile: File, numeroOrden: String): Boolean {
        return try {
            val nameSeguro = nombreArchivoSeguro(numeroOrden)
            val filename = "factura_orden_$nameSeguro.pdf"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val contentValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/GestcomFacturas")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }

                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { outputStream ->
                        sourceFile.inputStream().use { inputStream ->
                            inputStream.copyTo(outputStream)
                        }
                    }
                    contentValues.clear()
                    contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, contentValues, null, null)
                    true
                } else {
                    false
                }
            } else {
                val targetDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val targetFile = File(targetDir, filename)
                sourceFile.copyTo(targetFile, overwrite = true)
                true
            }
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) {
                Log.w("OrdenDetalleAdminFragment", "Error al guardar factura en descargas: ${e.javaClass.simpleName}")
            }
            false
        }
    }

    private fun mostrarDialogoRehabilitar(ordenId: Int) {
        val dialogBinding = DialogRehabilitarOrdenBinding.inflate(LayoutInflater.from(requireContext()))
        var jobRehabilitacion: Job? = null
        var isEnviando = false

        dialogBinding.inputHoras.addTextChangedListener { dialogBinding.layoutHoras.error = null }
        val opcionesHoras = HorasVigencia.entries.map { getString(it.etiqueta) }
        dialogBinding.inputHoras.setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, opcionesHoras))

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setView(dialogBinding.root)
            .setPositiveButton(R.string.confirmar, null)
            .setNegativeButton(R.string.cancelar, null)
            .create()

        dialog.setOnDismissListener {
            jobRehabilitacion?.cancel()
            model.limpiarRehabilitacion()
        }

        dialog.setOnShowListener {
            val btnConfirmar = dialog.getButton(DialogInterface.BUTTON_POSITIVE)
            btnConfirmar.setOnClickListener {
                if (isEnviando) return@setOnClickListener

                val horasSel = HorasVigencia.desdeTexto(dialogBinding.inputHoras.text?.toString()) { getString(it) }
                if (horasSel == null) {
                    dialogBinding.layoutHoras.error = getString(R.string.error_selecciona_horas_vigencia)
                    return@setOnClickListener
                } else {
                    dialogBinding.layoutHoras.error = null
                }

                isEnviando = true
                dialog.setCancelable(false)
                dialog.setCanceledOnTouchOutside(false)
                dialogBinding.progressDialog.isVisible = true
                dialogBinding.textErrorDialog.isVisible = false
                dialog.getButton(DialogInterface.BUTTON_POSITIVE)?.isEnabled = false
                dialog.getButton(DialogInterface.BUTTON_NEGATIVE)?.isEnabled = false
                dialogBinding.inputHoras.isEnabled = false

                model.rehabilitarOrden(ordenId, horasSel.horas) {
                    // Success callback
                }
            }
        }

        jobRehabilitacion = viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.rehabilitacion.collect { estado ->
                    if (estado.loading) {
                        isEnviando = true
                        dialog.setCancelable(false)
                        dialog.setCanceledOnTouchOutside(false)
                        dialogBinding.progressDialog.isVisible = true
                    } else if (estado.error != null) {
                        isEnviando = false
                        dialog.setCancelable(true)
                        dialog.setCanceledOnTouchOutside(true)
                        dialogBinding.progressDialog.isVisible = false
                        dialogBinding.textErrorDialog.isVisible = true
                        dialogBinding.textErrorDialog.text = estado.error
                        dialog.getButton(DialogInterface.BUTTON_POSITIVE)?.isEnabled = true
                        dialog.getButton(DialogInterface.BUTTON_NEGATIVE)?.isEnabled = true
                        dialogBinding.inputHoras.isEnabled = true
                    } else if (estado.data == true) {
                        isEnviando = false
                        dialog.setCancelable(true)
                        dialog.setCanceledOnTouchOutside(true)
                        dialogBinding.progressDialog.isVisible = false
                        Toast.makeText(requireContext(), R.string.orden_rehabilitada, Toast.LENGTH_SHORT).show()
                        dialog.dismiss()
                        cargarOrden(ordenId)
                    }
                }
            }
        }

        dialog.show()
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

        val vehiculo = linea.vehiculo
        val vehiculoId = if (!esMgp) vehiculo?.id ?: linea.vehiculo_id else null
        if (vehiculoId != null) {
            itemBinding.textTituloHistorialRendimiento.isVisible = true
            itemBinding.textEstadoHistorialRendimiento.isVisible = true
            itemBinding.textEstadoHistorialRendimiento.setText(R.string.historial_rendimiento_cargando)
            cargarHistorialRendimiento(vehiculoId, linea.id, itemBinding)
        } else {
            itemBinding.textDatosRendimiento.isVisible = false
            itemBinding.textTituloHistorialRendimiento.isVisible = false
            itemBinding.textEstadoHistorialRendimiento.isVisible = false
            itemBinding.chartHistorialRendimiento.isVisible = false
        }

        if (linea.galones_estimados != null) {
            val gal = linea.galones_estimados
            val km = linea.km_estimados
            val precio = linea.precio_galon
            val textoEst = if (km != null && precio != null) {
                String.format(Locale.US, "≈ %.2f gal · ≈ %.0f km · L %.2f/gal", gal, km, precio)
            } else if (precio != null) {
                String.format(Locale.US, "≈ %.2f gal · L %.2f/gal", gal, precio)
            } else {
                String.format(Locale.US, "≈ %.2f gal", gal)
            }
            itemBinding.textEstimacion.isVisible = true
            itemBinding.textEstimacion.text = textoEst
        } else {
            itemBinding.textEstimacion.isVisible = false
        }

        val evidenciasMap = linea.evidencias.associateBy { it.tipo }
        val evBomba = evidenciasMap["bomba"]
        val evTablero = evidenciasMap["tablero"]
        val evTanque = evidenciasMap["tanque"]
        val evFactura = evidenciasMap["factura"]

        // Admin: modo consulta (ver evidencias subidas)
        // 1. Bomba
        itemBinding.btnBomba.isVisible = false
        itemBinding.textBombaListo.isVisible = true
        itemBinding.textBombaListo.text = if (evBomba != null) getString(R.string.ver_evidencia) else getString(R.string.sin_evidencia)
        itemBinding.textBombaListo.setOnClickListener {
            evBomba?.url?.let { url -> mostrarDialogoVerEvidencia(url) }
        }

        // 2. Tablero
        itemBinding.textTableroLabel.text = getString(R.string.foto_tablero)
        itemBinding.btnTablero.isVisible = false
        itemBinding.textTableroListo.isVisible = true
        itemBinding.textTableroListo.text = if (evTablero != null) getString(R.string.ver_evidencia) else getString(R.string.sin_evidencia)
        itemBinding.textTableroListo.setOnClickListener {
            evTablero?.url?.let { url -> mostrarDialogoVerEvidencia(url) }
        }

        // 3. Tanque
        itemBinding.btnTanque.isVisible = false
        itemBinding.textTanqueListo.isVisible = true
        itemBinding.textTanqueListo.text = if (evTanque != null) getString(R.string.ver_evidencia) else getString(R.string.sin_evidencia)
        itemBinding.textTanqueListo.setOnClickListener {
            evTanque?.url?.let { url -> mostrarDialogoVerEvidencia(url) }
        }

        // 4. Factura
        itemBinding.btnFactura.isVisible = false
        itemBinding.textFacturaListo.isVisible = true
        itemBinding.textFacturaListo.text = if (evFactura != null) getString(R.string.ver_evidencia) else getString(R.string.sin_evidencia)
        itemBinding.textFacturaListo.setOnClickListener {
            evFactura?.url?.let { url -> mostrarDialogoVerEvidencia(url) }
        }

        binding.contenedorLineas.addView(itemBinding.root)
    }

    private fun cargarHistorialRendimiento(
        vehiculoId: Int,
        detalleOrdenId: Int,
        itemBinding: ItemLineaEvidenciaBinding,
    ) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val historial = withContext(Dispatchers.IO) {
                    ApiClient.api.historialRendimientosVehiculo(vehiculoId, limite = 100)
                }
                if (_binding == null) return@launch

                val lecturaOrden = historial.data.firstOrNull { it.detalle_orden_id == detalleOrdenId }
                pintarLecturaRendimientoOrden(itemBinding, lecturaOrden)

                val puntos = historial.data.filter {
                    it.valido && it.rendimiento_km_litro != null && it.rendimiento_km_litro > 0.0
                }
                if (puntos.isEmpty()) {
                    itemBinding.chartHistorialRendimiento.isVisible = false
                    itemBinding.textEstadoHistorialRendimiento.setText(R.string.historial_rendimiento_sin_datos)
                    itemBinding.textEstadoHistorialRendimiento.isVisible = true
                } else {
                    val color = ContextCompat.getColor(requireContext(), R.color.marca)
                    itemBinding.chartHistorialRendimiento.apply {
                        horizontal = false
                        decimalesValor = 1
                        setDatos(puntos.takeLast(12).map { lectura ->
                            BarChartView.Barra(
                                etiqueta = etiquetaLecturaRendimiento(lectura),
                                valor = lectura.rendimiento_km_litro!!,
                                color = color,
                            )
                        })
                        isVisible = true
                    }
                    itemBinding.textEstadoHistorialRendimiento.isVisible = false
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (_binding == null) return@launch
                itemBinding.chartHistorialRendimiento.isVisible = false
                itemBinding.textEstadoHistorialRendimiento.setText(R.string.historial_rendimiento_error)
                itemBinding.textEstadoHistorialRendimiento.isVisible = true
                itemBinding.textDatosRendimiento.isVisible = false
            }
        }
    }

    private fun pintarLecturaRendimientoOrden(
        itemBinding: ItemLineaEvidenciaBinding,
        lectura: LecturaRendimientoVehiculo?,
    ) {
        val kilometraje = lectura?.kilometraje?.let { String.format(Locale.US, "%,d km", it) }
            ?: getString(R.string.no_disponible)
        val rendimientoValor = lectura?.rendimiento_km_litro
        val rendimientoValido = lectura?.valido == true
        val rendimiento = when {
            rendimientoValor != null && rendimientoValido -> getString(
                R.string.rendimiento_km_litro_corto,
                String.format(Locale.US, "%.1f", rendimientoValor),
            )
            rendimientoValor != null -> getString(R.string.rendimiento_lectura_excluida)
            else -> getString(R.string.rendimiento_pendiente)
        }

        itemBinding.textDatosRendimiento.text = getString(
            R.string.orden_lectura_rendimiento,
            kilometraje,
            rendimiento,
        )
        itemBinding.textDatosRendimiento.isVisible = true
    }

    private fun etiquetaLecturaRendimiento(lectura: LecturaRendimientoVehiculo): String {
        if (lectura.origen == "inicial") return "Base"
        return lectura.numero_orden?.takeLast(5)
            ?: lectura.fecha_lectura?.substringBefore('T')?.takeLast(5)
            ?: "Lectura ${lectura.id}"
    }

    private fun mostrarDialogoVerEvidencia(urlEvidencia: String) {
        val urlNormalizada = normalizarUrlApi(urlEvidencia)
        val context = requireContext()

        if (!esUrlDeApi(urlNormalizada)) {
            Toast.makeText(context, R.string.error_foto_direccion_invalida, Toast.LENGTH_SHORT).show()
            return
        }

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

        layout.addView(imageView)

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
                    Log.w("OrdenDetalleAdminFragment", "Error al descargar foto: ${e.javaClass.simpleName}")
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
                Log.w("OrdenDetalleAdminFragment", "Error al guardar foto: ${e.javaClass.simpleName}")
            }
            false
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
