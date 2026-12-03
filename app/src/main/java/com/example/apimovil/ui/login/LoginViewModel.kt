package com.example.apimovil.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.apimovil.data.ApiClient
import com.example.apimovil.data.SessionManager
import com.example.apimovil.data.models.LoginRequest
import com.example.apimovil.data.models.MensajeResponse
import com.example.apimovil.ui.common.UiState
import com.example.apimovil.ui.common.Validadores
import com.example.apimovil.ui.common.interpretarError
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import retrofit2.HttpException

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
                    _state.value = UiState(error = "Tu cuenta no tiene un rol válido. Contacta al administrador.")
                    return@launch
                }

                SessionManager.guardarSesion(
                    token = respuesta.token,
                    usuarioId = respuesta.usuario.id,
                    nombre = respuesta.usuario.nombre,
                    correo = respuesta.usuario.correo,
                    rol = rol,
                )
                _state.value = UiState(data = true)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val interp = interpretarError(e)
                val mensajeFinal = when (interp.codigo) {
                    403 -> {
                        val serverMsg = try {
                            val cuerpoStr = (e as? HttpException)?.response()?.errorBody()?.string()
                            if (!cuerpoStr.isNullOrBlank()) {
                                Gson().fromJson(cuerpoStr, MensajeResponse::class.java)?.texto
                            } else null
                        } catch (_: Exception) { null }

                        if (!serverMsg.isNullOrBlank() && contieneEspanol(serverMsg)) {
                            serverMsg
                        } else {
                            "Tu cuenta está desactivada. Contacta al administrador."
                        }
                    }
                    else -> interp.mensaje
                }
                _state.value = UiState(error = mensajeFinal, camposError = interp.camposError, reintentarEnSeg = interp.reintentarEnSeg)
            }
        }
    }

    private fun contieneEspanol(texto: String): Boolean {
        val minus = texto.lowercase()
        return minus.contains("á") || minus.contains("é") || minus.contains("í") ||
                minus.contains("ó") || minus.contains("ú") || minus.contains("ñ") ||
                minus.contains(" de ") || minus.contains(" no ") || minus.contains(" la ") ||
                minus.contains(" el ") || minus.contains(" que ") || minus.contains(" es ") ||
                minus.contains("cuenta") || minus.contains("admin") || minus.contains("acceso") ||
                minus.contains("permiso") || minus.contains("contraseña") || minus.contains("correo") ||
                minus.contains("desactivada")
    }
}
