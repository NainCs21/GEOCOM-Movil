package com.example.apimovil.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.apimovil.data.ApiClient
import com.example.apimovil.data.SessionManager
import com.example.apimovil.data.models.LoginRequest
import com.example.apimovil.ui.common.UiState
import com.example.apimovil.ui.common.Validadores
import com.example.apimovil.ui.common.interpretarError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

// ViewModel para la pantalla de inicio de sesion
class LoginViewModel : ViewModel() {

    private val _state = MutableStateFlow(UiState<Boolean>())
    val state = _state.asStateFlow()

    fun consumirLogin() {
        _state.value = UiState()
    }

    // Realiza la autenticacion del usuario con la API
    fun login(correoInput: String?, contrasenaInput: String?) {
        if (_state.value.loading) return

        val resCorreo = Validadores.correo(correoInput)
        if (!resCorreo.esOk) {
            _state.value = UiState(error = resCorreo.mensajeError())
            return
        }

        val resContrasena = Validadores.contrasenaLogin(contrasenaInput)
        if (!resContrasena.esOk) {
            _state.value = UiState(error = resContrasena.mensajeError())
            return
        }

        val correoLimpio = resCorreo.valorOrNull()!!
        val contrasenaLimpia = resContrasena.valorOrNull()!!

        _state.value = UiState(loading = true)

        viewModelScope.launch {
            try {
                val respuesta = ApiClient.api.login(LoginRequest(correoLimpio, contrasenaLimpia))
                val rol = respuesta.usuario.rol?.trim()?.lowercase()
                if (rol != "admin" && rol != "contabilidad" && rol != "conductor") {
                    _state.value = UiState(error = "ROL_INVALIDO")
                    return@launch
                }

                SessionManager.guardarSesion(
                    token = respuesta.token,
                    usuarioId = respuesta.usuario.id,
                    nombre = respuesta.usuario.nombre,
                    correo = respuesta.usuario.correo,
                    rol = rol,
                )

                // El login no trae teléfono ni cargo: se piden a /yo para que el perfil no salga vacío
                try {
                    val usuario = ApiClient.api.yo()
                    SessionManager.actualizarUsuario(usuario.nombre, usuario.correo, rol, usuario.telefono, usuario.cargo)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // No impide entrar: el perfil vuelve a pedir /yo al abrirse
                }

                _state.value = UiState(data = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val interp = interpretarError(e)
                // 403 en el login: la API ya manda el motivo en español (cuenta desactivada o sin rol)
                val mensajeFinal = if (interp.codigo == 403 && interp.mensaje == "No tienes permiso para hacer esto.") {
                    "Tu cuenta está desactivada. Contacta al administrador."
                } else {
                    interp.mensaje
                }
                _state.value = UiState(error = mensajeFinal, camposError = interp.camposError, reintentarEnSeg = interp.reintentarEnSeg)
            }
        }
    }
}
