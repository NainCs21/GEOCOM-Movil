package com.example.apimovil.ui.admin

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.ArrayAdapter
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.example.apimovil.R
import com.example.apimovil.data.ApiClient
import com.example.apimovil.data.SessionManager
import com.example.apimovil.data.models.DetalleLineaRequest
import com.example.apimovil.data.models.DetalleOrden
import com.example.apimovil.data.models.EditarDetalleRequest
import com.example.apimovil.data.models.EditarOrdenRequest
import com.example.apimovil.data.models.Gasolinera
import com.example.apimovil.data.models.Orden
import com.example.apimovil.data.models.Vehiculo
import com.example.apimovil.databinding.FragmentAsignarMontoBinding
import com.example.apimovil.ui.common.FiltrosEntrada
import com.example.apimovil.ui.common.HorasVigencia
import com.example.apimovil.ui.common.Validadores
import com.example.apimovil.ui.common.formatearFechaIsoShort
import com.example.apimovil.ui.common.mensajeDeError
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import kotlin.math.abs

class AsignarMontoFragment : Fragment(R.layout.fragment_asignar_monto) {

    private val model: AdminViewModel by viewModels()
    private var _binding: FragmentAsignarMontoBinding? = null
    private val binding get() = _binding!!

    private var listaGasolineras: List<Gasolinera> = emptyList()
    private var listaVehiculos: List<Vehiculo> = emptyList()
    private var nombresGasolineras: List<String> = emptyList()
    private var gasolineraIdSeleccionada: Int? = null
    private var vehiculoIdSolicitud: Int? = null

    private var ordenOriginal: Orden? = null
    private var lineaVehiculoOriginal: DetalleOrden? = null
    private var lineaMgpOriginal: DetalleOrden? = null

    private var galonesVehiculo: Double = 0.0
    private var galonesMgp: Double = 0.0

    private var jobEstimacionVehiculo: Job? = null
    private var jobEstimacionMgp: Job? = null

