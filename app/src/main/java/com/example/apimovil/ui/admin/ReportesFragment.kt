package com.example.apimovil.ui.admin

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.apimovil.R
import com.example.apimovil.data.SessionManager
import com.example.apimovil.databinding.FragmentReportesBinding
import com.example.apimovil.ui.common.*
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale

class ReportesFragment : Fragment(R.layout.fragment_reportes) {

    private val model: AdminViewModel by viewModels()
    private var _binding: FragmentReportesBinding? = null
    private val binding get() = _binding!!
    private var ultimoError: String? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentReportesBinding.bind(view)
        binding.recycler.layoutManager = LinearLayoutManager(requireContext())

        val bottomNav = binding.root.findViewById<BottomNavigationView>(R.id.incluirNavInferior)
            ?: binding.root.findViewById<BottomNavigationView>(R.id.bottomNavAdmin)
        if (SessionManager.esAdmin) {
            bottomNav?.menu?.clear()
            bottomNav?.inflateMenu(R.menu.bottom_nav_admin)
            bottomNav?.configurarNavegacionAdmin(findNavController(), R.id.reportesFragment)
            bottomNav?.vincularBadgeAvisos(viewLifecycleOwner, R.id.nav_mas)
            bottomNav?.vincularBadgeSolicitudes(viewLifecycleOwner, R.id.nav_solicitudes, model.solicitudesPendientes.map { it.data?.size ?: 0 })
            model.cargarSolicitudesPendientes()
        } else {
            bottomNav?.menu?.clear()
            bottomNav?.inflateMenu(R.menu.bottom_nav_supervisor)
            bottomNav?.configurarNavegacionSupervisor(findNavController(), R.id.reportesFragment)
            bottomNav?.vincularBadgeAvisos(viewLifecycleOwner, R.id.nav_avisos)
        }

        binding.btnVolver.setOnClickListener { findNavController().navigateUp() }
        binding.btnPeriodo.text = model.periodoSeleccionadoEtiqueta

        binding.chartMesesGeneral.prefijoValor = "L. "
        binding.chartMesesGeneral.decimalesValor = 2
        binding.chartRankingGeneral.prefijoValor = "L. "
        binding.chartRankingGeneral.decimalesValor = 2

        binding.toggleReporte.check(if (model.reportePorConductor) R.id.btnPorConductor else R.id.btnPorGasolinera)
        actualizarBotonFiltroEntidad()

        binding.btnPeriodo.setOnClickListener {
            mostrarSelectorPeriodo(this) { desde, hasta, etiqueta ->
                model.periodoSeleccionadoEtiqueta = etiqueta
                binding.btnPeriodo.text = etiqueta
                model.cargarListasSinFiltro(desde, hasta)
                cargarReporteActual(desde, hasta)
                cargarResumenActual(desde, hasta)
            }
        }

