package com.example.apimovil.ui.admin

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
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
import com.example.apimovil.data.models.PuntoMes
import com.example.apimovil.data.models.ReporteConductorDetalleResp
import com.example.apimovil.data.models.ReporteGasolineraDetalleResp
import com.example.apimovil.data.models.ResumenReporte
import com.example.apimovil.databinding.FragmentReporteDetalleBinding
import com.example.apimovil.ui.common.*
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale

class ReporteDetalleFragment : Fragment(R.layout.fragment_reporte_detalle) {

    private val model: AdminViewModel by viewModels()
    private var _binding: FragmentReporteDetalleBinding? = null
    private val binding get() = _binding!!

    private lateinit var ordenAdapter: OrdenReporteAdapter

    private var tipo: String = "conductor"
    private var entidadId: Int = -1

    private fun setExportEnabled(btn: MaterialButton, enabled: Boolean) {
        btn.isEnabled = enabled
        btn.alpha = if (enabled) 1f else 0.45f
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentReporteDetalleBinding.bind(view)

        binding.chartMeses.prefijoValor = "L. "
        binding.chartMeses.decimalesValor = 2
        binding.chartCombustible.prefijoValor = "L. "
        binding.chartCombustible.decimalesValor = 2
        binding.chartRanking.prefijoValor = "L. "
        binding.chartRanking.decimalesValor = 2

        tipo = arguments?.getString("tipo") ?: "conductor"
        entidadId = arguments?.getInt("entidadId") ?: -1

        val tieneDesde = arguments?.containsKey("desde") == true
        val tieneHasta = arguments?.containsKey("hasta") == true
        val tieneEtiqueta = arguments?.containsKey("etiqueta") == true

        if (savedInstanceState == null) {
            model.periodoSeleccionadoEtiqueta = if (tieneEtiqueta) arguments?.getString("etiqueta") ?: getString(R.string.periodo_este_mes) else getString(R.string.periodo_este_mes)
            model.desdePeriodo = if (tieneDesde) arguments?.getString("desde") else obtenerInicioMesString()
            model.hastaPeriodo = if (tieneHasta) arguments?.getString("hasta") else obtenerFechaActualString()
        }

        val bottomNav = binding.root.findViewById<BottomNavigationView>(R.id.incluirNavInferior)
            ?: binding.root.findViewById<BottomNavigationView>(R.id.bottomNavAdmin)
        if (SessionManager.esAdmin) {
            bottomNav?.menu?.clear()
            bottomNav?.inflateMenu(R.menu.bottom_nav_admin)
            // Se pasa el id real de esta pantalla: así la pestaña Reportes queda marcada y al tocarla vuelve a Reportes (antes no hacía nada porque se creía ya en Reportes)
            bottomNav?.configurarNavegacionAdmin(findNavController(), R.id.reporteDetalleFragment)
            bottomNav?.vincularBadgeAvisos(viewLifecycleOwner, R.id.nav_mas)
            bottomNav?.vincularBadgeSolicitudes(viewLifecycleOwner, R.id.nav_solicitudes, model.solicitudesPendientes.map { it.data?.size ?: 0 })
            model.cargarSolicitudesPendientes()
        } else {
            bottomNav?.menu?.clear()
            bottomNav?.inflateMenu(R.menu.bottom_nav_supervisor)
            // Se pasa el id real de esta pantalla: así la pestaña Reportes queda marcada y al tocarla vuelve a Reportes (antes no hacía nada porque se creía ya en Reportes)
            bottomNav?.configurarNavegacionSupervisor(findNavController(), R.id.reporteDetalleFragment)
            bottomNav?.vincularBadgeAvisos(viewLifecycleOwner, R.id.nav_avisos)
        }

        binding.btnVolver.setOnClickListener { findNavController().navigateUp() }
        binding.btnPeriodo.text = model.periodoSeleccionadoEtiqueta

        ordenAdapter = OrdenReporteAdapter { orden ->
            val bundle = Bundle().apply { putInt("ordenId", orden.orden_id) }
            findNavController().navegarSeguro(R.id.ordenDetalleAdminFragment, bundle)
        }
        binding.recyclerOrdenes.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerOrdenes.adapter = ordenAdapter

        binding.btnPeriodo.setOnClickListener {
            mostrarSelectorPeriodo(this) { desde, hasta, etiqueta ->
                model.periodoSeleccionadoEtiqueta = etiqueta
                binding.btnPeriodo.text = etiqueta
                cargarReporte(desde, hasta)
            }
        }

        binding.btnExportarPdf.setOnClickListener {
            val respC = model.detalleConductor.value.data
            val respG = model.detalleGasolinera.value.data

            setExportEnabled(binding.btnExportarPdf, false)
            setExportEnabled(binding.btnExportarExcel, false)
            binding.progress.isVisible = true

            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    val pdfFile = if (tipo == "conductor" && respC != null) {
                        generarReporteDetallePdf(
                            context = requireContext(),
                            tipo = "conductor",
                            nombre = respC.conductor.nombre,
                            subtitulo = formatoCargo(respC.conductor.cargo),
                            textoPeriodo = model.periodoSeleccionadoEtiqueta,
                            nombreGenerador = SessionManager.nombre,
                            resumen = respC.resumen,
                            porMes = respC.por_mes,
                            porCombustible = respC.por_combustible,
                            ranking = respC.por_gasolinera,
                            porVehiculo = respC.por_vehiculo,
                            ordenes = respC.ordenes,
                            entidadIdOrNombre = respC.conductor.id.toString()
                        )
                    } else if (tipo == "gasolinera" && respG != null) {
                        generarReporteDetallePdf(
                            context = requireContext(),
                            tipo = "gasolinera",
                            nombre = respG.gasolinera.nombre,
                            subtitulo = respG.gasolinera.direccion,
                            textoPeriodo = model.periodoSeleccionadoEtiqueta,
                            nombreGenerador = SessionManager.nombre,
                            resumen = respG.resumen,
                            porMes = respG.por_mes,
                            porCombustible = respG.por_combustible,
                            ranking = respG.por_conductor,
                            ordenes = respG.ordenes,
                            entidadIdOrNombre = respG.gasolinera.id.toString()
                        )
                    } else {
                        null
                    }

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
                        val sinDatos = if (tipo == "conductor") (respC?.resumen?.cantidad_ordenes == 0) else (respG?.resumen?.cantidad_ordenes == 0)
                        setExportEnabled(b.btnExportarPdf, !sinDatos)
                        setExportEnabled(b.btnExportarExcel, !sinDatos)
                    }
                }
            }
        }

        binding.btnExportarExcel.setOnClickListener {
            val respC = model.detalleConductor.value.data
            val respG = model.detalleGasolinera.value.data
            val sinDatos = if (tipo == "conductor") (respC?.resumen?.cantidad_ordenes == 0) else (respG?.resumen?.cantidad_ordenes == 0)

            if (sinDatos) return@setOnClickListener

            setExportEnabled(binding.btnExportarPdf, false)
            setExportEnabled(binding.btnExportarExcel, false)
            binding.progress.isVisible = true

            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    val nombreEntidadDetalle = if (tipo == "conductor") respC?.conductor?.nombre else respG?.gasolinera?.nombre
                    val file = generarReporteExcel(
                        context = requireContext(),
                        tipo = tipo,
                        id = entidadId,
                        desde = model.desdePeriodo,
                        hasta = model.hastaPeriodo,
                        nombreEntidad = nombreEntidadDetalle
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
                        setExportEnabled(b.btnExportarPdf, !sinDatos)
                        setExportEnabled(b.btnExportarExcel, !sinDatos)
                    }
                }
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                if (tipo == "conductor") {
                    model.detalleConductor.collect { estado ->
                        binding.progress.isVisible = estado.loading
                        binding.textError.isVisible = estado.error != null
                        binding.textError.text = estado.error
                        estado.data?.let { pintarDetalleConductor(it) }
                    }
                } else {
                    model.detalleGasolinera.collect { estado ->
                        binding.progress.isVisible = estado.loading
                        binding.textError.isVisible = estado.error != null
                        binding.textError.text = estado.error
                        estado.data?.let { pintarDetalleGasolinera(it) }
                    }
                }
            }
        }

        cargarReporte(model.desdePeriodo, model.hastaPeriodo)
    }

    private fun cargarReporte(desde: String?, hasta: String?) {
        if (tipo == "conductor") {
            model.cargarDetalleConductor(entidadId, desde, hasta)
        } else {
            model.cargarDetalleGasolinera(entidadId, desde, hasta)
        }
    }

    private fun pintarCombustible(resumen: ResumenReporte, porMes: List<PuntoMes>) {
        binding.textGalonesTotal.text = String.format(Locale.US, "%,.1f", resumen.galones_total)
        binding.textPrecioPromedio.text = resumen.precio_promedio_galon
            ?.let { String.format(Locale.US, "L %,.2f/gal", it) } ?: "N/D"
        val galonesMes = porMes.sumOf { it.galones_total }
        binding.textEquivaleGalonesMes.isVisible = galonesMes > 0
        if (galonesMes > 0) {
            binding.textEquivaleGalonesMes.text = getString(R.string.equivale_a_galones, galonesMes)
        }
    }

    private fun pintarDetalleConductor(resp: ReporteConductorDetalleResp) {
        binding.textNombre.text = resp.conductor.nombre
        binding.textSubtitulo.text = formatoCargo(resp.conductor.cargo)
        binding.textInactivo.isVisible = !resp.conductor.activo

        val colorC = PaletaGrafica.colorConductor(resp.conductor.id)
        binding.indicadorColorConductor.isVisible = true
        binding.indicadorColorConductor.backgroundTintList = ColorStateList.valueOf(colorC)

        val sinDatos = resp.resumen.cantidad_ordenes == 0
        binding.layoutContenidoDatos.isVisible = !sinDatos
        binding.textSinDatos.isVisible = sinDatos
        setExportEnabled(binding.btnExportarPdf, !sinDatos)
        setExportEnabled(binding.btnExportarExcel, !sinDatos)

        binding.textGastoTotal.text = String.format(Locale.US, "L %,.2f", resp.resumen.monto_total)
        binding.textCantidadOrdenes.text = resp.resumen.cantidad_ordenes.toString()
        binding.textPromedioOrden.text = String.format(Locale.US, "L %,.2f", resp.resumen.promedio_orden)
        binding.textCumplimiento.text = String.format(Locale.US, "%.1f%%", resp.resumen.cumplimiento_pct)
        binding.textTardesVencidas.text = getString(R.string.tardes_vencidas_formato, resp.resumen.completadas_tarde, resp.resumen.vencidas)

        pintarCombustible(resp.resumen, resp.por_mes)

        // Graficas
        binding.chartMeses.setDatos(resp.por_mes.map { BarChartView.Barra(formatearMes(it.mes), it.monto_total, colorC) })
        binding.chartCombustible.horizontal = true
        binding.chartCombustible.setDatos(resp.por_combustible.map {
            val tipoComb = if (it.tipo_combustible.lowercase().contains("gas")) "Gasolina" else "Diésel"
            BarChartView.Barra(tipoComb, it.monto_total, colorC)
        })

        binding.textTituloRanking.text = getString(R.string.gasolineras_donde_cargo)
        binding.chartRanking.horizontal = true
        binding.chartRanking.setDatos(resp.por_gasolinera.map { BarChartView.Barra(it.nombre, it.monto_total, colorC) })

        val vehiculos = resp.por_vehiculo
        binding.cardVehiculos.isVisible = vehiculos.isNotEmpty()
        binding.contenedorVehiculos.removeAllViews()
        val density = resources.displayMetrics.density
        vehiculos.forEach { v ->
            val layout = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 0, 0, (12 * density).toInt())
            }
            val tvTitulo = TextView(requireContext()).apply {
                text = "${v.placa} · ${v.descripcion}"
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(ContextCompat.getColor(requireContext(), R.color.texto_principal))
            }
            val montoFmt = String.format(Locale.US, "%,.2f", v.monto_total)
            val galonesFmt = String.format(Locale.US, "%.1f", v.galones_total)
            val kmFmt = String.format(Locale.US, "%,.0f", v.km_total)
            val rendFmt = String.format(Locale.US, "%.1f", v.rendimiento_km_litro ?: 8.0)
            val tvSubtitulo = TextView(requireContext()).apply {
                text = getString(R.string.reporte_vehiculo_subtitulo, montoFmt, galonesFmt, kmFmt, rendFmt)
                textSize = 12f
                setTextColor(ContextCompat.getColor(requireContext(), R.color.texto_secundario))
            }
            layout.addView(tvTitulo)
            layout.addView(tvSubtitulo)
            binding.contenedorVehiculos.addView(layout)
        }

        ordenAdapter.submitList(resp.ordenes)
    }

    private fun pintarDetalleGasolinera(resp: ReporteGasolineraDetalleResp) {
        binding.textNombre.text = resp.gasolinera.nombre
        binding.textSubtitulo.text = resp.gasolinera.direccion ?: getString(R.string.no_disponible)
        binding.textInactivo.isVisible = !resp.gasolinera.activo

        binding.indicadorColorConductor.isVisible = false

        val sinDatos = resp.resumen.cantidad_ordenes == 0
        binding.layoutContenidoDatos.isVisible = !sinDatos
        binding.textSinDatos.isVisible = sinDatos
        setExportEnabled(binding.btnExportarPdf, !sinDatos)
        setExportEnabled(binding.btnExportarExcel, !sinDatos)

        binding.textGastoTotal.text = String.format(Locale.US, "L %,.2f", resp.resumen.monto_total)
        binding.textCantidadOrdenes.text = resp.resumen.cantidad_ordenes.toString()
        binding.textPromedioOrden.text = String.format(Locale.US, "L %,.2f", resp.resumen.promedio_orden)
        binding.textCumplimiento.text = String.format(Locale.US, "%.1f%%", resp.resumen.cumplimiento_pct)
        binding.textTardesVencidas.text = getString(R.string.tardes_vencidas_formato, resp.resumen.completadas_tarde, resp.resumen.vencidas)

        pintarCombustible(resp.resumen, resp.por_mes)

        // Graficas
        binding.chartMeses.setDatos(resp.por_mes.map { BarChartView.Barra(formatearMes(it.mes), it.monto_total) })
        binding.chartCombustible.horizontal = true
        binding.chartCombustible.setDatos(resp.por_combustible.map {
            val tipoComb = if (it.tipo_combustible.lowercase().contains("gas")) "Gasolina" else "Diésel"
            BarChartView.Barra(tipoComb, it.monto_total)
        })

        binding.textTituloRanking.text = getString(R.string.conductores_que_la_usan)
        binding.chartRanking.horizontal = true
        binding.chartRanking.setDatos(resp.por_conductor.map { c -> BarChartView.Barra(c.nombre, c.monto_total, PaletaGrafica.colorConductor(c.id)) })

        binding.cardVehiculos.isVisible = false

        ordenAdapter.submitList(resp.ordenes)
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
