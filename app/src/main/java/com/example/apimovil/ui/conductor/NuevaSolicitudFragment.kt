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
import com.example.apimovil.data.models.Solicitud
import com.example.apimovil.data.models.Vehiculo
import com.example.apimovil.databinding.FragmentNuevaSolicitudBinding
import com.example.apimovil.ui.common.FiltrosEntrada
import com.example.apimovil.ui.common.Validadores
import com.example.apimovil.ui.common.mostrarCampo
import kotlinx.coroutines.launch

/**
 * El conductor describe QUÉ necesita (vehículo, planta MGP, o ambos) y PARA QUÉ.
 * Permite crear una nueva solicitud o editar una existente si se pasa solicitudId.
 */
class NuevaSolicitudFragment : Fragment(R.layout.fragment_nueva_solicitud) {

    private val model: ConductorViewModel by viewModels()
    private var _binding: FragmentNuevaSolicitudBinding? = null
    private val binding get() = _binding!!

    private var listaVehiculos: List<Vehiculo> = emptyList()
    private var nombresVehiculos: List<String> = emptyList()
    private var vehiculoSeleccionadoId: Int? = null
    private var solicitudId: Int = -1
    private var solicitudOriginal: Solicitud? = null
    private var vehiculoInactivoSeleccionado = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentNuevaSolicitudBinding.bind(view)
        binding.btnVolver.setOnClickListener { findNavController().navigateUp() }

        solicitudId = arguments?.getInt("solicitudId") ?: -1
        val esEdicion = solicitudId != -1

        if (esEdicion && !Validadores.idValido(solicitudId)) {
            Toast.makeText(requireContext(), R.string.error_abrir_pantalla, Toast.LENGTH_SHORT).show()
            findNavController().navigateUp()
            return
        }

        binding.inputDescripcionMgp.filters = FiltrosEntrada.limiteYLargo(150)
        binding.inputActividad.filters = FiltrosEntrada.limiteYLargo(1000)

        binding.inputActividad.addTextChangedListener {
            binding.layoutActividad.error = null
            binding.textError.isVisible = false
        }
        binding.inputDescripcionMgp.addTextChangedListener {
            binding.layoutDescripcionMgp.error = null
            binding.textError.isVisible = false
        }

