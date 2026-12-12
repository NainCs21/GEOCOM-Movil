package com.example.apimovil.ui.conductor

import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.core.view.isVisible
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.example.apimovil.R
import com.example.apimovil.data.models.Orden
import com.example.apimovil.data.models.Vehiculo
import com.example.apimovil.databinding.FragmentNuevaSolicitudBinding
import com.example.apimovil.ui.common.FiltrosEntrada
import com.example.apimovil.ui.common.Validadores
import com.example.apimovil.ui.common.mostrarCampo
import kotlinx.coroutines.launch

/**
 * El conductor describe QUÉ necesita (vehículo, planta MGP, o ambos) y PARA QUÉ.
 */
class NuevaSolicitudFragment : Fragment(R.layout.fragment_nueva_solicitud) {

    private val model: ConductorViewModel by viewModels()
    private var _binding: FragmentNuevaSolicitudBinding? = null
    private val binding get() = _binding!!

    private var listaVehiculos: List<Vehiculo> = emptyList()
    private var nombresVehiculos: List<String> = emptyList()
    private var vehiculoSeleccionadoId: Int? = null
    private var vehiculoInactivoSeleccionado = false
    private var ordenesVerificadas = false
    private var vehiculoBloqueadoPorOrden = false
    private var mgpBloqueadoPorOrden = false
    private var solicitudEnviandose = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentNuevaSolicitudBinding.bind(view)
        binding.btnVolver.setOnClickListener { findNavController().navigateUp() }
        binding.btnEnviar.isEnabled = false
        binding.textAvisoOrdenActiva.setOnClickListener {
            if (!ordenesVerificadas) {
                binding.textAvisoOrdenActiva.setText(R.string.verificando_ordenes_activas)
                binding.textAvisoOrdenActiva.isVisible = true
                model.cargarMisOrdenes()
            }
        }

        binding.inputDescripcionMgp.filters = FiltrosEntrada.limiteYLargo(150)
        binding.inputActividad.filters = FiltrosEntrada.limiteYLargo(1000)
        binding.inputActividad.hint = getString(R.string.hint_actividad_ejemplo)

        binding.inputActividad.addTextChangedListener {
            binding.layoutActividad.error = null
            binding.textError.isVisible = false
        }
        binding.inputDescripcionMgp.addTextChangedListener {
            binding.layoutDescripcionMgp.error = null
            binding.textError.isVisible = false
        }

        binding.inputActividad.setOnFocusChangeListener { _, hasFocus ->
            val hayTexto = !binding.inputActividad.text.isNullOrEmpty()
            binding.inputActividad.hint = if (hasFocus || hayTexto) {
                null
            } else {
                getString(R.string.hint_actividad_ejemplo)
            }
            if (!hasFocus) {
                val texto = binding.inputActividad.text?.toString()
                if (!texto.isNullOrEmpty()) {
                    val res = Validadores.textoLibre(texto, "la actividad", 5, 1000, esObligatorio = true)
                    binding.layoutActividad.error = if (!res.esOk) res.mensajeError() else null
                }
            }
        }

