package com.example.apimovil.ui.common

import android.view.LayoutInflater
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.example.apimovil.R
import com.example.apimovil.data.ApiClient
import com.example.apimovil.data.SessionManager
import com.example.apimovil.data.notificaciones.NotificacionesForegroundService
import com.example.apimovil.data.notificaciones.cancelarSincronizacionNotificaciones
import com.example.apimovil.databinding.DialogCambiarContrasenaBinding
import com.example.apimovil.databinding.DialogFormConductorBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PerfilViewModel : ViewModel() {

    private val _perfilState = MutableStateFlow(UiState<Boolean>())
    val perfilState = _perfilState.asStateFlow()

    private val _contrasenaState = MutableStateFlow(UiState<Boolean>())
    val contrasenaState = _contrasenaState.asStateFlow()

    // Pide los datos actuales a /yo. alTerminar se usa para repintar la pantalla cuando llegan.
    fun cargar(alTerminar: (() -> Unit)? = null) {
        viewModelScope.launch {
            try {
                val usuario = ApiClient.api.yo()
                SessionManager.actualizarUsuario(usuario.nombre, usuario.correo, usuario.rol, usuario.telefono, usuario.cargo)
                alTerminar?.invoke()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {}
        }
    }

    fun guardarPerfil(nombre: String, correo: String, telefono: String?, contrasenaActual: String?) {
        viewModelScope.launch {
            _perfilState.value = UiState(loading = true)
            try {
                val map = mutableMapOf<String, Any?>(
                    "nombre" to nombre,
                    "correo" to correo
                )
                if (telefono != null) {
                    map["telefono"] = telefono
                }
                if (!contrasenaActual.isNullOrBlank()) {
                    map["contrasena_actual"] = contrasenaActual
                }
                val u = ApiClient.api.actualizarPerfil(map)
                SessionManager.actualizarUsuario(u.nombre, u.correo, u.rol, u.telefono, u.cargo)
                _perfilState.value = UiState(data = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val interp = interpretarError(e)
                _perfilState.value = UiState(error = interp.mensaje, camposError = interp.camposError)
            }
        }
    }

    fun cambiarContrasena(actual: String, nueva: String) {
        viewModelScope.launch {
            _contrasenaState.value = UiState(loading = true)
            try {
                ApiClient.api.cambiarMiContrasena(mapOf("contrasena_actual" to actual, "contrasena" to nueva))
                _contrasenaState.value = UiState(data = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val interp = interpretarError(e)
                _contrasenaState.value = UiState(error = interp.mensaje, camposError = interp.camposError)
            }
        }
    }

    fun limpiarPerfilState() {
        _perfilState.value = UiState()
    }

    fun limpiarContrasenaState() {
        _contrasenaState.value = UiState()
    }
}

// Cierra la sesión (revoca el token si hay internet) y vuelve al login limpiando la pila.
// Se toman las referencias antes de esperar la red para no tocar la vista si el usuario ya salió.
fun Fragment.cerrarSesionYVolverAlLogin(boton: View) {
    boton.isEnabled = false
    val appContext = requireContext().applicationContext
    val nav = findNavController()
    viewLifecycleOwner.lifecycleScope.launch {
        SessionManager.cerrarSesionRemotaYLocal()
        NotificacionesForegroundService.detener(appContext)
        cancelarSincronizacionNotificaciones(appContext)
        val navOptions = NavOptions.Builder()
            .setPopUpTo(R.id.nav_graph, true)
            .build()
        try {
            nav.navigate(R.id.loginFragment, null, navOptions)
        } catch (_: Exception) {}
    }
}

fun iniciales(nombre: String?): String {
    if (nombre.isNullOrBlank()) return "?"
    val partes = nombre.trim().split(Regex("\\s+"))
    val sb = StringBuilder()
    for (p in partes.take(2)) {
        if (p.isNotEmpty()) {
            sb.append(p[0].uppercaseChar())
        }
    }
    return sb.toString().ifEmpty { "?" }
}

val coloresAvatar = listOf(
    R.color.marca,
    R.color.estado_abierta,
    R.color.estado_completada,
    R.color.estado_pendiente,
    R.color.estado_vencida,
    R.color.marca_oscuro
)

fun Fragment.mostrarDialogoEditarPerfil(model: PerfilViewModel, esConductor: Boolean, onActualizado: () -> Unit) {
    val context = requireContext()
    val diagBinding = DialogFormConductorBinding.inflate(LayoutInflater.from(context))

    diagBinding.inputNombre.filters = FiltrosEntrada.limiteYLargo(100, "^[\\p{L} .'-]+$")
    diagBinding.inputCorreo.filters = FiltrosEntrada.limiteYLargo(254)
    diagBinding.inputPassword.filters = FiltrosEntrada.limiteYLargo(128)
    if (esConductor) {
        diagBinding.inputTelefono.filters = FiltrosEntrada.limiteYLargo(20, "^[0-9 \\-+()]+$")
    }

    mostrarCampo(false, diagBinding.textLabelCargo, diagBinding.layoutCargo)
    mostrarCampo(false, diagBinding.textLabelPasswordConfirmar, diagBinding.layoutPasswordConfirmar)
    mostrarCampo(esConductor, diagBinding.textLabelTelefono, diagBinding.layoutTelefono)

    diagBinding.inputNombre.setText(SessionManager.nombre)
    diagBinding.inputCorreo.setText(SessionManager.correo)
    if (esConductor) {
        diagBinding.inputTelefono.setText(SessionManager.telefono)
    }
    diagBinding.inputPassword.hint = context.getString(R.string.contrasena_actual_necesaria)

    val correoOriginal = SessionManager.correo.orEmpty()
    val nombreOriginal = SessionManager.nombre.orEmpty()
    val telefonoOriginal = SessionManager.telefono.orEmpty()

    diagBinding.inputNombre.addTextChangedListener { diagBinding.layoutNombre.error = null }
    diagBinding.inputCorreo.addTextChangedListener {
        diagBinding.layoutCorreo.error = null
        val correoNuevo = it?.toString()?.trim().orEmpty()
        mostrarCampo(!correoNuevo.equals(correoOriginal, ignoreCase = true), diagBinding.textLabelPassword, diagBinding.layoutPassword)
    }
    diagBinding.inputPassword.addTextChangedListener { diagBinding.layoutPassword.error = null }
    if (esConductor) {
        diagBinding.inputTelefono.addTextChangedListener { diagBinding.layoutTelefono.error = null }
    }

    mostrarCampo(false, diagBinding.textLabelPassword, diagBinding.layoutPassword)

    val d = MaterialAlertDialogBuilder(context)
        .setTitle(R.string.editar_datos)
        .setView(diagBinding.root)
        .setPositiveButton(R.string.guardar, null)
        .setNegativeButton(R.string.cancelar, null)
        .create()

    d.setOnShowListener {
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val nombreStr = diagBinding.inputNombre.text?.toString()
            val correoStr = diagBinding.inputCorreo.text?.toString()
            val passStr = diagBinding.inputPassword.text?.toString()
            val telefonoStr = if (esConductor) diagBinding.inputTelefono.text?.toString() else null

            val resNombre = Validadores.nombrePersona(nombreStr)
            val resCorreo = Validadores.correo(correoStr)
            val resTelefono = if (esConductor) Validadores.telefono(telefonoStr) else Resultado.Ok(null)

            var hasError = false
            if (!resNombre.esOk) { diagBinding.layoutNombre.error = resNombre.mensajeError(); hasError = true }
            if (!resCorreo.esOk) { diagBinding.layoutCorreo.error = resCorreo.mensajeError(); hasError = true }
            if (esConductor && !resTelefono.esOk) { diagBinding.layoutTelefono.error = resTelefono.mensajeError(); hasError = true }

            if (hasError) return@setOnClickListener

            val nombreNuevo = resNombre.valorOrNull()!!
            val correoNuevo = resCorreo.valorOrNull()!!
            val telefonoNuevo = resTelefono.valorOrNull()

            val cambioCorreo = !correoNuevo.equals(correoOriginal, ignoreCase = true)
            val cambioNombre = nombreNuevo != nombreOriginal
            val cambioTelefono = esConductor && (telefonoNuevo != telefonoOriginal)

            if (!cambioCorreo && !cambioNombre && !cambioTelefono) {
                d.dismiss()
                Toast.makeText(context, context.getString(R.string.no_hiciste_cambios), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            var passActualVal: String? = null
            if (cambioCorreo) {
                val resPass = Validadores.contrasenaLogin(passStr)
                if (!resPass.esOk) {
                    diagBinding.layoutPassword.error = context.getString(R.string.error_contrasena_actual_correo)
                    return@setOnClickListener
                }
                passActualVal = resPass.valorOrNull()
            }

            d.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
            d.getButton(AlertDialog.BUTTON_POSITIVE).text = context.getString(R.string.guardando)
            model.guardarPerfil(
                nombre = nombreNuevo,
                correo = correoNuevo,
                telefono = telefonoNuevo,
                contrasenaActual = passActualVal
            )
        }
    }

    val job = viewLifecycleOwner.lifecycleScope.launch {
        viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            model.perfilState.collect { estado ->
                if (estado.loading) {
                    d.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = false
                    d.getButton(AlertDialog.BUTTON_POSITIVE)?.text = context.getString(R.string.guardando)
                } else {
                    d.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = true
                    d.getButton(AlertDialog.BUTTON_POSITIVE)?.text = context.getString(R.string.guardar)
                }

                if (estado.error != null) {
                    val campos = estado.camposError
                    if (campos.containsKey("nombre")) diagBinding.layoutNombre.error = campos["nombre"]
                    if (campos.containsKey("correo") || campos.containsKey("email")) diagBinding.layoutCorreo.error = campos["correo"] ?: campos["email"]
                    if (campos.containsKey("telefono")) diagBinding.layoutTelefono.error = campos["telefono"]
                    if (campos.containsKey("contrasena_actual") || campos.containsKey("password_actual")) {
                        mostrarCampo(true, diagBinding.textLabelPassword, diagBinding.layoutPassword)
                        diagBinding.layoutPassword.error = campos["contrasena_actual"] ?: campos["password_actual"]
                    } else if (campos.isEmpty()) {
                        // Error sin campo (red, servidor): se avisa sin culpar a la contraseña
                        Toast.makeText(context, estado.error, Toast.LENGTH_SHORT).show()
                    }
                } else if (estado.data == true) {
                    Toast.makeText(context, context.getString(R.string.datos_actualizados), Toast.LENGTH_SHORT).show()
                    d.dismiss()
                    model.limpiarPerfilState()
                    onActualizado()
                }
            }
        }
    }

    d.setOnDismissListener {
        job.cancel()
        model.limpiarPerfilState()
    }

    d.show()
}

fun Fragment.mostrarDialogoCambiarContrasena(model: PerfilViewModel) {
    val context = requireContext()
    val diagBinding = DialogCambiarContrasenaBinding.inflate(LayoutInflater.from(context))

    diagBinding.inputPasswordActual.filters = FiltrosEntrada.limiteYLargo(128)
    diagBinding.inputPasswordNueva.filters = FiltrosEntrada.limiteYLargo(128)
    diagBinding.inputPasswordConfirmar.filters = FiltrosEntrada.limiteYLargo(128)

    diagBinding.inputPasswordActual.addTextChangedListener { diagBinding.layoutPasswordActual.error = null }
    diagBinding.inputPasswordNueva.addTextChangedListener { diagBinding.layoutPasswordNueva.error = null }
    diagBinding.inputPasswordConfirmar.addTextChangedListener { diagBinding.layoutPasswordConfirmar.error = null }

    val d = MaterialAlertDialogBuilder(context)
        .setTitle(R.string.cambiar_contrasena)
        .setView(diagBinding.root)
        .setPositiveButton(R.string.guardar, null)
        .setNegativeButton(R.string.cancelar, null)
        .create()

    d.setOnShowListener {
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val actualStr = diagBinding.inputPasswordActual.text?.toString().orEmpty()
            val nuevaStr = diagBinding.inputPasswordNueva.text?.toString()
            val confirmarStr = diagBinding.inputPasswordConfirmar.text?.toString()

            val valActual = Validadores.contrasenaLogin(actualStr)
            val valNueva = Validadores.contrasenaNueva(
                nuevaStr,
                esEdicion = false,
                correo = SessionManager.correo,
                nombre = SessionManager.nombre
            )

            var hasError = false
            if (!valActual.esOk) {
                diagBinding.layoutPasswordActual.error = valActual.mensajeError()
                hasError = true
            }
            if (!valNueva.esOk) {
                diagBinding.layoutPasswordNueva.error = valNueva.mensajeError()
                hasError = true
            }
            if (nuevaStr != confirmarStr) {
                diagBinding.layoutPasswordConfirmar.error = context.getString(R.string.error_contrasenas_no_coinciden)
                hasError = true
            }
            if (actualStr.isNotEmpty() && nuevaStr == actualStr) {
                diagBinding.layoutPasswordNueva.error = context.getString(R.string.error_contrasena_igual_actual)
                hasError = true
            }

            if (!hasError) {
                d.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
                d.getButton(AlertDialog.BUTTON_POSITIVE).text = context.getString(R.string.guardando)
                model.cambiarContrasena(actualStr, valNueva.valorOrNull()!!)
            }
        }
    }

    val job = viewLifecycleOwner.lifecycleScope.launch {
        viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            model.contrasenaState.collect { estado ->
                if (estado.loading) {
                    d.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = false
                    d.getButton(AlertDialog.BUTTON_POSITIVE)?.text = context.getString(R.string.guardando)
                } else {
                    d.getButton(AlertDialog.BUTTON_POSITIVE)?.isEnabled = true
                    d.getButton(AlertDialog.BUTTON_POSITIVE)?.text = context.getString(R.string.guardar)
                }

                if (estado.error != null) {
                    val campos = estado.camposError
                    if (campos.containsKey("contrasena_actual") || campos.containsKey("password_actual")) {
                        diagBinding.layoutPasswordActual.error = campos["contrasena_actual"] ?: campos["password_actual"]
                    }
                    if (campos.containsKey("contrasena") || campos.containsKey("password")) {
                        diagBinding.layoutPasswordNueva.error = campos["contrasena"] ?: campos["password"]
                    }
                    if (campos.isEmpty()) {
                        diagBinding.layoutPasswordNueva.error = estado.error
                    }
                } else if (estado.data == true) {
                    Toast.makeText(context, context.getString(R.string.contrasena_actualizada), Toast.LENGTH_SHORT).show()
                    d.dismiss()
                    model.limpiarContrasenaState()
                }
            }
        }
    }

    d.setOnDismissListener {
        job.cancel()
        model.limpiarContrasenaState()
    }

    d.show()
}