    private val actualizarMontoVehiculo = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            binding.layoutMontoVehiculo.error = null
            binding.textError.isVisible = false
        }
        override fun afterTextChanged(s: Editable?) {
            recalcularTotal()
            programarEstimacionVehiculo()
        }
    }

    private val actualizarMontoMgp = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            binding.layoutMontoMgp.error = null
            binding.textError.isVisible = false
        }
        override fun afterTextChanged(s: Editable?) {
            recalcularTotal()
            programarEstimacionMgp()
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentAsignarMontoBinding.bind(view)

        // Bundle.getInt sin valor por defecto devuelve 0 cuando falta la clave, y eso activaba el modo edición al crear una orden.
        val ordenId = arguments?.getInt("ordenId", -1) ?: -1
        val modoEdicion = ordenId != -1

        val solicitudId = if (!modoEdicion) {
            val sId = arguments?.getInt("solicitudId") ?: -1
            if (!Validadores.idValido(sId)) {
                Toast.makeText(requireContext(), R.string.error_abrir_pantalla, Toast.LENGTH_SHORT).show()
                findNavController().navigateUp()
                return
            }
            sId
        } else {
            if (!Validadores.idValido(ordenId) || !SessionManager.esAdmin) {
                Toast.makeText(requireContext(), R.string.error_abrir_pantalla, Toast.LENGTH_SHORT).show()
                findNavController().navigateUp()
                return
            }
            -1
        }

        val tipoDestino = arguments?.getString("tipoDestino") ?: "vehiculo"
        vehiculoIdSolicitud = arguments?.takeIf { it.containsKey("vehiculoId") }?.getInt("vehiculoId")
        val descripcionMgp = arguments?.getString("descripcionMgp")
        val descripcionActividad = arguments?.getString("descripcionActividad").orEmpty()
        val conductorNombre = arguments?.getString("conductorNombre")
        val conductorId = arguments?.getInt("conductorId") ?: 0
        val vehiculoInfoBundle = arguments?.getString("vehiculoInfo")

        binding.inputMontoVehiculo.filters = FiltrosEntrada.decimal(maxEnteros = 5, maxDecimales = 2)
        binding.inputMontoMgp.filters = FiltrosEntrada.decimal(maxEnteros = 5, maxDecimales = 2)

        binding.spinnerHorasVigencia.addTextChangedListener { binding.layoutHorasVigencia.error = null }
        val opcionesHoras = HorasVigencia.entries.map { getString(it.etiqueta) }
        binding.spinnerHorasVigencia.setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, opcionesHoras))
        binding.spinnerGasolinera.addTextChangedListener { binding.layoutGasolinera.error = null }

        binding.btnVolver.setOnClickListener { findNavController().navigateUp() }
        binding.textResumenConductor.text = conductorNombre ?: getString(R.string.conductor_numero, conductorId)
        binding.textResumenActividad.text = descripcionActividad
        binding.textResumenDestino.text = when {
            tipoDestino.equals("vehiculo", ignoreCase = true) -> getString(R.string.vehiculo)
            tipoDestino.equals("mgp", ignoreCase = true) -> getString(R.string.planta_generadora)
            else -> getString(R.string.vehiculo) + " + " + getString(R.string.planta_generadora)
        }

        if (!vehiculoInfoBundle.isNullOrBlank()) {
            binding.textVehiculoMontoDetalle.isVisible = true
            binding.textVehiculoMontoDetalle.text = vehiculoInfoBundle
        }

        var esVehiculo = !modoEdicion && (tipoDestino.equals("vehiculo", ignoreCase = true) ||
                         tipoDestino.equals("ambos", ignoreCase = true) ||
                         tipoDestino.contains("vehiculo", ignoreCase = true) ||
                         tipoDestino.contains("+", ignoreCase = true))
        var esMgp = !modoEdicion && (tipoDestino.equals("mgp", ignoreCase = true) ||
                    tipoDestino.equals("ambos", ignoreCase = true) ||
                    tipoDestino.contains("mgp", ignoreCase = true) ||
                    tipoDestino.contains("+", ignoreCase = true))

        binding.tarjetaMontoVehiculo.isVisible = esVehiculo
        binding.tarjetaMontoMgp.isVisible = esMgp

        binding.inputMontoVehiculo.addTextChangedListener(actualizarMontoVehiculo)
        binding.inputMontoMgp.addTextChangedListener(actualizarMontoMgp)

        binding.btnMonto100Vehiculo.setOnClickListener {
            binding.inputMontoVehiculo.setText("100")
            binding.layoutMontoVehiculo.error = null
        }
        binding.btnMonto200Vehiculo.setOnClickListener {
            binding.inputMontoVehiculo.setText("200")
            binding.layoutMontoVehiculo.error = null
        }
        binding.btnMonto500Vehiculo.setOnClickListener {
            binding.inputMontoVehiculo.setText("500")
            binding.layoutMontoVehiculo.error = null
        }
        binding.btnMonto1000Vehiculo.setOnClickListener {
            binding.inputMontoVehiculo.setText("1000")
            binding.layoutMontoVehiculo.error = null
        }

        binding.btnMonto100Mgp.setOnClickListener {
            binding.inputMontoMgp.setText("100")
            binding.layoutMontoMgp.error = null
        }
        binding.btnMonto200Mgp.setOnClickListener {
            binding.inputMontoMgp.setText("200")
            binding.layoutMontoMgp.error = null
        }
        binding.btnMonto500Mgp.setOnClickListener {
            binding.inputMontoMgp.setText("500")
            binding.layoutMontoMgp.error = null
        }
        binding.btnMonto1000Mgp.setOnClickListener {
            binding.inputMontoMgp.setText("1000")
            binding.layoutMontoMgp.error = null
        }

        if (modoEdicion) {
            viewLifecycleOwner.lifecycleScope.launch {
                binding.progress.isVisible = true
                binding.btnAsignar.isEnabled = false
                try {
                    val orden = withContext(Dispatchers.IO) { ApiClient.api.verOrden(ordenId) }
                    val b = _binding ?: return@launch
                    b.progress.isVisible = false
                    if (orden.estado != "pendiente") {
                        Toast.makeText(requireContext(), R.string.solo_ordenes_pendientes, Toast.LENGTH_SHORT).show()
                        findNavController().navigateUp()
                        return@launch
                    }
                    ordenOriginal = orden
                    lineaVehiculoOriginal = orden.detalles.orEmpty().firstOrNull { it.tipo_destino == "vehiculo" }
                    lineaMgpOriginal = orden.detalles.orEmpty().firstOrNull { it.tipo_destino == "mgp" }
                    esVehiculo = lineaVehiculoOriginal != null
                    esMgp = lineaMgpOriginal != null
                    binding.tarjetaMontoVehiculo.isVisible = esVehiculo
                    binding.tarjetaMontoMgp.isVisible = esMgp

                    binding.textResumenConductor.text = orden.conductor?.usuario?.name ?: getString(R.string.conductor_numero, orden.conductor_id)
                    binding.textResumenActividad.text = orden.numero_orden
                    binding.textResumenDestino.text = when {
                        esVehiculo && esMgp -> getString(R.string.vehiculo) + " + " + getString(R.string.planta_generadora)
                        esVehiculo -> getString(R.string.vehiculo)
                        esMgp -> getString(R.string.planta_generadora)
                        else -> getString(R.string.vehiculo)
                    }
                    gasolineraIdSeleccionada = orden.gasolinera_id
                    val horaMatch = HorasVigencia.entries.firstOrNull { it.horas == orden.horas_vigencia }
                    if (horaMatch != null) {
                        binding.spinnerHorasVigencia.setText(getString(horaMatch.etiqueta), false)
                    }

                    lineaVehiculoOriginal?.let {
                        binding.inputMontoVehiculo.setText(BigDecimal.valueOf(it.monto).stripTrailingZeros().toPlainString())
                    }
                    lineaMgpOriginal?.let {
                        binding.inputMontoMgp.setText(BigDecimal.valueOf(it.monto).stripTrailingZeros().toPlainString())
                    }

                    vehiculoIdSolicitud = lineaVehiculoOriginal?.vehiculo_id
                    val vehObj = lineaVehiculoOriginal?.vehiculo
                    if (vehObj != null) {
                        val info = "${vehObj.placa} · ${vehObj.marca} ${vehObj.modelo}"
                        binding.textVehiculoMontoDetalle.isVisible = true
                        binding.textVehiculoMontoDetalle.text = getString(R.string.vehiculo_toca_cambiar, info)
                    }
                    binding.btnAsignar.text = getString(R.string.guardar_cambios)
                    b.progress.isVisible = false
                    b.btnAsignar.isEnabled = true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val b = _binding ?: return@launch
                    b.progress.isVisible = false
                    b.textError.isVisible = true
                    b.textError.text = mensajeDeError(e)
                }
            }
        }

        binding.textVehiculoMontoDetalle.setOnClickListener {
            if (!modoEdicion || !esVehiculo) return@setOnClickListener
            val activos = listaVehiculos.filter { it.activo }
            if (activos.isEmpty()) {
                Toast.makeText(requireContext(), R.string.error_no_hay_vehiculos_activos, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val nombres = activos.map { v -> "${v.placa} · ${v.marca} ${v.modelo}" }.toTypedArray()
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.cambiar_vehiculo)
                .setItems(nombres) { _, which ->
                    val seleccionado = activos[which]
                    vehiculoIdSolicitud = seleccionado.id
                    val info = "${seleccionado.placa} · ${seleccionado.marca} ${seleccionado.modelo}"
                    binding.textVehiculoMontoDetalle.isVisible = true
                    binding.textVehiculoMontoDetalle.text = getString(R.string.vehiculo_toca_cambiar, info)
                    programarEstimacionVehiculo()
                }
                .show()
        }

        recalcularTotal()

        binding.spinnerGasolinera.setOnItemClickListener { _, _, position, _ ->
            if (position in listaGasolineras.indices) {
                gasolineraIdSeleccionada = listaGasolineras[position].id
                binding.layoutGasolinera.error = null
            }
        }

        model.cargarGasolineras()
        model.cargarVehiculos()

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    model.vehiculos.collect { estado ->
                        listaVehiculos = estado.data.orEmpty()
                        if (vehiculoIdSolicitud != null && binding.textVehiculoMontoDetalle.text.isNullOrBlank()) {
                            val v = listaVehiculos.find { it.id == vehiculoIdSolicitud }
                            if (v != null) {
                                val info = "${v.placa} · ${v.marca} ${v.modelo}"
                                binding.textVehiculoMontoDetalle.isVisible = true
                                binding.textVehiculoMontoDetalle.text = info
                            }
                        }
                    }
                }

                launch {
                    model.gasolineras.collect { estado ->
                        val gasolineras = estado.data.orEmpty().filter { it.activo }
                        listaGasolineras = gasolineras
                        if (gasolineras.isNotEmpty()) {
                            val nombres = gasolineras.map { g ->
                                val base = if (!g.direccion.isNullOrBlank()) "${g.nombre} (${g.direccion})" else g.nombre
                                if (!g.requiere_qr) base + getString(R.string.sin_qr_sufijo) else base
                            }
                            nombresGasolineras = nombres
                            binding.spinnerGasolinera.setAdapter(
                                ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, nombres),
                            )
                            val idxActual = gasolineras.indexOfFirst { it.id == gasolineraIdSeleccionada }
                            if (idxActual >= 0) {
                                binding.spinnerGasolinera.setText(nombres[idxActual], false)
                            } else if (gasolineraIdSeleccionada == null || binding.spinnerGasolinera.text.isNullOrEmpty()) {
                                val primera = gasolineras.first()
                                gasolineraIdSeleccionada = primera.id
                                binding.spinnerGasolinera.setText(nombres.first(), false)
                            }
                            binding.layoutGasolinera.error = null
                            binding.btnAsignar.isEnabled = true
                        } else {
                            nombresGasolineras = emptyList()
                            binding.spinnerGasolinera.setText("", false)
                            gasolineraIdSeleccionada = null
                            binding.layoutGasolinera.error = getString(R.string.error_no_hay_gasolineras_activas)
                            binding.btnAsignar.isEnabled = false
                        }
                    }
                }

                launch {
                    model.asignacion.collect { estado ->
                        binding.progress.isVisible = estado.loading
                        binding.btnAsignar.isEnabled = !estado.loading && listaGasolineras.isNotEmpty()
                        if (estado.error != null) {
                            binding.textError.isVisible = true
                            binding.textError.text = estado.error
                        }
                        if (estado.data == true) {
                            if (modoEdicion) Toast.makeText(requireContext(), R.string.orden_actualizada, Toast.LENGTH_SHORT).show()
                            findNavController().navigateUp()
                        }
                    }
                }

                launch {
                    model.estimacionVehiculo.collect { estado ->
                        if (estado.error != null) {
                            galonesVehiculo = 0.0
                            binding.textEstimacionVehiculo.isVisible = true
                            binding.textEstimacionVehiculo.text = getString(R.string.estimacion_no_disponible)
                            recalcularTotal()
                        } else if (estado.data != null) {
                            val est = estado.data
                            galonesVehiculo = est.galones_aproximados
                            val combNombre = capitalizarCombustible(est.combustible)
                            val fechaVigente = formatearFechaIsoShort(est.vigente_desde)
                            binding.textEstimacionVehiculo.isVisible = true
                            binding.textEstimacionVehiculo.text = getString(
                                R.string.estimacion_vehiculo,
                                est.galones_aproximados,
                                est.litros_aproximados,
                                est.kilometros_aproximados ?: 0.0,
                                combNombre,
                                est.precio_por_galon,
                                fechaVigente
                            )
                            recalcularTotal()
                        } else if (!estado.loading) {
                            galonesVehiculo = 0.0
                            binding.textEstimacionVehiculo.isVisible = false
                            recalcularTotal()
                        }
                    }
                }

                launch {
                    model.estimacionMgp.collect { estado ->
                        if (estado.error != null) {
                            galonesMgp = 0.0
                            binding.textEstimacionMgp.isVisible = true
                            binding.textEstimacionMgp.text = getString(R.string.estimacion_no_disponible)
                            recalcularTotal()
                        } else if (estado.data != null) {
                            val est = estado.data
                            galonesMgp = est.galones_aproximados
                            val combNombre = capitalizarCombustible(est.combustible)
                            val fechaVigente = formatearFechaIsoShort(est.vigente_desde)
                            binding.textEstimacionMgp.isVisible = true
                            binding.textEstimacionMgp.text = getString(
                                R.string.estimacion_mgp,
                                est.galones_aproximados,
                                est.litros_aproximados,
                                combNombre,
                                est.precio_por_galon,
                                fechaVigente
                            )
                            recalcularTotal()
                        } else if (!estado.loading) {
                            galonesMgp = 0.0
                            binding.textEstimacionMgp.isVisible = false
                            recalcularTotal()
                        }
                    }
                }
            }
        }

        binding.btnAsignar.setOnClickListener {
            binding.textError.isVisible = false
            binding.layoutGasolinera.error = null
            binding.layoutHorasVigencia.error = null
            binding.layoutMontoVehiculo.error = null
            binding.layoutMontoMgp.error = null

            var hasError = false
            var primerErrorView: View? = null

            val txtGas = binding.spinnerGasolinera.text?.toString()?.trim().orEmpty()
            val indexGas = nombresGasolineras.indexOfFirst { it.equals(txtGas, ignoreCase = true) }
            val gasolineraId = if (indexGas in listaGasolineras.indices) listaGasolineras[indexGas].id else null

            if (gasolineraId == null) {
                binding.layoutGasolinera.error = if (listaGasolineras.isEmpty()) {
                    getString(R.string.error_no_hay_gasolineras_activas)
                } else {
                    getString(R.string.error_selecciona_gasolinera)
                }
                if (primerErrorView == null) primerErrorView = binding.layoutGasolinera
                hasError = true
            }

            val horasSel = HorasVigencia.desdeTexto(binding.spinnerHorasVigencia.text?.toString()) { getString(it) }
            if (horasSel == null) {
                binding.layoutHorasVigencia.error = getString(R.string.error_selecciona_horas_vigencia)
                if (primerErrorView == null) primerErrorView = binding.layoutHorasVigencia
                hasError = true
            }

            val detalles = mutableListOf<DetalleLineaRequest>()

            if (esVehiculo) {
                if (vehiculoIdSolicitud == null || !Validadores.idValido(vehiculoIdSolicitud)) {
                    binding.textError.isVisible = true
                    binding.textError.text = getString(R.string.error_solicitud_sin_vehiculo)
                    if (primerErrorView == null) primerErrorView = binding.tarjetaMontoVehiculo
                    hasError = true
                } else {
                    val resMontoV = Validadores.monto(binding.inputMontoVehiculo.text?.toString(), "monto del vehículo")
                    if (!resMontoV.esOk) {
                        binding.layoutMontoVehiculo.error = resMontoV.mensajeError()
                        if (primerErrorView == null) primerErrorView = binding.layoutMontoVehiculo
                        hasError = true
                    } else {
                        detalles += DetalleLineaRequest("vehiculo", vehiculo_id = vehiculoIdSolicitud, monto = resMontoV.valorOrNull()!!)
                    }
                }
            }

            if (esMgp) {
                val resMontoM = Validadores.monto(binding.inputMontoMgp.text?.toString(), "monto de MGP")
                if (!resMontoM.esOk) {
                    binding.layoutMontoMgp.error = resMontoM.mensajeError()
                    if (primerErrorView == null) primerErrorView = binding.layoutMontoMgp
                    hasError = true
                } else {
                    detalles += DetalleLineaRequest("mgp", descripcion_mgp = descripcionMgp, monto = resMontoM.valorOrNull()!!)
                }
            }

            if (!hasError && detalles.isEmpty()) {
                binding.textError.isVisible = true
                binding.textError.text = getString(R.string.ingresa_al_menos_un_monto)
                if (primerErrorView == null) primerErrorView = binding.textError
                hasError = true
            }

            if (hasError) {
                primerErrorView?.let { scrollToView(it) }
                return@setOnClickListener
            }

            if (!modoEdicion) {
                mostrarDialogoConfirmarContrasena(solicitudId, gasolineraId!!, horasSel!!.horas, detalles)
                return@setOnClickListener
            }
            // Modo edición: NO se pide contraseña. Se manda solo lo que cambió.
            val original = ordenOriginal ?: return@setOnClickListener
            val gasolineraCambio = gasolineraId != original.gasolinera_id
            val horasCambio = horasSel!!.horas != original.horas_vigencia
            val cambiosDetalle = mutableListOf<EditarDetalleRequest>()
            lineaVehiculoOriginal?.let { linea ->
                val montoNuevo = detalles.firstOrNull { it.tipo_destino == "vehiculo" }?.monto ?: return@let
                val montoCambio = abs(montoNuevo - linea.monto) > 0.0001
                val vehiculoCambio = vehiculoIdSolicitud != linea.vehiculo_id
                if (montoCambio || vehiculoCambio) {
                    cambiosDetalle += EditarDetalleRequest(
                        id = linea.id,
                        monto = if (montoCambio) montoNuevo else null,
                        vehiculo_id = if (vehiculoCambio) vehiculoIdSolicitud else null
                    )
                }
            }
            lineaMgpOriginal?.let { linea ->
                val montoNuevo = detalles.firstOrNull { it.tipo_destino == "mgp" }?.monto ?: return@let
                if (abs(montoNuevo - linea.monto) > 0.0001) {
                    cambiosDetalle += EditarDetalleRequest(id = linea.id, monto = montoNuevo)
                }
            }
            if (!gasolineraCambio && !horasCambio && cambiosDetalle.isEmpty()) {
                Toast.makeText(requireContext(), R.string.no_hiciste_cambios, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            model.editarOrden(
                ordenId,
                EditarOrdenRequest(
                    gasolinera_id = if (gasolineraCambio) gasolineraId else null,
                    horas_vigencia = if (horasCambio) horasSel.horas else null,
                    detalles = cambiosDetalle.ifEmpty { null }
                )
            )
        }
    }

    private fun scrollToView(view: View) {
        binding.scrollAsignar.post {
            var top = view.top
            var parent = view.parent
            while (parent is View && parent !== binding.scrollAsignar) {
                top += (parent as View).top
                parent = (parent as View).parent
            }
            binding.scrollAsignar.smoothScrollTo(0, top)
        }
    }

    private fun programarEstimacionVehiculo() {
        jobEstimacionVehiculo?.cancel()
        if (!binding.tarjetaMontoVehiculo.isVisible) {
            galonesVehiculo = 0.0
            binding.textEstimacionVehiculo.isVisible = false
            recalcularTotal()
            return
        }

        val targetVehiculoId = vehiculoIdSolicitud
        val texto = binding.inputMontoVehiculo.text?.toString()
        val resMonto = Validadores.monto(texto, "monto del vehículo")

        if (resMonto.esOk && targetVehiculoId != null && Validadores.idValido(targetVehiculoId)) {
            val montoDouble = resMonto.valorOrNull()!!
            jobEstimacionVehiculo = viewLifecycleOwner.lifecycleScope.launch {
                delay(400)
                model.estimarVehiculo(montoDouble, targetVehiculoId)
            }
        } else {
            galonesVehiculo = 0.0
            binding.textEstimacionVehiculo.isVisible = false
            recalcularTotal()
        }
    }

    private fun programarEstimacionMgp() {
        jobEstimacionMgp?.cancel()
        if (!binding.tarjetaMontoMgp.isVisible) {
            galonesMgp = 0.0
            binding.textEstimacionMgp.isVisible = false
            recalcularTotal()
            return
        }

        val texto = binding.inputMontoMgp.text?.toString()
        val resMonto = Validadores.monto(texto, "monto de MGP")

        if (resMonto.esOk) {
            val montoDouble = resMonto.valorOrNull()!!
            jobEstimacionMgp = viewLifecycleOwner.lifecycleScope.launch {
                delay(400)
                model.estimarMgp(montoDouble)
            }
        } else {
            galonesMgp = 0.0
            binding.textEstimacionMgp.isVisible = false
            recalcularTotal()
        }
    }

    private fun mostrarDialogoConfirmarContrasena(
        solicitudId: Int,
        gasolineraId: Int,
        horas: Int,
        detalles: List<DetalleLineaRequest>
    ) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_confirmar_contrasena, null)
        val inputContrasena = dialogView.findViewById<TextInputEditText>(R.id.inputContrasenaAdmin)
        val layoutContrasena = dialogView.findViewById<TextInputLayout>(R.id.layoutContrasenaAdmin)
        val progress = dialogView.findViewById<ProgressBar>(R.id.progressVerificacion)
        val textError = dialogView.findViewById<TextView>(R.id.textErrorVerificacion)

        inputContrasena.filters = FiltrosEntrada.limiteYLargo(128)
        inputContrasena.addTextChangedListener { layoutContrasena.error = null }

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.dialog_confirmar_contrasena_titulo)
            .setView(dialogView)
            .setPositiveButton(R.string.aceptar, null)
            .setNegativeButton(R.string.cancelar) { d, _ ->
                d.dismiss()
            }
            .create()

        dialog.show()

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val contrasena = inputContrasena.text?.toString()?.trim().orEmpty()
            val valPass = Validadores.contrasenaLogin(contrasena)
            if (!valPass.esOk) {
                layoutContrasena.error = valPass.mensajeError()
                return@setOnClickListener
            }
            layoutContrasena.error = null
            textError.isVisible = false
            progress.isVisible = true
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = false
            inputContrasena.isEnabled = false

            model.verificarContrasena(valPass.valorOrNull()!!) {
                dialog.dismiss()
                model.asignarOrden(solicitudId, gasolineraId, horas, detalles)
            }
        }

        // Un solo observador por diálogo: se cancela al cerrarlo para que no se acumulen
        val jobVerificacion = viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.verificacion.collect { estado ->
                    if (!dialog.isShowing) return@collect
                    progress.isVisible = estado.loading
                    val buttonsEnabled = !estado.loading
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = buttonsEnabled
                    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = buttonsEnabled
                    inputContrasena.isEnabled = buttonsEnabled

                    if (estado.error != null) {
                        // Primero se borra el campo: su listener limpia el error al cambiar el texto,
                        // y en el orden inverso "Contraseña incorrecta" nunca se llegaba a ver
                        inputContrasena.setText("")
                        layoutContrasena.error = estado.error
                    }
                }
            }
        }

        dialog.setOnDismissListener {
            jobVerificacion.cancel()
            model.limpiarVerificacion()
        }
    }

    private fun capitalizarCombustible(combustible: String?): String {
        return when (combustible?.lowercase()?.trim()) {
            "diesel", "diésel" -> "Diésel"
            "regular" -> "Regular"
            "super", "súper" -> "Súper"
            else -> combustible?.replaceFirstChar { it.uppercase() } ?: "Combustible"
        }
    }

    private fun recalcularTotal() {
        val montoVehiculoStr = binding.inputMontoVehiculo.text?.toString()?.trim()?.replace(',', '.')
        val montoVehiculo = if (binding.tarjetaMontoVehiculo.isVisible)
            montoVehiculoStr?.toDoubleOrNull() ?: 0.0 else 0.0

        val montoMgpStr = binding.inputMontoMgp.text?.toString()?.trim()?.replace(',', '.')
        val montoMgp = if (binding.tarjetaMontoMgp.isVisible)
            montoMgpStr?.toDoubleOrNull() ?: 0.0 else 0.0

        val totalMonto = montoVehiculo + montoMgp
        val totalGalones = galonesVehiculo + galonesMgp
        val totalMontoStr = getString(R.string.total_de_la_solicitud, totalMonto)
        val textoTotal = if (totalGalones > 0) {
            "$totalMontoStr\n${getString(R.string.estimacion_total_galones, totalGalones)}"
        } else {
            totalMontoStr
        }
        binding.textTotalAsignado.text = textoTotal
    }

    override fun onDestroyView() {
        jobEstimacionVehiculo?.cancel()
        jobEstimacionMgp?.cancel()
        _binding = null
        super.onDestroyView()
    }
}
