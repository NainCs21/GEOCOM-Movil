package com.example.apimovil.ui.admin

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.ArrayAdapter
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.textfield.TextInputEditText
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.bumptech.glide.Glide
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.load.model.LazyHeaders
import com.example.apimovil.R
import com.example.apimovil.data.SessionManager
import com.example.apimovil.data.models.Conductor
import com.example.apimovil.data.models.Gasolinera
import com.example.apimovil.data.models.UsuarioSistema
import com.example.apimovil.data.models.Vehiculo
import com.example.apimovil.databinding.DialogFormConductorBinding
import com.example.apimovil.databinding.DialogFormGasolineraBinding
import com.example.apimovil.databinding.DialogFormVehiculoBinding
import com.example.apimovil.databinding.FragmentCatalogosBinding
import com.example.apimovil.ui.common.CargoConductor
import com.example.apimovil.ui.common.FiltroAdapter
import com.example.apimovil.ui.common.FiltrosEntrada
import com.example.apimovil.ui.common.Validadores
import com.example.apimovil.ui.common.configurarNavegacionAdmin
import com.example.apimovil.ui.common.configurarNavegacionSupervisor
import com.example.apimovil.ui.common.esUrlDeApi
import com.example.apimovil.ui.common.formatoCargo
import com.example.apimovil.ui.common.mostrarCampo
import com.example.apimovil.ui.common.normalizarUrlApi
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import com.google.android.material.textfield.TextInputLayout
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.BarcodeEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class CatalogosFragment : Fragment(R.layout.fragment_catalogos) {

    private val model: AdminViewModel by viewModels()
    private var _binding: FragmentCatalogosBinding? = null
    private val binding get() = _binding!!

    private var activeDialog: AlertDialog? = null
    private var activeDialogType: String? = null
    private var activeConductorBinding: DialogFormConductorBinding? = null
    private var activeVehiculoBinding: DialogFormVehiculoBinding? = null
    private var activeGasolineraBinding: DialogFormGasolineraBinding? = null
    // Vistas del diálogo que pide la contraseña del administrador (cambiar contraseña o estado de un usuario)
    private var activeAdminInput: TextInputEditText? = null
    private var activeAdminLayout: TextInputLayout? = null
    private var activeAdminProgress: ProgressBar? = null
    private var activeAdminError: TextView? = null

    private var fotoElegidaVehiculo: File? = null
    private var quitarFotoMarcadaVehiculo: Boolean = false

    private val pickVisualMediaLauncher = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            lifecycleScope.launch(Dispatchers.IO) {
                try {
                    val context = requireContext()
                    val dir = File(context.cacheDir, "vehiculos")
                    if (!dir.exists()) dir.mkdirs()

                    val tempFile = File.createTempFile("vehiculo_sel_", ".jpg", dir)
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(tempFile).use { output ->
                            input.copyTo(output)
                        }
                    }

                    withContext(Dispatchers.Main) {
                        fotoElegidaVehiculo?.delete()
                        fotoElegidaVehiculo = tempFile
                        quitarFotoMarcadaVehiculo = false

                        activeVehiculoBinding?.let { vb ->
                            vb.imgFotoVehiculo.imageTintList = null
                            vb.imgFotoVehiculo.background = null
                            vb.imgFotoVehiculo.setPadding(0, 0, 0, 0)
                            Glide.with(this@CatalogosFragment)
                                .load(tempFile)
                                .centerCrop()
                                .into(vb.imgFotoVehiculo)
                            vb.btnQuitarFoto.isVisible = true
                        }
                    }
                } catch (_: Exception) {}
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentCatalogosBinding.bind(view)
        binding.recycler.layoutManager = LinearLayoutManager(requireContext())

        binding.inputBuscarConductor.filters = FiltrosEntrada.limiteYLargo(50)
        binding.inputBuscarVehiculo.filters = FiltrosEntrada.limiteYLargo(50)

        val bottomNav = binding.incluirNavInferior.root
        if (SessionManager.esAdmin) {
            bottomNav.menu.clear()
            bottomNav.inflateMenu(R.menu.bottom_nav_admin)
            bottomNav.configurarNavegacionAdmin(findNavController(), R.id.catalogosFragment)
        } else {
            bottomNav.menu.clear()
            bottomNav.inflateMenu(R.menu.bottom_nav_supervisor)
            bottomNav.configurarNavegacionSupervisor(findNavController(), R.id.catalogosFragment)
        }

        binding.btnVolver.setOnClickListener { findNavController().navigateUp() }

        binding.btnNuevo.isVisible = SessionManager.esAdmin
        binding.btnUsuarios.isVisible = SessionManager.esAdmin
        binding.btnNuevo.setOnClickListener { mostrarDialogoNuevo() }

        binding.toggleCatalogo.check(R.id.btnConductores)
        mostrarConductores()

        binding.btnConductores.setOnClickListener { mostrarConductores() }
        binding.btnVehiculos.setOnClickListener { mostrarVehiculos() }
        binding.btnGasolineras.setOnClickListener { mostrarGasolineras() }
        binding.btnUsuarios.setOnClickListener { mostrarUsuarios() }

        binding.inputBuscarConductor.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val b = _binding ?: return
                if (b.toggleCatalogo.checkedButtonId == R.id.btnConductores) {
                    val estado = model.conductores.value
                    pintarConductores(estado.loading, estado.error, aplicarFiltroConductores(estado.data))
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.inputBuscarVehiculo.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val b = _binding ?: return
                if (b.toggleCatalogo.checkedButtonId == R.id.btnVehiculos) {
                    val estado = model.vehiculos.value
                    pintar(estado.loading, estado.error, aplicarFiltrosVehiculos(estado.data))
                }
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.toggleFiltroCombustible.addOnButtonCheckedListener { _, _, isChecked ->
            val b = _binding ?: return@addOnButtonCheckedListener
            if (isChecked && b.toggleCatalogo.checkedButtonId == R.id.btnVehiculos) {
                val estado = model.vehiculos.value
                pintar(estado.loading, estado.error, aplicarFiltrosVehiculos(estado.data))
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    model.conductores.collect { estado ->
                        val b = _binding ?: return@collect
                        if (b.toggleCatalogo.checkedButtonId == R.id.btnConductores) {
                            pintarConductores(estado.loading, estado.error, aplicarFiltroConductores(estado.data))
                        }
                    }
                }
                launch {
                    model.vehiculos.collect { estado ->
                        val b = _binding ?: return@collect
                        if (b.toggleCatalogo.checkedButtonId == R.id.btnVehiculos) {
                            pintar(estado.loading, estado.error, aplicarFiltrosVehiculos(estado.data))
                        }
                    }
                }
                launch {
                    model.gasolineras.collect { estado ->
                        val b = _binding ?: return@collect
                        if (b.toggleCatalogo.checkedButtonId == R.id.btnGasolineras) {
                            pintar(estado.loading, estado.error, estado.data?.map {
                                val dirStr = it.direccion ?: getString(R.string.no_disponible)
                                val qrSubtitulo = if (it.requiere_qr) {
                                    "QR: ${it.codigo_qr}"
                                } else {
                                    getString(R.string.sin_qr)
                                }
                                FilaDoble(
                                    id = it.id,
                                    titulo = it.nombre,
                                    subtitulo = "$dirStr · $qrSubtitulo"
                                )
                            })
                        }
                    }
                }
                launch {
                    model.usuarios.collect { estado ->
                        val b = _binding ?: return@collect
                        if (b.toggleCatalogo.checkedButtonId == R.id.btnUsuarios) {
                            pintar(estado.loading, estado.error, estado.data?.map { u ->
                                val rolStr = if (u.rol == "admin") getString(R.string.administrador) else getString(R.string.rol_supervisor)
                                val activoStr = if (!u.activo) " · " + getString(R.string.inactivo) else ""
                                FilaDoble(
                                    id = u.id,
                                    titulo = u.nombre,
                                    subtitulo = "${u.correo} · $rolStr$activoStr",
                                    iconRes = R.drawable.ic_person
                                )
                            })
                        }
                    }
                }
                launch {
                    model.accionCatalogo.collect { estado ->
                        val dlg = activeDialog
                        val mensajeText = when (model.ultimoTipoAccion) {
                            "contrasena" -> getString(R.string.contrasena_actualizada)
                            "reactivado" -> getString(R.string.registro_reactivado)
                            "usuario_desactivado" -> getString(R.string.usuario_desactivado)
                            "usuario_reactivado" -> getString(R.string.usuario_reactivado)
                            else -> getString(R.string.registro_exitoso)
                        }

                        if (dlg != null && dlg.isShowing) {
                            val posBtn = dlg.getButton(AlertDialog.BUTTON_POSITIVE)
                            posBtn?.isEnabled = !estado.loading
                            if (activeDialogType == "contrasena_admin") {
                                // Este diálogo conserva su texto "Aceptar"; solo se bloquea mientras la API responde
                                dlg.getButton(AlertDialog.BUTTON_NEGATIVE)?.isEnabled = !estado.loading
                                activeAdminInput?.isEnabled = !estado.loading
                                activeAdminProgress?.isVisible = estado.loading
                            } else if (estado.loading) {
                                posBtn?.text = getString(R.string.guardando)
                            } else {
                                posBtn?.text = getString(R.string.guardar)
                            }

                            if (estado.error != null) {
                                val campos = estado.camposError
                                var mostradoEnDialogo = false
                                when (activeDialogType) {
                                    "conductor" -> activeConductorBinding?.let { cb ->
                                        mostradoEnDialogo = listOf(
                                            cb.layoutNombre.ponerErrorDe(campos, "nombre"),
                                            cb.layoutCorreo.ponerErrorDe(campos, "correo", "email"),
                                            cb.layoutPassword.ponerErrorDe(campos, "contrasena", "password"),
                                            cb.layoutTelefono.ponerErrorDe(campos, "telefono"),
                                            cb.layoutCargo.ponerErrorDe(campos, "cargo")
                                        ).any { it }
                                    }
                                    "vehiculo" -> activeVehiculoBinding?.let { vb ->
                                        mostradoEnDialogo = listOf(
                                            vb.layoutPlaca.ponerErrorDe(campos, "placa"),
                                            vb.layoutMarca.ponerErrorDe(campos, "marca"),
                                            vb.layoutModelo.ponerErrorDe(campos, "modelo"),
                                            vb.layoutAnio.ponerErrorDe(campos, "anio"),
                                            vb.layoutKilometrajeInicial.ponerErrorDe(campos, "kilometraje_inicial")
                                        ).any { it }
                                    }
                                    "gasolinera" -> activeGasolineraBinding?.let { gb ->
                                        mostradoEnDialogo = listOf(
                                            gb.layoutNombre.ponerErrorDe(campos, "nombre"),
                                            gb.layoutDireccion.ponerErrorDe(campos, "direccion"),
                                            gb.layoutQr.ponerErrorDe(campos, "codigo_qr")
                                        ).any { it }
                                    }
                                    "usuario" -> activeConductorBinding?.let { cb ->
                                        mostradoEnDialogo = listOf(
                                            cb.layoutNombre.ponerErrorDe(campos, "nombre"),
                                            cb.layoutCorreo.ponerErrorDe(campos, "correo", "email"),
                                            cb.layoutPassword.ponerErrorDe(campos, "contrasena", "password"),
                                            cb.layoutCargo.ponerErrorDe(campos, "rol")
                                        ).any { it }
                                    }
                                    "contrasena_admin" -> {
                                        val errorAdmin = campos["contrasena_admin"]
                                        when {
                                            errorAdmin != null -> {
                                                // Primero se borra el campo: su listener limpia el error al cambiar el texto
                                                activeAdminInput?.setText("")
                                                activeAdminError?.isVisible = false
                                                activeAdminLayout?.error = errorAdmin
                                                mostradoEnDialogo = true
                                            }
                                            campos.isEmpty() -> {
                                                activeAdminError?.text = estado.error
                                                activeAdminError?.isVisible = true
                                                mostradoEnDialogo = true
                                            }
                                            else -> {
                                                // El error es de otro dato (por ejemplo la contraseña nueva) y no se corrige aquí
                                                dlg.dismiss()
                                                limpiarDialogoActivo()
                                            }
                                        }
                                    }
                                }
                                if (!mostradoEnDialogo) {
                                    Toast.makeText(requireContext(), estado.error, Toast.LENGTH_LONG).show()
                                }
                                // Ya se mostró: se limpia para que no se repita al volver a esta pantalla
                                model.limpiarAccionCatalogo()
                            } else if (estado.data == true) {
                                val avisoFoto = model.avisoFotoVehiculo
                                if (avisoFoto != null) {
                                    val msg = getString(R.string.error_subir_foto_vehiculo, avisoFoto)
                                    Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show()
                                    model.avisoFotoVehiculo = null
                                } else {
                                    Toast.makeText(requireContext(), mensajeText, Toast.LENGTH_SHORT).show()
                                }
                                dlg.dismiss()
                                limpiarDialogoActivo()
                                fotoElegidaVehiculo = null
                                quitarFotoMarcadaVehiculo = false
                                model.limpiarAccionCatalogo()
                            }
                        } else if (estado.data == true) {
                            Toast.makeText(requireContext(), mensajeText, Toast.LENGTH_SHORT).show()
                            model.limpiarAccionCatalogo()
                        } else if (estado.error != null && _binding != null) {
                            Toast.makeText(requireContext(), estado.error, Toast.LENGTH_SHORT).show()
                            model.limpiarAccionCatalogo()
                        }
                    }
                }
            }
        }
    }

    private fun aplicarFiltroConductores(conductores: List<Conductor>?): List<FilaDoble> {
        val b = _binding ?: return emptyList()
        val queryRaw = b.inputBuscarConductor.text?.toString()?.trim().orEmpty()
        val queryNorm = FiltroAdapter.normalizarTexto(queryRaw)
        val queryTieneDigitos = queryRaw.any { it.isDigit() }
        val queryDigitos = queryRaw.replace(Regex("[^0-9]"), "")

        val filtrados = conductores.orEmpty().filter { cond ->
            if (queryNorm.isEmpty()) return@filter true

            val nombreNorm = FiltroAdapter.normalizarTexto(cond.usuario?.name.orEmpty())
            val cargoFormateado = formatoCargo(cond.cargo)
            val cargoNorm = FiltroAdapter.normalizarTexto(cargoFormateado)
            val telefono = cond.telefono
            val telefonoNorm = FiltroAdapter.normalizarTexto(telefono)

            var matches = nombreNorm.contains(queryNorm) || cargoNorm.contains(queryNorm) || telefonoNorm.contains(queryNorm)

            if (!matches && queryTieneDigitos && queryDigitos.isNotEmpty()) {
                val telefonoDigitos = telefono.replace(Regex("[^0-9]"), "")
                if (telefonoDigitos.contains(queryDigitos)) {
                    matches = true
                }
            }
            matches
        }

        return filtrados.map {
            val cargoLabel = formatoCargo(it.cargo)
            FilaDoble(
                id = it.id,
                titulo = it.usuario?.name ?: getString(R.string.conductor_numero, it.id),
                subtitulo = "${it.telefono} · $cargoLabel" +
                    if (!it.activo) " · " + getString(R.string.inactivo) else ""
            )
        }
    }

    private fun pintarConductores(loading: Boolean, error: String?, items: List<FilaDoble>?) {
        pintar(loading, error, items)
    }

    private fun mostrarDialogoOpciones(id: Int, titulo: String) {
        if (!SessionManager.esAdmin) return
        val context = requireContext()
        val toggleId = binding.toggleCatalogo.checkedButtonId
        val esGasolinera = toggleId == R.id.btnGasolineras
        val esUsuarios = toggleId == R.id.btnUsuarios

        if (esUsuarios) {
            val usuario = model.usuarios.value.data?.find { it.id == id } ?: return
            // La API no acepta cambios sobre la propia cuenta desde aquí: para eso está Mi perfil
            if (usuario.id == SessionManager.usuarioId) {
                Toast.makeText(context, getString(R.string.usa_mi_perfil_para_tu_cuenta), Toast.LENGTH_SHORT).show()
                return
            }
            val opcionesPares = mutableListOf<Pair<String, () -> Unit>>()
            // A otro administrador no se le puede cambiar la contraseña (la API responde 403), solo el estado
            if (usuario.rol != "admin") {
                opcionesPares.add(Pair(getString(R.string.cambiar_contrasena)) { mostrarDialogoEditar(id) })
            }
            if (usuario.activo) {
                opcionesPares.add(Pair(getString(R.string.desactivar)) { confirmarEstadoUsuario(usuario, activar = false) })
            } else {
                opcionesPares.add(Pair(getString(R.string.reactivar)) { confirmarEstadoUsuario(usuario, activar = true) })
            }
            val textosOpciones = opcionesPares.map { it.first }.toTypedArray()
            MaterialAlertDialogBuilder(context)
                .setTitle(titulo)
                .setItems(textosOpciones) { _, which ->
                    opcionesPares.getOrNull(which)?.second?.invoke()
                }
                .show()
            return
        }

        val esActivo = when (toggleId) {
            R.id.btnConductores -> model.conductores.value.data?.find { it.id == id }?.activo == true
            R.id.btnVehiculos -> model.vehiculos.value.data?.find { it.id == id }?.activo == true
            R.id.btnGasolineras -> model.gasolineras.value.data?.find { it.id == id }?.activo == true
            else -> true
        }

        val opcionesPares = mutableListOf<Pair<String, () -> Unit>>()
        if (esGasolinera) {
            val gas = model.gasolineras.value.data?.find { it.id == id }
            if (gas != null && gas.requiere_qr && gas.codigo_qr.isNotBlank()) {
                opcionesPares.add(Pair(getString(R.string.ver_codigo_qr)) { mostrarDialogoVerQr(id) })
            }
        }
        opcionesPares.add(Pair(getString(R.string.editar)) { mostrarDialogoEditar(id) })
        if (esActivo) {
            opcionesPares.add(Pair(getString(R.string.desactivar)) { confirmarDesactivar(id) })
        } else {
            opcionesPares.add(Pair(getString(R.string.reactivar)) { confirmarReactivar(id) })
        }

        val textosOpciones = opcionesPares.map { it.first }.toTypedArray()

        MaterialAlertDialogBuilder(context)
            .setTitle(titulo)
            .setItems(textosOpciones) { _, which ->
                opcionesPares.getOrNull(which)?.second?.invoke()
            }
            .show()
    }

    private fun confirmarReactivar(id: Int) {
        val context = requireContext()
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.reactivar)
            .setMessage(R.string.reactivar_mensaje)
            .setPositiveButton(R.string.reactivar) { _, _ ->
                when (binding.toggleCatalogo.checkedButtonId) {
                    R.id.btnConductores -> model.reactivarConductor(id)
                    R.id.btnVehiculos -> model.reactivarVehiculo(id)
                    R.id.btnGasolineras -> model.reactivarGasolinera(id)
                }
            }
            .setNegativeButton(R.string.cancelar, null)
            .show()
    }

    private fun mostrarDialogoVerQr(id: Int) {
        val gas = model.gasolineras.value.data?.find { it.id == id } ?: return
        if (gas.codigo_qr.isBlank()) return
        val context = requireContext()
        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 32, 48, 16)
            gravity = Gravity.CENTER
        }

        val imageView = ImageView(context).apply {
            layoutParams = LinearLayout.LayoutParams(500, 500).apply { bottomMargin = 16 }
        }
        try {
            val barcodeEncoder = BarcodeEncoder()
            val bitmap = barcodeEncoder.encodeBitmap(gas.codigo_qr, BarcodeFormat.QR_CODE, 500, 500)
            imageView.setImageBitmap(bitmap)
        } catch (_: Exception) {}

        val textQr = TextView(context).apply {
            text = gas.codigo_qr
            textSize = 16f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }

        layout.addView(imageView)
        layout.addView(textQr)

        MaterialAlertDialogBuilder(context)
            .setTitle(gas.nombre)
            .setView(layout)
            .setPositiveButton(R.string.aceptar, null)
            .show()
    }

    private fun confirmarDesactivar(id: Int) {
        val context = requireContext()
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.desactivar)
            .setMessage(R.string.desactivar_mensaje)
            .setPositiveButton(R.string.desactivar) { _, _ ->
                when (binding.toggleCatalogo.checkedButtonId) {
                    R.id.btnConductores -> model.desactivarConductor(id)
                    R.id.btnVehiculos -> model.desactivarVehiculo(id)
                    R.id.btnGasolineras -> model.desactivarGasolinera(id)
                }
            }
            .setNegativeButton(R.string.cancelar, null)
            .show()
    }

    // Activa o desactiva la cuenta de un administrador o supervisor. La API pide la contraseña del admin.
    private fun confirmarEstadoUsuario(usuario: UsuarioSistema, activar: Boolean) {
        val titulo = if (activar) R.string.reactivar else R.string.desactivar
        val mensaje = if (activar) R.string.reactivar_usuario_mensaje else R.string.desactivar_usuario_mensaje
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(titulo)
            .setMessage(mensaje)
            .setPositiveButton(titulo) { _, _ ->
                pedirContrasenaAdmin { contrasenaAdmin ->
                    model.cambiarEstadoUsuario(usuario.id, activar, contrasenaAdmin)
                }
            }
            .setNegativeButton(R.string.cancelar, null)
            .show()
    }

    // Pide la contraseña del administrador que hace el cambio. La valida la API (contrasena_admin)
    // y la respuesta llega por accionCatalogo, que pinta el error en este mismo diálogo.
    private fun pedirContrasenaAdmin(alConfirmar: (String) -> Unit) {
        val context = context ?: return
        val dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_confirmar_contrasena, null)
        val input = dialogView.findViewById<TextInputEditText>(R.id.inputContrasenaAdmin)
        val layout = dialogView.findViewById<TextInputLayout>(R.id.layoutContrasenaAdmin)
        val progress = dialogView.findViewById<ProgressBar>(R.id.progressVerificacion)
        val textError = dialogView.findViewById<TextView>(R.id.textErrorVerificacion)

        input.filters = FiltrosEntrada.limiteYLargo(128)
        input.addTextChangedListener {
            layout.error = null
            textError.isVisible = false
        }

        val d = MaterialAlertDialogBuilder(context)
            .setTitle(R.string.dialog_confirmar_contrasena_titulo)
            .setView(dialogView)
            .setPositiveButton(R.string.aceptar, null)
            .setNegativeButton(R.string.cancelar, null)
            .create()

        d.setOnDismissListener {
            if (activeDialog === d) limpiarDialogoActivo()
        }

        activeDialog = d
        activeDialogType = "contrasena_admin"
        activeAdminInput = input
        activeAdminLayout = layout
        activeAdminProgress = progress
        activeAdminError = textError

        d.setOnShowListener {
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val res = Validadores.contrasenaLogin(input.text?.toString())
                if (!res.esOk) {
                    layout.error = res.mensajeError()
                    return@setOnClickListener
                }
                layout.error = null
                textError.isVisible = false
                alConfirmar(res.valorOrNull()!!)
            }
        }
        d.show()
    }

    private fun limpiarDialogoActivo() {
        activeDialog = null
        activeDialogType = null
        activeConductorBinding = null
        activeVehiculoBinding = null
        activeGasolineraBinding = null
        activeAdminInput = null
        activeAdminLayout = null
        activeAdminProgress = null
        activeAdminError = null
    }

    // Pone en el campo el primer error que venga en alguna de las claves. Devuelve si encontró alguno.
    private fun TextInputLayout.ponerErrorDe(campos: Map<String, String>, vararg claves: String): Boolean {
        val mensaje = claves.firstNotNullOfOrNull { campos[it] } ?: return false
        this.error = mensaje
        return true
    }

    private fun mostrarDialogoNuevo() {
        mostrarDialogoFormulario(null)
    }

    private fun mostrarDialogoEditar(id: Int) {
        when (binding.toggleCatalogo.checkedButtonId) {
            R.id.btnConductores -> {
                val item = model.conductores.value.data?.find { it.id == id }
                mostrarDialogoFormulario(item)
            }
            R.id.btnVehiculos -> {
                val item = model.vehiculos.value.data?.find { it.id == id }
                mostrarDialogoFormulario(item)
            }
            R.id.btnGasolineras -> {
                val item = model.gasolineras.value.data?.find { it.id == id }
                mostrarDialogoFormulario(item)
            }
            R.id.btnUsuarios -> {
                val item = model.usuarios.value.data?.find { it.id == id }
                mostrarDialogoFormulario(item)
            }
        }
    }

    private fun mostrarPlaceholderFotoVehiculo(binding: DialogFormVehiculoBinding) {
        Glide.with(this).clear(binding.imgFotoVehiculo)
        binding.imgFotoVehiculo.setImageResource(R.drawable.ic_vehiculo)
        binding.imgFotoVehiculo.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.marca))
        binding.imgFotoVehiculo.background = ContextCompat.getDrawable(requireContext(), R.drawable.bg_tarjeta_info)
        val paddingPx = (24 * resources.displayMetrics.density).toInt()
        binding.imgFotoVehiculo.setPadding(paddingPx, paddingPx, paddingPx, paddingPx)
        binding.btnQuitarFoto.isVisible = false
    }

    private fun mostrarDialogoFormulario(item: Any?) {
        val context = requireContext()
        val esEdicion = item != null

        when (binding.toggleCatalogo.checkedButtonId) {
            R.id.btnConductores -> {
                val cond = item as? Conductor
                val diagBinding = DialogFormConductorBinding.inflate(LayoutInflater.from(context))

                diagBinding.inputNombre.filters = FiltrosEntrada.limiteYLargo(100, "^[\\p{L} .'-]+$")
                diagBinding.inputCorreo.filters = FiltrosEntrada.limiteYLargo(254)
                diagBinding.inputPassword.filters = FiltrosEntrada.limiteYLargo(128)
                diagBinding.inputPasswordConfirmar.filters = FiltrosEntrada.limiteYLargo(128)
                diagBinding.inputTelefono.filters = FiltrosEntrada.limiteYLargo(20, "^[0-9 \\-+()]+$")

                val adapterCargo = ArrayAdapter(context, android.R.layout.simple_list_item_1, CargoConductor.etiquetas())
                diagBinding.inputCargo.setAdapter(adapterCargo)

                mostrarCampo(!esEdicion, diagBinding.textLabelPasswordConfirmar, diagBinding.layoutPasswordConfirmar)

                if (esEdicion && cond != null) {
                    diagBinding.inputNombre.setText(cond.usuario?.name)
                    diagBinding.inputCorreo.setText(cond.usuario?.email)
                    diagBinding.inputPassword.hint = getString(R.string.contrasena_opcional_hint)
                    diagBinding.inputTelefono.setText(cond.telefono)

                    val cargoEnum = CargoConductor.desdeApi(cond.cargo)
                    if (cargoEnum != null) {
                        diagBinding.inputCargo.setText(cargoEnum.etiqueta, false)
                    } else {
                        diagBinding.inputCargo.setText(CargoConductor.etiquetas()[0], false)
                    }
                } else {
                    diagBinding.inputCargo.setText(CargoConductor.etiquetas()[0], false)
                }

                diagBinding.inputNombre.addTextChangedListener { diagBinding.layoutNombre.error = null }
                diagBinding.inputCorreo.addTextChangedListener { diagBinding.layoutCorreo.error = null }
                diagBinding.inputPassword.addTextChangedListener {
                    diagBinding.layoutPassword.error = null
                    diagBinding.layoutPasswordConfirmar.error = null
                    if (esEdicion) {
                        val tieneTexto = !it.isNullOrEmpty()
                        mostrarCampo(tieneTexto, diagBinding.textLabelPasswordConfirmar, diagBinding.layoutPasswordConfirmar)
                        if (!tieneTexto) {
                            diagBinding.inputPasswordConfirmar.setText("")
                        }
                    }
                }
                diagBinding.inputPasswordConfirmar.addTextChangedListener {
                    diagBinding.layoutPasswordConfirmar.error = null
                }
                diagBinding.inputTelefono.addTextChangedListener { diagBinding.layoutTelefono.error = null }
                diagBinding.inputCargo.addTextChangedListener { diagBinding.layoutCargo.error = null }

                val d = MaterialAlertDialogBuilder(context)
                    .setTitle(if (esEdicion) getString(R.string.editar_conductor) else getString(R.string.nuevo_conductor))
                    .setView(diagBinding.root)
                    .setPositiveButton(R.string.guardar, null)
                    .setNegativeButton(R.string.cancelar) { dialog, _ ->
                        dialog.dismiss()
                        activeDialog = null
                        activeDialogType = null
                        activeConductorBinding = null
                    }
                    .create()

                activeDialog = d
                activeDialogType = "conductor"
                activeConductorBinding = diagBinding

                d.setOnShowListener {
                    d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val nombreStr = diagBinding.inputNombre.text?.toString()
                        val correoStr = diagBinding.inputCorreo.text?.toString()
                        val passStr = diagBinding.inputPassword.text?.toString()
                        val passConfirmStr = diagBinding.inputPasswordConfirmar.text?.toString()
                        val telefonoStr = diagBinding.inputTelefono.text?.toString()
                        val cargoStr = diagBinding.inputCargo.text?.toString()

                        val resNombre = Validadores.nombrePersona(nombreStr)
                        val resCorreo = Validadores.correo(correoStr)
                        val resPass = Validadores.contrasenaNueva(passStr, esEdicion, correo = correoStr, nombre = nombreStr)
                        val resTelefono = Validadores.telefono(telefonoStr)
                        val resCargo = Validadores.cargo(cargoStr)

                        var hasError = false
                        if (!resNombre.esOk) { diagBinding.layoutNombre.error = resNombre.mensajeError(); hasError = true }
                        if (!resCorreo.esOk) { diagBinding.layoutCorreo.error = resCorreo.mensajeError(); hasError = true }
                        if (!resPass.esOk) { diagBinding.layoutPassword.error = resPass.mensajeError(); hasError = true }
                        if (!resTelefono.esOk) { diagBinding.layoutTelefono.error = resTelefono.mensajeError(); hasError = true }
                        if (!resCargo.esOk) { diagBinding.layoutCargo.error = resCargo.mensajeError(); hasError = true }

                        val exigeConfirmar = !esEdicion || !passStr.isNullOrEmpty()
                        if (exigeConfirmar && passStr != passConfirmStr) {
                            diagBinding.layoutPasswordConfirmar.error = getString(R.string.error_contrasenas_no_coinciden)
                            hasError = true
                        }

                        if (!esEdicion && resCorreo.esOk) {
                            val correoNorm = resCorreo.valorOrNull()!!.lowercase()
                            val existeCond = model.conductores.value.data?.any { it.usuario?.email?.trim()?.equals(correoNorm, ignoreCase = true) == true } == true
                            val existeUser = model.usuarios.value.data?.any { it.correo.trim().equals(correoNorm, ignoreCase = true) } == true
                            if (existeCond || existeUser) {
                                diagBinding.layoutCorreo.error = getString(R.string.error_duplicado_correo)
                                hasError = true
                            }
                        }

                        if (hasError) return@setOnClickListener

                        val cargoFinal = if (esEdicion && cond != null && cargoStr?.trim() == cond.cargo) {
                            cond.cargo
                        } else {
                            resCargo.valorOrNull()!!
                        }

                        if (esEdicion && cond != null) {
                            val sinCambios = (resPass.valorOrNull() == null) &&
                                    resNombre.valorOrNull() == cond.usuario?.name &&
                                    resCorreo.valorOrNull().equals(cond.usuario?.email, ignoreCase = true) &&
                                    resTelefono.valorOrNull() == cond.telefono &&
                                    cargoFinal == cond.cargo
                            if (sinCambios) {
                                d.dismiss()
                                Toast.makeText(context, getString(R.string.no_hiciste_cambios), Toast.LENGTH_SHORT).show()
                                return@setOnClickListener
                            }
                        }

                        val map = mutableMapOf<String, Any?>(
                            "nombre" to resNombre.valorOrNull()!!,
                            "correo" to resCorreo.valorOrNull()!!,
                            "telefono" to resTelefono.valorOrNull()!!,
                            "cargo" to cargoFinal
                        )
                        if (resPass.valorOrNull() != null) {
                            map["contrasena"] = resPass.valorOrNull()!!
                        }
                        val posBtn = d.getButton(AlertDialog.BUTTON_POSITIVE)
                        posBtn.isEnabled = false
                        posBtn.text = getString(R.string.guardando)
                        if (esEdicion && cond != null) {
                            model.editarConductor(cond.id, map)
                        } else {
                            model.crearConductor(map)
                        }
                    }
                }
                d.show()
            }
            R.id.btnVehiculos -> {
                val veh = item as? Vehiculo
                val diagBinding = DialogFormVehiculoBinding.inflate(LayoutInflater.from(context))

                fotoElegidaVehiculo = null
                quitarFotoMarcadaVehiculo = false

                diagBinding.inputPlaca.filters = FiltrosEntrada.limiteYLargo(15, "^[a-zA-Z0-9 -]+$")
                diagBinding.inputMarca.filters = FiltrosEntrada.limiteYLargo(50, "^[a-zA-Z0-9\\p{L} .\\-/+]+$")
                diagBinding.inputModelo.filters = FiltrosEntrada.limiteYLargo(80, "^[a-zA-Z0-9\\p{L} .\\-/+]+$")
                diagBinding.inputAnio.filters = FiltrosEntrada.limiteYLargo(4, "^[0-9]+$")
                diagBinding.inputKilometrajeInicial.filters = FiltrosEntrada.limiteYLargo(7, "^[0-9]+$")

                val opcionesCombustible = arrayOf("Diesel", "Gasolina")
                val mapaCombustible = mapOf("Diesel" to "diesel", "Gasolina" to "gasolina", "Diésel" to "diesel")
                val adapterCombustible = ArrayAdapter(context, android.R.layout.simple_list_item_1, opcionesCombustible)
                diagBinding.inputCombustible.setAdapter(adapterCombustible)

                diagBinding.btnElegirFoto.setOnClickListener {
                    pickVisualMediaLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }

                diagBinding.btnQuitarFoto.setOnClickListener {
                    fotoElegidaVehiculo?.delete()
                    fotoElegidaVehiculo = null
                    if (!veh?.foto_url.isNullOrBlank()) {
                        quitarFotoMarcadaVehiculo = true
                    }
                    mostrarPlaceholderFotoVehiculo(diagBinding)
                }

                if (esEdicion && veh != null) {
                    diagBinding.inputPlaca.setText(veh.placa)
                    diagBinding.inputAnio.setText(veh.anio?.toString() ?: "")
                    diagBinding.inputMarca.setText(veh.marca)
                    diagBinding.inputModelo.setText(veh.modelo)
                    val combText = when (veh.tipo_combustible.lowercase()) {
                        "gasolina" -> "Gasolina"
                        else -> getString(R.string.diesel_combustible)
                    }
                    diagBinding.inputCombustible.setText(combText, false)
                    diagBinding.textLabelKilometrajeInicial.isVisible = false
                    diagBinding.layoutKilometrajeInicial.isVisible = false

                    if (!veh.foto_url.isNullOrBlank()) {
                        val urlNorm = normalizarUrlApi(veh.foto_url)
                        if (esUrlDeApi(urlNorm)) {
                            val token = SessionManager.token
                            val glideUrl = GlideUrl(
                                urlNorm,
                                LazyHeaders.Builder()
                                    .addHeader("Authorization", "Bearer $token")
                                    .build()
                            )
                            diagBinding.imgFotoVehiculo.imageTintList = null
                            diagBinding.imgFotoVehiculo.background = null
                            diagBinding.imgFotoVehiculo.setPadding(0, 0, 0, 0)
                            Glide.with(this)
                                .load(glideUrl)
                                .centerCrop()
                                .placeholder(R.drawable.ic_vehiculo)
                                .error(R.drawable.ic_vehiculo)
                                .into(diagBinding.imgFotoVehiculo)
                            diagBinding.btnQuitarFoto.isVisible = true
                        } else {
                            mostrarPlaceholderFotoVehiculo(diagBinding)
                        }
                    } else {
                        mostrarPlaceholderFotoVehiculo(diagBinding)
                    }
                } else {
                    diagBinding.inputCombustible.setText(getString(R.string.diesel_combustible), false)
                    mostrarPlaceholderFotoVehiculo(diagBinding)
                }

                diagBinding.inputPlaca.addTextChangedListener { diagBinding.layoutPlaca.error = null }
                diagBinding.inputMarca.addTextChangedListener { diagBinding.layoutMarca.error = null }
                diagBinding.inputModelo.addTextChangedListener { diagBinding.layoutModelo.error = null }
                diagBinding.inputAnio.addTextChangedListener { diagBinding.layoutAnio.error = null }
                diagBinding.inputKilometrajeInicial.addTextChangedListener { diagBinding.layoutKilometrajeInicial.error = null }

                val d = MaterialAlertDialogBuilder(context)
                    .setTitle(if (esEdicion) getString(R.string.editar_vehiculo) else getString(R.string.nuevo_vehiculo))
                    .setView(diagBinding.root)
                    .setPositiveButton(R.string.guardar, null)
                    .setNegativeButton(R.string.cancelar) { dialog, _ ->
                        dialog.dismiss()
                        fotoElegidaVehiculo?.delete()
                        fotoElegidaVehiculo = null
                        quitarFotoMarcadaVehiculo = false
                        activeDialog = null
                        activeDialogType = null
                        activeVehiculoBinding = null
                    }
                    .create()

                activeDialog = d
                activeDialogType = "vehiculo"
                activeVehiculoBinding = diagBinding

                d.setOnShowListener {
                    d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val placaStr = diagBinding.inputPlaca.text?.toString()
                        val marcaStr = diagBinding.inputMarca.text?.toString()
                        val modeloStr = diagBinding.inputModelo.text?.toString()
                        val anioStr = diagBinding.inputAnio.text?.toString()
                        val combStr = diagBinding.inputCombustible.text?.toString()
                        val kmInicialStr = diagBinding.inputKilometrajeInicial.text?.toString()

                        val resPlaca = Validadores.placa(placaStr)
                        val resMarca = Validadores.marcaModelo(marcaStr, "la marca", 50)
                        val resModelo = Validadores.marcaModelo(modeloStr, "el modelo", 80)
                        val resAnio = Validadores.anio(anioStr)
                        val resKmInicial = Validadores.kilometrajeInicial(if (esEdicion) null else kmInicialStr)

                        var hasError = false
                        if (!resPlaca.esOk) { diagBinding.layoutPlaca.error = resPlaca.mensajeError(); hasError = true }
                        if (!resMarca.esOk) { diagBinding.layoutMarca.error = resMarca.mensajeError(); hasError = true }
                        if (!resModelo.esOk) { diagBinding.layoutModelo.error = resModelo.mensajeError(); hasError = true }
                        if (!resAnio.esOk) { diagBinding.layoutAnio.error = resAnio.mensajeError(); hasError = true }
                        if (!resKmInicial.esOk) { diagBinding.layoutKilometrajeInicial.error = resKmInicial.mensajeError(); hasError = true }

                        if (resPlaca.esOk) {
                            val placaNorm = resPlaca.valorOrNull()!!.uppercase().trim()
                            val existePlaca = model.vehiculos.value.data?.any { v ->
                                (v.id != veh?.id) && v.placa.trim().equals(placaNorm, ignoreCase = true)
                            } == true
                            if (existePlaca) {
                                diagBinding.layoutPlaca.error = getString(R.string.error_duplicado_placa)
                                hasError = true
                            }
                        }

                        if (hasError) return@setOnClickListener

                        val tipoCombustibleVal = mapaCombustible[combStr?.trim()] ?: "diesel"

                        if (esEdicion && veh != null) {
                            val sinCambios = (fotoElegidaVehiculo == null) &&
                                    !quitarFotoMarcadaVehiculo &&
                                    resPlaca.valorOrNull() == veh.placa &&
                                    resMarca.valorOrNull() == veh.marca &&
                                    resModelo.valorOrNull() == veh.modelo &&
                                    resAnio.valorOrNull() == veh.anio &&
                                    tipoCombustibleVal.lowercase() == veh.tipo_combustible.lowercase()
                            if (sinCambios) {
                                d.dismiss()
                                Toast.makeText(context, getString(R.string.no_hiciste_cambios), Toast.LENGTH_SHORT).show()
                                return@setOnClickListener
                            }
                        }

                        val map = mutableMapOf<String, Any?>(
                            "placa" to resPlaca.valorOrNull()!!,
                            "marca" to resMarca.valorOrNull()!!,
                            "modelo" to resModelo.valorOrNull()!!,
                            "anio" to resAnio.valorOrNull(),
                            "tipo_combustible" to tipoCombustibleVal
                        )
                        if (!esEdicion && resKmInicial.valorOrNull() != null) {
                            map["kilometraje_inicial"] = resKmInicial.valorOrNull()!!
                        }
                        val posBtn = d.getButton(AlertDialog.BUTTON_POSITIVE)
                        posBtn.isEnabled = false
                        posBtn.text = getString(R.string.guardando)
                        if (esEdicion && veh != null) {
                            model.editarVehiculo(veh.id, map, fotoElegidaVehiculo, quitarFotoMarcadaVehiculo)
                        } else {
                            model.crearVehiculo(map, fotoElegidaVehiculo)
                        }
                    }
                }
                d.show()
            }
            R.id.btnGasolineras -> {
                val gas = item as? Gasolinera
                val diagBinding = DialogFormGasolineraBinding.inflate(LayoutInflater.from(context))

                diagBinding.inputNombre.filters = FiltrosEntrada.limiteYLargo(100, "^[\\p{L}0-9 .,\\-&'#()]+$")
                diagBinding.inputDireccion.filters = FiltrosEntrada.limiteYLargo(255, "^[\\p{L}0-9 .,\\-#/()]+$")
                diagBinding.inputQr.filters = FiltrosEntrada.limiteYLargo(100, "^[a-zA-Z0-9_\\-:.]+$")

                val requiereQrInicial = gas?.requiere_qr ?: true
                diagBinding.switchRequiereQr.isChecked = requiereQrInicial
                mostrarCampo(requiereQrInicial, diagBinding.textLabelQr, diagBinding.layoutQr)

                diagBinding.inputQr.isEnabled = false
                if (esEdicion && gas != null) {
                    diagBinding.inputNombre.setText(gas.nombre)
                    diagBinding.inputDireccion.setText(gas.direccion)
                    diagBinding.inputQr.setText(gas.codigo_qr)
                }
                // Una gasolinera nueva, o una sin código (por ejemplo la Foránea), debe poder generar su QR
                // para que se pueda activar "Requiere QR". Un código ya asignado no se cambia.
                val puedeGenerarQr = !esEdicion || gas?.codigo_qr.isNullOrBlank()
                if (puedeGenerarQr) {
                    diagBinding.layoutQr.endIconMode = TextInputLayout.END_ICON_CUSTOM
                    diagBinding.layoutQr.setEndIconDrawable(android.R.drawable.ic_menu_rotate)
                    diagBinding.layoutQr.setEndIconContentDescription(getString(R.string.regenerar_qr))
                    diagBinding.layoutQr.setEndIconOnClickListener {
                        diagBinding.inputQr.setText(generarQrAleatorio())
                    }
                    if (!esEdicion && diagBinding.inputQr.text.isNullOrEmpty()) {
                        diagBinding.inputQr.setText(generarQrAleatorio())
                    }
                } else {
                    diagBinding.layoutQr.endIconMode = TextInputLayout.END_ICON_NONE
                }

                diagBinding.switchRequiereQr.setOnCheckedChangeListener { _, isChecked ->
                    mostrarCampo(isChecked, diagBinding.textLabelQr, diagBinding.layoutQr)
                    diagBinding.layoutQr.error = null
                    if (isChecked && puedeGenerarQr && diagBinding.inputQr.text.isNullOrEmpty()) {
                        diagBinding.inputQr.setText(generarQrAleatorio())
                    }
                }

                diagBinding.inputNombre.addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                        diagBinding.layoutNombre.error = null
                    }
                    override fun afterTextChanged(s: Editable?) {}
                })
                diagBinding.inputQr.addTextChangedListener { diagBinding.layoutQr.error = null }
                diagBinding.inputDireccion.addTextChangedListener { diagBinding.layoutDireccion.error = null }

                val d = MaterialAlertDialogBuilder(context)
                    .setTitle(if (esEdicion) getString(R.string.editar_gasolinera) else getString(R.string.nueva_gasolinera))
                    .setView(diagBinding.root)
                    .setPositiveButton(R.string.guardar, null)
                    .setNegativeButton(R.string.cancelar) { dialog, _ ->
                        dialog.dismiss()
                        activeDialog = null
                        activeDialogType = null
                        activeGasolineraBinding = null
                    }
                    .create()

                activeDialog = d
                activeDialogType = "gasolinera"
                activeGasolineraBinding = diagBinding

                d.setOnShowListener {
                    d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val nombreStr = diagBinding.inputNombre.text?.toString()
                        val dirStr = diagBinding.inputDireccion.text?.toString()
                        val qrStr = diagBinding.inputQr.text?.toString()
                        val requiereQr = diagBinding.switchRequiereQr.isChecked

                        val resNombre = Validadores.nombreGasolinera(nombreStr)
                        val resDireccion = Validadores.direccion(dirStr)

                        var hasError = false
                        if (!resNombre.esOk) { diagBinding.layoutNombre.error = resNombre.mensajeError(); hasError = true }
                        if (!resDireccion.esOk) { diagBinding.layoutDireccion.error = resDireccion.mensajeError(); hasError = true }

                        var resQrValue: String? = null
                        if (requiereQr) {
                            val resQr = Validadores.codigoQrNuevo(qrStr)
                            if (!resQr.esOk) { diagBinding.layoutQr.error = resQr.mensajeError(); hasError = true }
                            else { resQrValue = resQr.valorOrNull()!! }
                        }

                        if (resNombre.esOk) {
                            val nombreNorm = normalizarTextoSinAcentos(resNombre.valorOrNull()!!)
                            val existeGas = model.gasolineras.value.data?.any { g ->
                                (g.id != gas?.id) && normalizarTextoSinAcentos(g.nombre) == nombreNorm
                            } == true
                            if (existeGas) {
                                diagBinding.layoutNombre.error = getString(R.string.error_duplicado_gasolinera)
                                hasError = true
                            }
                        }

                        if (hasError) return@setOnClickListener

                        if (esEdicion && gas != null) {
                            val sinCambios = resNombre.valorOrNull() == gas.nombre &&
                                    resDireccion.valorOrNull() == gas.direccion &&
                                    requiereQr == gas.requiere_qr &&
                                    (!requiereQr || resQrValue == gas.codigo_qr)
                            if (sinCambios) {
                                d.dismiss()
                                Toast.makeText(context, getString(R.string.no_hiciste_cambios), Toast.LENGTH_SHORT).show()
                                return@setOnClickListener
                            }
                        }

                        val map = mutableMapOf<String, Any?>(
                            "nombre" to resNombre.valorOrNull()!!,
                            "direccion" to resDireccion.valorOrNull(),
                            "requiere_qr" to requiereQr
                        )
                        if (requiereQr && resQrValue != null) {
                            map["codigo_qr"] = resQrValue
                        }
                        val posBtn = d.getButton(AlertDialog.BUTTON_POSITIVE)
                        posBtn.isEnabled = false
                        posBtn.text = getString(R.string.guardando)
                        if (esEdicion && gas != null) {
                            model.editarGasolinera(gas.id, map)
                        } else {
                            model.crearGasolinera(map)
                        }
                    }
                }
                d.show()
            }
            R.id.btnUsuarios -> {
                val user = item as? UsuarioSistema
                val esEdicion = user != null
                val diagBinding = DialogFormConductorBinding.inflate(LayoutInflater.from(context))

                diagBinding.inputNombre.filters = FiltrosEntrada.limiteYLargo(100, "^[\\p{L} .'-]+$")
                diagBinding.inputCorreo.filters = FiltrosEntrada.limiteYLargo(254)
                diagBinding.inputPassword.filters = FiltrosEntrada.limiteYLargo(128)
                diagBinding.inputPasswordConfirmar.filters = FiltrosEntrada.limiteYLargo(128)

                mostrarCampo(true, diagBinding.textLabelPasswordConfirmar, diagBinding.layoutPasswordConfirmar)

                if (esEdicion) {
                    diagBinding.textLabelNombre.isVisible = false
                    diagBinding.layoutNombre.isVisible = false
                    diagBinding.textLabelCorreo.isVisible = false
                    diagBinding.layoutCorreo.isVisible = false
                    mostrarCampo(false, diagBinding.textLabelTelefono, diagBinding.layoutTelefono)
                    mostrarCampo(false, diagBinding.textLabelCargo, diagBinding.layoutCargo)
                    diagBinding.inputPassword.hint = getString(R.string.contrasena)
                } else {
                    diagBinding.textLabelNombre.isVisible = true
                    diagBinding.layoutNombre.isVisible = true
                    diagBinding.textLabelCorreo.isVisible = true
                    diagBinding.layoutCorreo.isVisible = true
                    mostrarCampo(false, diagBinding.textLabelTelefono, diagBinding.layoutTelefono)
                    mostrarCampo(true, diagBinding.textLabelCargo, diagBinding.layoutCargo)
                    diagBinding.layoutCargo.hint = getString(R.string.rol)
                    val opcionesRol = arrayOf(getString(R.string.administrador), getString(R.string.rol_supervisor))
                    val adapterRol = ArrayAdapter(context, android.R.layout.simple_list_item_1, opcionesRol)
                    (diagBinding.inputCargo as? MaterialAutoCompleteTextView)?.setAdapter(adapterRol)
                    diagBinding.inputCargo.setText(opcionesRol[0], false)
                }

                diagBinding.inputNombre.addTextChangedListener { diagBinding.layoutNombre.error = null }
                diagBinding.inputCorreo.addTextChangedListener { diagBinding.layoutCorreo.error = null }
                diagBinding.inputPassword.addTextChangedListener {
                    diagBinding.layoutPassword.error = null
                    diagBinding.layoutPasswordConfirmar.error = null
                }
                diagBinding.inputPasswordConfirmar.addTextChangedListener {
                    diagBinding.layoutPasswordConfirmar.error = null
                }
                diagBinding.inputCargo.addTextChangedListener { diagBinding.layoutCargo.error = null }

                val tituloDlg = if (esEdicion) getString(R.string.cambiar_contrasena) else getString(R.string.nuevo_usuario_titulo)

                val d = MaterialAlertDialogBuilder(context)
                    .setTitle(tituloDlg)
                    .setView(diagBinding.root)
                    .setPositiveButton(R.string.guardar, null)
                    .setNegativeButton(R.string.cancelar) { dialog, _ ->
                        dialog.dismiss()
                        limpiarDialogoActivo()
                    }
                    .create()

                activeDialog = d
                activeDialogType = "usuario"
                activeConductorBinding = diagBinding

                d.setOnShowListener {
                    d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        if (esEdicion && user != null) {
                            val passStr = diagBinding.inputPassword.text?.toString()
                            val passConfirmStr = diagBinding.inputPasswordConfirmar.text?.toString()
                            val resPass = Validadores.contrasenaNueva(passStr, esEdicion = false, correo = user.correo, nombre = user.nombre)

                            var hasError = false
                            if (!resPass.esOk) {
                                diagBinding.layoutPassword.error = resPass.mensajeError()
                                hasError = true
                            }
                            if (passStr != passConfirmStr) {
                                diagBinding.layoutPasswordConfirmar.error = getString(R.string.error_contrasenas_no_coinciden)
                                hasError = true
                            }
                            if (hasError) return@setOnClickListener

                            // La API también pide la contraseña del administrador que hace el cambio
                            val nuevaContrasena = resPass.valorOrNull()!!
                            d.dismiss()
                            limpiarDialogoActivo()
                            pedirContrasenaAdmin { contrasenaAdmin ->
                                model.cambiarContrasenaUsuario(user.id, nuevaContrasena, contrasenaAdmin)
                            }
                        } else {
                            val nombreStr = diagBinding.inputNombre.text?.toString()
                            val correoStr = diagBinding.inputCorreo.text?.toString()
                            val passStr = diagBinding.inputPassword.text?.toString()
                            val passConfirmStr = diagBinding.inputPasswordConfirmar.text?.toString()
                            val rolStr = diagBinding.inputCargo.text?.toString()?.trim()

                            val resNombre = Validadores.nombrePersona(nombreStr)
                            val resCorreo = Validadores.correo(correoStr)
                            val resPass = Validadores.contrasenaNueva(passStr, esEdicion = false, correo = correoStr, nombre = nombreStr)

                            var hasError = false
                            if (!resNombre.esOk) { diagBinding.layoutNombre.error = resNombre.mensajeError(); hasError = true }
                            if (!resCorreo.esOk) { diagBinding.layoutCorreo.error = resCorreo.mensajeError(); hasError = true }
                            if (!resPass.esOk) { diagBinding.layoutPassword.error = resPass.mensajeError(); hasError = true }

                            if (passStr != passConfirmStr) {
                                diagBinding.layoutPasswordConfirmar.error = getString(R.string.error_contrasenas_no_coinciden)
                                hasError = true
                            }

                            if (resCorreo.esOk) {
                                val correoNorm = resCorreo.valorOrNull()!!.lowercase()
                                val existeCond = model.conductores.value.data?.any { it.usuario?.email?.trim()?.equals(correoNorm, ignoreCase = true) == true } == true
                                val existeUser = model.usuarios.value.data?.any { it.correo.trim().equals(correoNorm, ignoreCase = true) } == true
                                if (existeCond || existeUser) {
                                    diagBinding.layoutCorreo.error = getString(R.string.error_duplicado_correo)
                                    hasError = true
                                }
                            }

                            val rolApi = when (rolStr) {
                                getString(R.string.administrador) -> "admin"
                                getString(R.string.rol_supervisor) -> "contabilidad"
                                else -> null
                            }
                            if (rolApi == null) {
                                diagBinding.layoutCargo.error = getString(R.string.error_rol_requerido)
                                hasError = true
                            } else {
                                diagBinding.layoutCargo.error = null
                            }

                            if (hasError) return@setOnClickListener

                            val map = mapOf(
                                "nombre" to resNombre.valorOrNull()!!,
                                "correo" to resCorreo.valorOrNull()!!,
                                "contrasena" to resPass.valorOrNull()!!,
                                "rol" to rolApi!!
                            )
                            val posBtn = d.getButton(AlertDialog.BUTTON_POSITIVE)
                            posBtn.isEnabled = false
                            posBtn.text = getString(R.string.guardando)
                            model.crearUsuario(map)
                        }
                    }
                }
                d.show()
            }
        }
    }

    private fun normalizarTextoSinAcentos(texto: String): String {
        val norm = Validadores.normalizarTexto(texto)
        val temp = java.text.Normalizer.normalize(norm, java.text.Normalizer.Form.NFD)
        return Regex("\\p{InCombiningDiacriticalMarks}+").replace(temp, "").lowercase()
    }

    private fun generarQrAleatorio(): String {
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        val random = java.security.SecureRandom()
        val sb = StringBuilder(27)
        sb.append("GC-")
        for (i in 0 until 24) {
            val idx = random.nextInt(chars.length)
            sb.append(chars[idx])
        }
        return sb.toString()
    }

    private fun mostrarConductores() {
        val b = _binding ?: return
        b.toggleCatalogo.check(R.id.btnConductores)
        b.layoutFiltrosConductores.isVisible = true
        b.layoutFiltrosVehiculos.isVisible = false
        b.inputBuscarVehiculo.setText("")
        b.btnNuevo.text = getString(R.string.nuevo_conductor_btn)
        val estado = model.conductores.value
        if (estado.data != null) {
            pintarConductores(estado.loading, estado.error, aplicarFiltroConductores(estado.data))
        }
        model.cargarConductores()
    }

    private fun mostrarVehiculos() {
        val b = _binding ?: return
        b.toggleCatalogo.check(R.id.btnVehiculos)
        b.layoutFiltrosConductores.isVisible = false
        b.layoutFiltrosVehiculos.isVisible = true
        b.inputBuscarConductor.setText("")
        b.btnNuevo.text = getString(R.string.nuevo_vehiculo_btn)
        if (b.toggleFiltroCombustible.checkedButtonId == View.NO_ID) {
            b.toggleFiltroCombustible.check(R.id.btnFiltroTodos)
        }
        val estado = model.vehiculos.value
        if (estado.data != null) {
            pintar(estado.loading, estado.error, aplicarFiltrosVehiculos(estado.data))
        }
        model.cargarVehiculos()
    }

    private fun mostrarGasolineras() {
        val b = _binding ?: return
        b.toggleCatalogo.check(R.id.btnGasolineras)
        b.layoutFiltrosConductores.isVisible = false
        b.layoutFiltrosVehiculos.isVisible = false
        b.btnNuevo.text = getString(R.string.nuevo_gasolinera_btn)
        model.cargarGasolineras()
    }

    private fun mostrarUsuarios() {
        val b = _binding ?: return
        b.toggleCatalogo.check(R.id.btnUsuarios)
        b.layoutFiltrosConductores.isVisible = false
        b.layoutFiltrosVehiculos.isVisible = false
        b.btnNuevo.text = getString(R.string.nuevo_usuario)
        val estado = model.usuarios.value
        if (estado.data != null) {
            pintar(estado.loading, estado.error, estado.data.map { u ->
                val rolStr = if (u.rol == "admin") getString(R.string.administrador) else getString(R.string.rol_supervisor)
                val activoStr = if (!u.activo) " · " + getString(R.string.inactivo) else ""
                FilaDoble(
                    id = u.id,
                    titulo = u.nombre,
                    subtitulo = "${u.correo} · $rolStr$activoStr",
                    iconRes = R.drawable.ic_person
                )
            })
        }
        model.cargarUsuarios()
    }

    private fun aplicarFiltrosVehiculos(vehiculos: List<Vehiculo>?): List<FilaDoble> {
        val b = _binding ?: return emptyList()
        val query = b.inputBuscarVehiculo.text?.toString()?.trim()?.lowercase().orEmpty()
        val filtroCombustibleId = b.toggleFiltroCombustible.checkedButtonId

        val filtrados = vehiculos.orEmpty().filter { veh ->
            val matchesCombustible = when (filtroCombustibleId) {
                R.id.btnFiltroGasolina -> veh.tipo_combustible.equals("gasolina", ignoreCase = true)
                R.id.btnFiltroDiesel -> veh.tipo_combustible.contains("diesel", ignoreCase = true) || veh.tipo_combustible.contains("diésel", ignoreCase = true)
                else -> true
            }

            val textoVehiculo = "${veh.placa} ${veh.marca} ${veh.modelo} ${veh.anio ?: ""} ${veh.tipo_combustible}".lowercase()
            val matchesTexto = query.isEmpty() || textoVehiculo.contains(query)

            matchesCombustible && matchesTexto
        }

        return filtrados.map {
            val rendimientoStr = " · ${it.rendimiento_km_litro ?: 8.0} km/L"
            FilaDoble(
                id = it.id,
                titulo = "${it.placa} · ${it.marca} ${it.modelo}",
                subtitulo = it.tipo_combustible + rendimientoStr +
                    if (!it.activo) " · " + getString(R.string.inactivo) else "",
                iconRes = R.drawable.ic_vehiculo,
                imagenUrl = it.foto_url
            )
        }
    }

    private fun pintar(loading: Boolean, error: String?, items: List<FilaDoble>?) {
        val b = _binding ?: return
        b.progress.isVisible = loading
        b.textError.isVisible = error != null
        b.textError.text = error
        b.recycler.adapter = FilaDobleAdapter(items.orEmpty()) { id, titulo ->
            mostrarDialogoOpciones(id, titulo)
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