        binding.inputActividad.setOnFocusChangeListener { _, hasFocus ->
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

        if (esEdicion) {
            binding.textTitulo.text = getString(R.string.editar_solicitud)
            binding.btnEnviar.text = getString(R.string.guardar_cambios)
            model.cargarSolicitudPorId(solicitudId)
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
        if (!esEdicion) {
            binding.toggleDestino.check(R.id.btnDestinoVehiculo)
            actualizarCamposVisibles("vehiculo")
        }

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

                            if (!esEdicion && necesitaVehiculo && (vehiculoSeleccionadoId == null || binding.spinnerVehiculo.text.isNullOrEmpty())) {
                                val primerVehiculo = vehiculosActivos.first()
                                vehiculoSeleccionadoId = primerVehiculo.id
                                binding.spinnerVehiculo.setText(nombres.first(), false)
                            } else if (esEdicion && vehiculoSeleccionadoId != null) {
                                val vehActivo = vehiculosActivos.find { it.id == vehiculoSeleccionadoId }
                                if (vehActivo != null) {
                                    val idx = vehiculosActivos.indexOf(vehActivo)
                                    if (idx in nombres.indices) {
                                        binding.spinnerVehiculo.setText(nombres[idx], false)
                                    }
                                } else {
                                    val vehInactivo = todosVehiculos.find { it.id == vehiculoSeleccionadoId }
                                    if (vehInactivo != null) {
                                        val partes = listOfNotNull(
                                            vehInactivo.placa.takeIf { it.isNotBlank() },
                                            vehInactivo.marca.takeIf { it.isNotBlank() },
                                            vehInactivo.modelo.takeIf { it.isNotBlank() },
                                        )
                                        val nombreInactivo = if (partes.isNotEmpty()) partes.joinToString(" - ") else "Vehículo #${vehInactivo.id}"
                                        binding.spinnerVehiculo.setText(nombreInactivo, false)
                                        binding.layoutVehiculo.error = getString(R.string.error_vehiculo_inactivo)
                                        vehiculoInactivoSeleccionado = true
                                    }
                                }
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
                    }
                }

                if (esEdicion) {
                    launch {
                        model.solicitudDetalle.collect { estado ->
                            binding.progress.isVisible = estado.loading
                            estado.data?.let { sol ->
                                solicitudOriginal = sol
                                when (sol.tipo_destino) {
                                    "vehiculo" -> binding.toggleDestino.check(R.id.btnDestinoVehiculo)
                                    "mgp" -> binding.toggleDestino.check(R.id.btnDestinoMgp)
                                    "ambos" -> binding.toggleDestino.check(R.id.btnDestinoAmbos)
                                    else -> binding.toggleDestino.check(R.id.btnDestinoVehiculo)
                                }
                                actualizarCamposVisibles(sol.tipo_destino)

                                if (sol.vehiculo_id != null) {
                                    vehiculoSeleccionadoId = sol.vehiculo_id
                                    val todosVehiculos = model.vehiculos.value.data.orEmpty()
                                    val veh = todosVehiculos.find { it.id == sol.vehiculo_id }
                                    if (veh != null) {
                                        val partes = listOfNotNull(
                                            veh.placa.takeIf { it.isNotBlank() },
                                            veh.marca.takeIf { it.isNotBlank() },
                                            veh.modelo.takeIf { it.isNotBlank() },
                                        )
                                        val nombreVeh = if (partes.isNotEmpty()) partes.joinToString(" - ") else "Vehículo #${veh.id}"
                                        if (!veh.activo) {
                                            binding.spinnerVehiculo.setText(nombreVeh, false)
                                            binding.layoutVehiculo.error = getString(R.string.error_vehiculo_inactivo)
                                            vehiculoInactivoSeleccionado = true
                                        } else {
                                            val idx = listaVehiculos.indexOf(veh)
                                            if (idx in nombresVehiculos.indices) {
                                                binding.spinnerVehiculo.setText(nombresVehiculos[idx], false)
                                            }
                                        }
                                    }
                                }

                                binding.inputDescripcionMgp.setText(sol.descripcion_mgp.orEmpty())
                                binding.inputActividad.setText(sol.descripcion_actividad)
                            }
                            if (estado.error != null) {
                                binding.textError.isVisible = true
                                binding.textError.text = estado.error
                            }
                        }
                    }

                    launch {
                        model.edicionSolicitud.collect { estado ->
                            binding.progress.isVisible = estado.loading
                            binding.btnEnviar.isEnabled = !estado.loading && (listaVehiculos.isNotEmpty() || !binding.layoutVehiculo.isVisible)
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
                                Toast.makeText(requireContext(), R.string.solicitud_actualizada, Toast.LENGTH_SHORT).show()
                                findNavController().navigateUp()
                            }
                        }
                    }
                } else {
                    launch {
                        model.solicitud.collect { estado ->
                            binding.progress.isVisible = estado.loading
                            binding.btnEnviar.isEnabled = !estado.loading && (listaVehiculos.isNotEmpty() || !binding.layoutVehiculo.isVisible)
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
                                findNavController().navigateUp()
                            }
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
                binding.btnEnviar.isEnabled = false
            } else {
                binding.btnEnviar.isEnabled = true
            }
        }

        mostrarCampo(necesitaMgp, binding.textLabelDescripcionMgp, binding.layoutDescripcionMgp)
        if (!necesitaMgp) {
            binding.layoutDescripcionMgp.error = null
        }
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

        if (solicitudId != -1 && solicitudOriginal != null) {
            val orgDestino = solicitudOriginal?.tipo_destino ?: "vehiculo"
            val orgVehiculo = solicitudOriginal?.vehiculo_id
            val orgMgp = solicitudOriginal?.descripcion_mgp?.trim()?.takeIf { it.isNotEmpty() }
            val newMgp = descripcionMgpLimpia?.trim()?.takeIf { it.isNotEmpty() }
            val orgActividad = solicitudOriginal?.descripcion_actividad?.trim().orEmpty()
            val newActividad = actividadLimpia.trim()

            if (orgDestino == codigoDestino && orgVehiculo == vehiculoId && orgMgp == newMgp && orgActividad == newActividad) {
                Toast.makeText(requireContext(), R.string.no_hiciste_cambios, Toast.LENGTH_SHORT).show()
                return
            }
        }

        if (solicitudId != -1) {
            model.editarSolicitud(
                id = solicitudId,
                tipoDestino = codigoDestino,
                vehiculoId = vehiculoId,
                descripcionMgp = descripcionMgpLimpia,
                descripcionActividad = actividadLimpia
            )
        } else {
            model.crearSolicitud(
                tipoDestino = codigoDestino,
                vehiculoId = vehiculoId,
                descripcionMgp = descripcionMgpLimpia,
                descripcionActividad = actividadLimpia
            )
        }
    }

    override fun onDestroyView() {
        model.limpiarEdicionSolicitud()
        _binding = null
        super.onDestroyView()
    }
}