        binding.btnFiltroEntidad.setOnClickListener {
            val porConductor = model.reportePorConductor
            if (porConductor) {
                // Todos los conductores del catálogo, tengan o no órdenes en el periodo.
                // Si el catálogo aún no cargó, se usan los que trae el reporte.
                val catalogo = model.conductores.value.data.orEmpty()
                    .map { it.id to (it.usuario?.name ?: getString(R.string.conductor_numero, it.id)) }
                val delReporte = model.conductoresSinFiltro.value.map { it.conductor_id to it.nombre_conductor }
                val opciones = opcionesFiltro(catalogo, delReporte)
                val nombres = mutableListOf(getString(R.string.todos_los_conductores))
                nombres.addAll(opciones.map { it.second })
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.filtrar_por_conductor)
                    .setItems(nombres.toTypedArray()) { _, which ->
                        if (which == 0) {
                            model.conductorFiltroId = null
                            model.conductorFiltroNombre = null
                        } else {
                            val sel = opciones.getOrNull(which - 1)
                            if (sel != null) {
                                model.conductorFiltroId = sel.first
                                model.conductorFiltroNombre = sel.second
                            }
                        }
                        actualizarBotonFiltroEntidad()
                        cargarReporteActual(model.desdePeriodo, model.hastaPeriodo)
                        cargarResumenActual(model.desdePeriodo, model.hastaPeriodo)
                    }
                    .show()
            } else {
                // Todas las gasolineras del catálogo (incluida la Foránea), tengan o no órdenes en el periodo.
                val catalogo = model.gasolineras.value.data.orEmpty()
                    .map { it.id to it.nombre }
                val delReporte = model.gasolinerasSinFiltro.value.map { it.gasolinera_id to it.nombre_gasolinera }
                val opciones = opcionesFiltro(catalogo, delReporte)
                val nombres = mutableListOf(getString(R.string.todas_las_gasolineras))
                nombres.addAll(opciones.map { it.second })
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.filtrar_por_gasolinera)
                    .setItems(nombres.toTypedArray()) { _, which ->
                        if (which == 0) {
                            model.gasolineraFiltroId = null
                            model.gasolineraFiltroNombre = null
                        } else {
                            val sel = opciones.getOrNull(which - 1)
                            if (sel != null) {
                                model.gasolineraFiltroId = sel.first
                                model.gasolineraFiltroNombre = sel.second
                            }
                        }
                        actualizarBotonFiltroEntidad()
                        cargarReporteActual(model.desdePeriodo, model.hastaPeriodo)
                        cargarResumenActual(model.desdePeriodo, model.hastaPeriodo)
                    }
                    .show()
            }
        }

        binding.btnExportarPdf.setOnClickListener {
            val esConductor = model.reportePorConductor
            val titulo = if (esConductor) getString(R.string.reporte_consumo_conductor) else getString(R.string.reporte_consumo_gasolinera)
            val columnaEntidad = if (esConductor) "Conductor" else "Gasolinera"
            val textoPeriodo = if (model.desdePeriodo.isNullOrBlank() || model.hastaPeriodo.isNullOrBlank()) {
                ""
            } else {
                "${formatearFechaIsoShort(model.desdePeriodo)} al ${formatearFechaIsoShort(model.hastaPeriodo)}"
            }

            val filas = if (esConductor) {
                model.reporteConductor.value.data.orEmpty().map { FilaReportePdf(it.nombre_conductor, it.cantidad_ordenes, it.monto_total) }
            } else {
                model.reporteGasolinera.value.data.orEmpty().map { FilaReportePdf(it.nombre_gasolinera, it.cantidad_ordenes, it.monto_total) }
            }

            if (filas.isEmpty()) return@setOnClickListener

            val totalOrdenes = filas.sumOf { it.cantidadOrdenes }
            val montoTotal = filas.sumOf { it.montoTotal }
            val nombreGenerador = SessionManager.nombre

            binding.btnExportarPdf.isEnabled = false
            binding.btnExportarExcel.isEnabled = false
            binding.progress.isVisible = true

            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    val pdfFile = generarReportePdf(
                        context = requireContext(),
                        tituloReporte = titulo,
                        textoPeriodo = textoPeriodo,
                        nombreGenerador = nombreGenerador,
                        nombreColumnaEntidad = columnaEntidad,
                        filas = filas,
                        totalOrdenes = totalOrdenes,
                        montoTotalGeneral = montoTotal,
                        esConductor = esConductor,
                        desde = model.desdePeriodo,
                        hasta = model.hastaPeriodo,
                        resumen = model.reporteResumen.value.data,
                        nombreEntidadFiltro = if (esConductor) model.conductorFiltroNombre else model.gasolineraFiltroNombre
                    )

                    if (pdfFile != null && pdfFile.exists()) {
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
                        startActivity(Intent.createChooser(intent, "Compartir reporte"))
                    } else {
                        Toast.makeText(requireContext(), R.string.error_generar_pdf, Toast.LENGTH_SHORT).show()
                    }
                } catch (e: CancellationException) {
                    // Se salió de la pantalla mientras se generaba: no se toca la vista
                    throw e
                } catch (e: Exception) {
                    if (isAdded) Toast.makeText(requireContext(), mensajeDeError(e), Toast.LENGTH_SHORT).show()
                } finally {
                    _binding?.let { b ->
                        b.progress.isVisible = false
                        val dataNotEmpty = if (esConductor) model.reporteConductor.value.data.orEmpty().isNotEmpty() else model.reporteGasolinera.value.data.orEmpty().isNotEmpty()
                        b.btnExportarPdf.isEnabled = dataNotEmpty
                        b.btnExportarExcel.isEnabled = dataNotEmpty
                    }
                }
            }
        }

        binding.btnExportarExcel.setOnClickListener {
            val esConductor = model.reportePorConductor
            val condFiltro = if (esConductor) model.conductorFiltroId else null
            val gasFiltro = if (!esConductor) model.gasolineraFiltroId else null
            val nombreEntidadFiltro = if (esConductor) model.conductorFiltroNombre else model.gasolineraFiltroNombre

            val dataNotEmpty = if (esConductor) model.reporteConductor.value.data.orEmpty().isNotEmpty() else model.reporteGasolinera.value.data.orEmpty().isNotEmpty()
            if (!dataNotEmpty) return@setOnClickListener

            binding.btnExportarPdf.isEnabled = false
            binding.btnExportarExcel.isEnabled = false
            binding.progress.isVisible = true

            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    val file = generarReporteExcel(
                        context = requireContext(),
                        tipo = "resumen",
                        desde = model.desdePeriodo,
                        hasta = model.hastaPeriodo,
                        conductorId = condFiltro,
                        gasolineraId = gasFiltro,
                        nombreEntidad = nombreEntidadFiltro
                    )
                    if (file != null && file.exists()) {
                        val uri = FileProvider.getUriForFile(
                            requireContext(),
                            "${requireContext().packageName}.fileprovider",
                            file
                        )
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(intent, "Compartir reporte"))
                    } else {
                        Toast.makeText(requireContext(), getString(R.string.no_se_pudo_generar_excel), Toast.LENGTH_SHORT).show()
                    }
                } catch (e: CancellationException) {
                    // Se salió de la pantalla mientras se generaba: no se toca la vista
                    throw e
                } catch (e: Exception) {
                    if (isAdded) Toast.makeText(requireContext(), mensajeDeError(e), Toast.LENGTH_SHORT).show()
                } finally {
                    _binding?.let { b ->
                        b.progress.isVisible = false
                        b.btnExportarPdf.isEnabled = dataNotEmpty
                        b.btnExportarExcel.isEnabled = dataNotEmpty
                    }
                }
            }
        }

        // El filtro lista  el catálogo, no solo lo que tiene órdenes en el periodo
        if (model.conductores.value.data == null) model.cargarConductores()
        if (model.gasolineras.value.data == null) model.cargarGasolineras()
        model.cargarListasSinFiltro(model.desdePeriodo, model.hastaPeriodo)
        cargarReporteActual(model.desdePeriodo, model.hastaPeriodo)
        cargarResumenActual(model.desdePeriodo, model.hastaPeriodo)

        binding.btnPorConductor.setOnClickListener {
            model.reportePorConductor = true
            binding.toggleReporte.check(R.id.btnPorConductor)
            actualizarBotonFiltroEntidad()
            cargarReporteActual(model.desdePeriodo, model.hastaPeriodo)
            cargarResumenActual(model.desdePeriodo, model.hastaPeriodo)
        }
        binding.btnPorGasolinera.setOnClickListener {
            model.reportePorConductor = false
            binding.toggleReporte.check(R.id.btnPorGasolinera)
            actualizarBotonFiltroEntidad()
            cargarReporteActual(model.desdePeriodo, model.hastaPeriodo)
            cargarResumenActual(model.desdePeriodo, model.hastaPeriodo)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.reporteConductor.collect { estado ->
                    if (model.reportePorConductor) {
                        binding.progress.isVisible = estado.loading
                        val data = estado.data.orEmpty()
                        binding.textSinResultados.isVisible = (!estado.loading && estado.error == null && data.isEmpty())
                        val tieneDatos = !estado.loading && data.isNotEmpty()
                        binding.btnExportarPdf.isEnabled = tieneDatos
                        binding.btnExportarExcel.isEnabled = tieneDatos

                        binding.textTituloReporte.text = getString(R.string.reporte_consumo_conductor)
                        binding.textSubtituloPeriodo.text = if (model.desdePeriodo.isNullOrBlank() || model.hastaPeriodo.isNullOrBlank()) {
                            getString(R.string.ordenes_completadas_todo)
                        } else {
                            getString(R.string.ordenes_completadas_periodo, formatearFechaIsoShort(model.desdePeriodo), formatearFechaIsoShort(model.hastaPeriodo))
                        }

                        val totalOrdenes = data.sumOf { it.cantidad_ordenes }
                        val totalMonto = data.sumOf { it.monto_total }
                        val totalMontoFmt = String.format(Locale.US, "%,.2f", totalMonto)
                        binding.textTotalesGenerales.text = getString(R.string.resumen_ordenes_monto, totalOrdenes, totalMontoFmt)

                        val items = data.map {
                            val montoFmt = String.format(Locale.US, "%,.2f", it.monto_total)
                            FilaDoble(
                                id = it.conductor_id,
                                titulo = it.nombre_conductor,
                                subtitulo = getString(R.string.resumen_ordenes_monto_corto, it.cantidad_ordenes, montoFmt),
                                tintColor = PaletaGrafica.colorConductor(it.conductor_id)
                            )
                        }
                        binding.recycler.adapter = FilaDobleAdapter(items) { id, _ ->
                            val bundle = Bundle().apply {
                                putString("tipo", "conductor")
                                putInt("entidadId", id)
                                putString("desde", model.desdePeriodo)
                                putString("hasta", model.hastaPeriodo)
                                putString("etiqueta", model.periodoSeleccionadoEtiqueta)
                            }
                            findNavController().navegarSeguro(R.id.action_reportes_to_detalle, bundle)
                        }

                        val errorActual = estado.error
                        if (errorActual != null && data.isEmpty() && errorActual != ultimoError) {
                            Snackbar.make(binding.root, errorActual, Snackbar.LENGTH_INDEFINITE)
                                .setAction(R.string.reintentar) {
                                    cargarReporteActual(model.desdePeriodo, model.hastaPeriodo)
                                    cargarResumenActual(model.desdePeriodo, model.hastaPeriodo)
                                }
                                .show()
                        }
                        ultimoError = errorActual
                    }
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.reporteGasolinera.collect { estado ->
                    if (!model.reportePorConductor) {
                        binding.progress.isVisible = estado.loading
                        val data = estado.data.orEmpty()
                        binding.textSinResultados.isVisible = (!estado.loading && estado.error == null && data.isEmpty())
                        val tieneDatos = !estado.loading && data.isNotEmpty()
                        binding.btnExportarPdf.isEnabled = tieneDatos
                        binding.btnExportarExcel.isEnabled = tieneDatos

                        binding.textTituloReporte.text = getString(R.string.reporte_consumo_gasolinera)
                        binding.textSubtituloPeriodo.text = if (model.desdePeriodo.isNullOrBlank() || model.hastaPeriodo.isNullOrBlank()) {
                            getString(R.string.ordenes_completadas_todo)
                        } else {
                            getString(R.string.ordenes_completadas_periodo, formatearFechaIsoShort(model.desdePeriodo), formatearFechaIsoShort(model.hastaPeriodo))
                        }

                        val totalOrdenes = data.sumOf { it.cantidad_ordenes }
                        val totalMonto = data.sumOf { it.monto_total }
                        val totalMontoFmt = String.format(Locale.US, "%,.2f", totalMonto)
                        binding.textTotalesGenerales.text = getString(R.string.resumen_ordenes_monto, totalOrdenes, totalMontoFmt)

                        val items = data.map {
                            val montoFmt = String.format(Locale.US, "%,.2f", it.monto_total)
                            FilaDoble(
                                id = it.gasolinera_id,
                                titulo = it.nombre_gasolinera,
                                subtitulo = getString(R.string.resumen_ordenes_monto_corto, it.cantidad_ordenes, montoFmt)
                            )
                        }
                        binding.recycler.adapter = FilaDobleAdapter(items) { id, _ ->
                            val bundle = Bundle().apply {
                                putString("tipo", "gasolinera")
                                putInt("entidadId", id)
                                putString("desde", model.desdePeriodo)
                                putString("hasta", model.hastaPeriodo)
                                putString("etiqueta", model.periodoSeleccionadoEtiqueta)
                            }
                            findNavController().navegarSeguro(R.id.action_reportes_to_detalle, bundle)
                        }
                    }
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.reporteResumen.collect { estado ->
                    val resp = estado.data
                    if (resp != null) {
                        binding.textPromedioYCumplimiento.text = getString(
                            R.string.promedio_cumplimiento_formato,
                            resp.resumen.promedio_orden,
                            resp.resumen.cumplimiento_pct
                        )
                        if (resp.resumen.precio_promedio_galon != null) {
                            binding.textGalonesYPromedio.isVisible = true
                            binding.textGalonesYPromedio.text = getString(
                                R.string.galones_y_promedio_formato,
                                resp.resumen.galones_total,
                                resp.resumen.precio_promedio_galon
                            )
                        } else {
                            binding.textGalonesYPromedio.isVisible = false
                        }

                        val porConductor = model.reportePorConductor
                        val colorFiltro = if (porConductor && model.conductorFiltroId != null) {
                            PaletaGrafica.colorConductor(model.conductorFiltroId!!)
                        } else {
                            null
                        }

                        binding.chartMesesGeneral.setDatos(resp.por_mes.map {
                            BarChartView.Barra(formatearMes(it.mes), it.monto_total, colorFiltro)
                        })

                        val totalGalonesMes = resp.por_mes.sumOf { it.galones_total }
                        if (totalGalonesMes > 0) {
                            binding.textEquivaleGalonesGeneral.isVisible = true
                            binding.textEquivaleGalonesGeneral.text = getString(R.string.equivale_a_galones, totalGalonesMes)
                        } else {
                            binding.textEquivaleGalonesGeneral.isVisible = false
                        }

                        if (porConductor) {
                            binding.textTituloRankingGeneral.text = getString(R.string.top_conductores_por_gasto)
                            binding.chartRankingGeneral.horizontal = true
                            val top = resp.top_conductores.take(8)
                            binding.chartRankingGeneral.setDatos(top.map { c ->
                                val colorB = colorFiltro ?: PaletaGrafica.colorConductor(c.id)
                                BarChartView.Barra(c.nombre, c.monto_total, colorB)
                            })
                        } else {
                            binding.textTituloRankingGeneral.text = getString(R.string.top_gasolineras_por_gasto)
                            binding.chartRankingGeneral.horizontal = true
                            binding.chartRankingGeneral.setDatos(resp.top_gasolineras.take(8).map {
                                BarChartView.Barra(it.nombre, it.monto_total, null)
                            })
                        }
                    }
                }
            }
        }
    }

    private fun actualizarBotonFiltroEntidad() {
        val porConductor = model.reportePorConductor
        if (porConductor) {
            binding.btnFiltroEntidad.text = model.conductorFiltroNombre ?: getString(R.string.todos_los_conductores)
            val colorC = model.conductorFiltroId?.let { PaletaGrafica.colorConductor(it) }
            if (colorC != null) {
                binding.btnFiltroEntidad.strokeColor = ColorStateList.valueOf(colorC)
            } else {
                binding.btnFiltroEntidad.strokeColor = ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.borde))
            }
        } else {
            binding.btnFiltroEntidad.text = model.gasolineraFiltroNombre ?: getString(R.string.todas_las_gasolineras)
            if (model.gasolineraFiltroId != null) {
                binding.btnFiltroEntidad.strokeColor = ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.marca))
            } else {
                binding.btnFiltroEntidad.strokeColor = ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.borde))
            }
        }
    }

    private fun cargarReporteActual(desde: String?, hasta: String?) {
        if (model.reportePorConductor) {
            model.cargarReportePorConductor(desde, hasta)
        } else {
            model.cargarReportePorGasolinera(desde, hasta)
        }
    }

    private fun cargarResumenActual(desde: String?, hasta: String?) {
        val porConductor = model.reportePorConductor
        model.cargarReporteResumen(desde, hasta, porConductor)
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}

internal fun opcionesFiltro(catalogo: List<Pair<Int, String>>, delReporte: List<Pair<Int, String>>): List<Pair<Int, String>> {
    return catalogo.ifEmpty { delReporte }.sortedBy { it.second }
}