        binding.inputDescripcionMgp.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) {
                val texto = binding.inputDescripcionMgp.text?.toString()
                if (!texto.isNullOrEmpty()) {
                    val res = Validadores.textoLibre(texto, "la descripción del equipo MGP", 3, 150, esObligatorio = true)
                    binding.layoutDescripcionMgp.error = if (!res.esOk) res.mensajeError() else null
                }
            }
        }

        binding.toggleDestino.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (isChecked) {
                val codigo = when (checkedId) {
                    R.id.btnDestinoMgp -> "mgp"
                    R.id.btnDestinoAmbos -> "ambos"
                    else -> "vehiculo"
                }
                actualizarCamposVisibles(codigo)
            }
        }
        binding.toggleDestino.check(R.id.btnDestinoVehiculo)
        actualizarCamposVisibles("vehiculo")

        binding.spinnerVehiculo.setOnItemClickListener { _, _, position, _ ->
            if (position in listaVehiculos.indices) {
                vehiculoSeleccionadoId = listaVehiculos[position].id
                vehiculoInactivoSeleccionado = false
                binding.layoutVehiculo.error = null
            }
        }

        binding.spinnerVehiculo.addTextChangedListener {
            vehiculoInactivoSeleccionado = false
            binding.layoutVehiculo.error = null
        }

        binding.btnEnviar.setOnClickListener { enviarSolicitud() }

        model.cargarVehiculos()
        model.cargarMisOrdenes()

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    model.vehiculos.collect { estado ->
                        val todosVehiculos = estado.data.orEmpty()
                        val vehiculosActivos = todosVehiculos.filter { it.activo }
                        listaVehiculos = vehiculosActivos

                        val necesitaVehiculo = binding.layoutVehiculo.isVisible

                        if (vehiculosActivos.isNotEmpty()) {
                            val nombres = vehiculosActivos.map { v ->
                                val partes = listOfNotNull(
                                    v.placa.takeIf { it.isNotBlank() },
                                    v.marca.takeIf { it.isNotBlank() },
                                    v.modelo.takeIf { it.isNotBlank() },
                                )
                                if (partes.isNotEmpty()) partes.joinToString(" - ") else "Vehículo #${v.id}"
                            }
                            nombresVehiculos = nombres
                            binding.spinnerVehiculo.setAdapter(
                                ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, nombres),
                            )

                            if (necesitaVehiculo && (vehiculoSeleccionadoId == null || binding.spinnerVehiculo.text.isNullOrEmpty())) {
                                val primerVehiculo = vehiculosActivos.first()
                                vehiculoSeleccionadoId = primerVehiculo.id
                                binding.spinnerVehiculo.setText(nombres.first(), false)
                            }
                            if (!vehiculoInactivoSeleccionado) {
                                binding.layoutVehiculo.error = null
                            }
                            if (necesitaVehiculo) {
                                binding.btnEnviar.isEnabled = true
                            }
                        } else {
                            nombresVehiculos = emptyList()
                            binding.spinnerVehiculo.setText("", false)
                            vehiculoSeleccionadoId = null
                            if (necesitaVehiculo) {
                                binding.layoutVehiculo.error = getString(R.string.error_no_hay_vehiculos_activos)
                                vehiculoInactivoSeleccionado = false
                                binding.btnEnviar.isEnabled = false
                            }
                        }
                        actualizarEstadoBotonEnviar()
                    }
                }

                launch {
                    model.ordenes.collect { estado ->
                        val ordenes = estado.data
                        ordenesVerificadas = ordenes != null && !estado.loading && estado.error == null
                        if (ordenesVerificadas && ordenes != null) {
                            actualizarBloqueosPorOrden(ordenes)
                            binding.textAvisoOrdenActiva.isVisible =
                                vehiculoBloqueadoPorOrden || mgpBloqueadoPorOrden
                            if (binding.textAvisoOrdenActiva.isVisible) {
                                val mensaje = when {
                                    vehiculoBloqueadoPorOrden && mgpBloqueadoPorOrden -> R.string.ordenes_activas_sin_destinos
                                    vehiculoBloqueadoPorOrden -> R.string.orden_activa_solo_mgp
                                    else -> R.string.orden_activa_solo_vehiculo
                                }
                                binding.textAvisoOrdenActiva.setText(mensaje)
                            }
                        } else if (estado.error != null) {
                            binding.textAvisoOrdenActiva.setText(R.string.error_verificar_ordenes_activas)
                            binding.textAvisoOrdenActiva.isVisible = true
                        } else {
                            binding.textAvisoOrdenActiva.setText(R.string.verificando_ordenes_activas)
                            binding.textAvisoOrdenActiva.isVisible = true
                        }
                        actualizarDisponibilidadDestinos()
                    }
                }

                launch {
                    model.solicitud.collect { estado ->
                        solicitudEnviandose = estado.loading
                        binding.progress.isVisible = estado.loading
                        actualizarEstadoBotonEnviar()
                        binding.textError.isVisible = estado.error != null
                        binding.textError.text = estado.error

                        if (estado.camposError.isNotEmpty()) {
                            if (estado.camposError.containsKey("descripcion_actividad")) {
                                binding.layoutActividad.error = estado.camposError["descripcion_actividad"]
                            }
                            if (estado.camposError.containsKey("descripcion_mgp")) {
                                binding.layoutDescripcionMgp.error = estado.camposError["descripcion_mgp"]
                            }
                            if (estado.camposError.containsKey("vehiculo_id")) {
                                binding.layoutVehiculo.error = estado.camposError["vehiculo_id"]
                            }
                        }

                        if (estado.data == true) {
                            Toast.makeText(requireContext(), R.string.solicitud_enviada, Toast.LENGTH_SHORT).show()
                            findNavController().navigateUp()
                        }
                    }
                }
            }
        }
    }

    private fun actualizarCamposVisibles(codigoDestino: String) {
        val necesitaVehiculo = codigoDestino == "vehiculo" || codigoDestino == "ambos"
        val necesitaMgp = codigoDestino == "mgp" || codigoDestino == "ambos"

        mostrarCampo(necesitaVehiculo, binding.textLabelVehiculo, binding.layoutVehiculo)
        if (!necesitaVehiculo) {
            binding.layoutVehiculo.error = null
            vehiculoInactivoSeleccionado = false
        } else {
            if (listaVehiculos.isEmpty()) {
                binding.layoutVehiculo.error = getString(R.string.error_no_hay_vehiculos_activos)
                vehiculoInactivoSeleccionado = false
            }
        }

        mostrarCampo(necesitaMgp, binding.textLabelDescripcionMgp, binding.layoutDescripcionMgp)
        if (!necesitaMgp) {
            binding.layoutDescripcionMgp.error = null
        }
        actualizarEstadoBotonEnviar()
    }

    private fun actualizarBloqueosPorOrden(ordenes: List<Orden>) {
        vehiculoBloqueadoPorOrden = false
        mgpBloqueadoPorOrden = false

        val estadosActivos = setOf("pendiente", "abierta", "abierta_tarde")
        ordenes.filter { it.estado.trim().lowercase() in estadosActivos }.forEach { orden ->
            val detalles = orden.detalles.orEmpty()
            if (detalles.isEmpty()) {
                // Si faltan líneas en la respuesta, bloquear ambos destinos por seguridad.
                vehiculoBloqueadoPorOrden = true
                mgpBloqueadoPorOrden = true
            } else {
                detalles.forEach { linea ->
                    when {
                        linea.tipo_destino.equals("ambos", ignoreCase = true) -> {
                            vehiculoBloqueadoPorOrden = true
                            mgpBloqueadoPorOrden = true
                        }
                        linea.tipo_destino.equals("mgp", ignoreCase = true) || linea.vehiculo_id == null ->
                            mgpBloqueadoPorOrden = true
                        else -> vehiculoBloqueadoPorOrden = true
                    }
                }
            }
        }
    }

    private fun actualizarDisponibilidadDestinos() {
        val puedeVehiculo = ordenesVerificadas && !vehiculoBloqueadoPorOrden
        val puedeMgp = ordenesVerificadas && !mgpBloqueadoPorOrden
        binding.btnDestinoVehiculo.isEnabled = puedeVehiculo
        binding.btnDestinoMgp.isEnabled = puedeMgp
        binding.btnDestinoAmbos.isEnabled = puedeVehiculo && puedeMgp

        val idSeleccionado = binding.toggleDestino.checkedButtonId
        val seleccionadoDisponible = when (idSeleccionado) {
            R.id.btnDestinoVehiculo -> puedeVehiculo
            R.id.btnDestinoMgp -> puedeMgp
            R.id.btnDestinoAmbos -> puedeVehiculo && puedeMgp
            else -> false
        }
        if (!seleccionadoDisponible) {
            when {
                puedeVehiculo -> binding.toggleDestino.check(R.id.btnDestinoVehiculo)
                puedeMgp -> binding.toggleDestino.check(R.id.btnDestinoMgp)
                else -> binding.toggleDestino.clearChecked()
            }
        }

        if (binding.toggleDestino.checkedButtonId != View.NO_ID) {
            val destino = when (binding.toggleDestino.checkedButtonId) {
                R.id.btnDestinoMgp -> "mgp"
                R.id.btnDestinoAmbos -> "ambos"
                else -> "vehiculo"
            }
            actualizarCamposVisibles(destino)
        } else {
            mostrarCampo(false, binding.textLabelVehiculo, binding.layoutVehiculo)
            mostrarCampo(false, binding.textLabelDescripcionMgp, binding.layoutDescripcionMgp)
            actualizarEstadoBotonEnviar()
        }
    }

    private fun actualizarEstadoBotonEnviar() {
        val destinoId = binding.toggleDestino.checkedButtonId
        val destinoDisponible = when (destinoId) {
            R.id.btnDestinoVehiculo -> ordenesVerificadas && !vehiculoBloqueadoPorOrden
            R.id.btnDestinoMgp -> ordenesVerificadas && !mgpBloqueadoPorOrden
            R.id.btnDestinoAmbos -> ordenesVerificadas && !vehiculoBloqueadoPorOrden && !mgpBloqueadoPorOrden
            else -> false
        }
        val requiereVehiculo = destinoId == R.id.btnDestinoVehiculo || destinoId == R.id.btnDestinoAmbos
        binding.btnEnviar.isEnabled = destinoDisponible && !solicitudEnviandose &&
            (!requiereVehiculo || listaVehiculos.isNotEmpty())
    }

    private fun enviarSolicitud() {
        binding.layoutActividad.error = null
        binding.layoutDescripcionMgp.error = null
        if (!vehiculoInactivoSeleccionado) {
            binding.layoutVehiculo.error = null
        }
        binding.textError.isVisible = false

        val codigoDestino = when (binding.toggleDestino.checkedButtonId) {
            R.id.btnDestinoMgp -> "mgp"
            R.id.btnDestinoAmbos -> "ambos"
            else -> "vehiculo"
        }

        val necesitaVehiculo = codigoDestino == "vehiculo" || codigoDestino == "ambos"
        val necesitaMgp = codigoDestino == "mgp" || codigoDestino == "ambos"

        if (!ordenesVerificadas ||
            (necesitaVehiculo && vehiculoBloqueadoPorOrden) ||
            (necesitaMgp && mgpBloqueadoPorOrden)
        ) {
            val mensaje = when {
                !ordenesVerificadas -> R.string.error_verificar_ordenes_activas
                vehiculoBloqueadoPorOrden && mgpBloqueadoPorOrden -> R.string.ordenes_activas_sin_destinos
                vehiculoBloqueadoPorOrden -> R.string.orden_activa_solo_mgp
                else -> R.string.orden_activa_solo_vehiculo
            }
            Toast.makeText(requireContext(), mensaje, Toast.LENGTH_LONG).show()
            actualizarEstadoBotonEnviar()
            return
        }

        var hasError = false

        val vehiculoId = if (necesitaVehiculo) {
            if (listaVehiculos.isEmpty()) {
                binding.layoutVehiculo.error = getString(R.string.error_no_hay_vehiculos_activos)
                vehiculoInactivoSeleccionado = false
                hasError = true
                null
            } else {
                val txtVeh = binding.spinnerVehiculo.text?.toString()?.trim().orEmpty()
                val indexVeh = nombresVehiculos.indexOfFirst { it.equals(txtVeh, ignoreCase = true) }
                val vId = if (indexVeh in listaVehiculos.indices) listaVehiculos[indexVeh].id else null
                if (!Validadores.idValido(vId)) {
                    binding.layoutVehiculo.error = getString(R.string.error_selecciona_vehiculo)
                    vehiculoInactivoSeleccionado = false
                    hasError = true
                    null
                } else {
                    vId
                }
            }
        } else null

        val actividadInput = binding.inputActividad.text?.toString()
        val resActividad = Validadores.textoLibre(actividadInput, "la actividad", 5, 1000, esObligatorio = true)
        if (!resActividad.esOk) {
            binding.layoutActividad.error = resActividad.mensajeError()
            hasError = true
        }

        var descripcionMgpLimpia: String? = null
        if (necesitaMgp) {
            val mgpInput = binding.inputDescripcionMgp.text?.toString()
            val resMgp = Validadores.textoLibre(mgpInput, "la descripción del equipo MGP", 3, 150, esObligatorio = true)
            if (!resMgp.esOk) {
                binding.layoutDescripcionMgp.error = resMgp.mensajeError()
                hasError = true
            } else {
                descripcionMgpLimpia = resMgp.valorOrNull()
            }
        }

        if (hasError) return

        val actividadLimpia = resActividad.valorOrNull()!!

        model.crearSolicitud(
            tipoDestino = codigoDestino,
            vehiculoId = vehiculoId,
            descripcionMgp = descripcionMgpLimpia,
            descripcionActividad = actividadLimpia
        )
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
