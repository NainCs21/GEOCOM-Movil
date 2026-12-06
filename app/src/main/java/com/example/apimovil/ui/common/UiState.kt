package com.example.apimovil.ui.common

import com.example.apimovil.data.models.MensajeResponse
import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.stream.MalformedJsonException
import retrofit2.HttpException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

data class UiState<T>(
    val loading: Boolean = false,
    val data: T? = null,
    val error: String? = null,
    val camposError: Map<String, String> = emptyMap(),
    val reintentarEnSeg: Int? = null,
    val codigo: Int? = null
)

data class ErrorInterpretado(
    val codigo: Int?,
    val mensaje: String,
    val camposError: Map<String, String> = emptyMap(),
    val reintentarEnSeg: Int? = null
)

fun mensajeDeError(error: Exception): String {
    return interpretarError(error).mensaje
}

fun interpretarError(error: Exception): ErrorInterpretado {
    if (error is HttpException) {
        val code = error.code()
        var cuerpoStr: String? = null
        var parseado: MensajeResponse? = null

        try {
            cuerpoStr = error.response()?.errorBody()?.string()
            if (!cuerpoStr.isNullOrBlank()) {
                parseado = Gson().fromJson(cuerpoStr, MensajeResponse::class.java)
            }
        } catch (_: Exception) {}

        val serverMsg = parseado?.texto?.takeIf {
            it.isNotBlank() && it != "Ocurrió un error inesperado." && it != "Ocurrio un error inesperado."
        }

        when (code) {
            400 -> return ErrorInterpretado(code, serverMsg ?: "No se pudo procesar la solicitud. Revisa los datos e intenta de nuevo.")
            401 -> {
                // La API manda el motivo real: credenciales malas en el login, contraseña de
                // confirmación incorrecta o sesión expirada. Solo si no viene se usa el texto del login.
                val msg = if (serverMsg != null && contieneEspanol(serverMsg)) serverMsg else "Correo o contraseña incorrectos."
                return ErrorInterpretado(code, msg)
            }
            403 -> {
                val msg = if (serverMsg != null && contieneEspanol(serverMsg)) serverMsg else "No tienes permiso para hacer esto."
                return ErrorInterpretado(code, msg)
            }
            404 -> {
                val msg = if (serverMsg != null && contieneEspanol(serverMsg)) serverMsg else "No se encontró lo que buscabas."
                return ErrorInterpretado(code, msg)
            }
            405, 409 -> return ErrorInterpretado(code, "Esa acción ya no está disponible. Actualiza la pantalla e intenta de nuevo.")
            413 -> return ErrorInterpretado(code, "El archivo es demasiado grande. Toma la foto de nuevo.")
            415 -> return ErrorInterpretado(code, "Ese tipo de archivo no está permitido. Usa una foto JPG o PNG.")
            422 -> {
                val campos = mutableMapOf<String, String>()
                val rawErrors = parseado?.errors
                if (!rawErrors.isNullOrEmpty()) {
                    for ((campo, msgs) in rawErrors) {
                        val rawMsg = msgs.firstOrNull().orEmpty()
                        val msgTraducido = mapearErrorCampo(campo, rawMsg)
                        campos[campo] = msgTraducido
                    }
                }
                val primerError = campos.values.firstOrNull() ?: serverMsg ?: "Revisa los datos, algo no es válido."
                return ErrorInterpretado(code, primerError, campos)
            }
            429 -> {
                // El bloqueo del escaneo QR dura hasta 15 minutos y no trae Retry-After:
                // se respeta el mensaje del servidor y solo se cuenta si el tiempo es conocido.
                val retryHeader = error.response()?.headers()?.get("Retry-After")
                val retrySecs = retryHeader?.trim()?.toIntOrNull()?.takeIf { it > 0 }
                val msg = when {
                    serverMsg != null && contieneEspanol(serverMsg) && retrySecs == null -> serverMsg
                    retrySecs != null -> "Demasiados intentos. Intenta de nuevo en $retrySecs s"
                    else -> "Demasiados intentos. Espera un momento e intenta de nuevo."
                }
                return ErrorInterpretado(code, msg, reintentarEnSeg = retrySecs)
            }
            in 500..599 -> return ErrorInterpretado(code, "El servidor tuvo un problema. Intenta de nuevo en unos minutos.")
            else -> return ErrorInterpretado(code, serverMsg ?: "Ocurrió un error inesperado. Intenta de nuevo.")
        }
    }

    return when (error) {
        is UnknownHostException, is ConnectException -> ErrorInterpretado(null, "No hay conexión a internet. Revísala e intenta de nuevo.")
        is SocketTimeoutException -> ErrorInterpretado(null, "La conexión tardó demasiado. Revisa tu señal e intenta de nuevo.")
        is SSLException -> ErrorInterpretado(null, "No se pudo establecer una conexión segura. Revisa la fecha y hora del teléfono.")
        is JsonParseException, is MalformedJsonException -> ErrorInterpretado(null, "El servidor respondió algo inesperado. Intenta de nuevo.")
        is IOException -> ErrorInterpretado(null, "No se pudo conectar. Revisa tu conexión a internet e intenta de nuevo.")
        else -> ErrorInterpretado(null, "Ocurrió un error inesperado. Intenta de nuevo.")
    }
}

private fun contieneEspanol(texto: String): Boolean {
    val minus = texto.lowercase()
    return minus.contains("á") || minus.contains("é") || minus.contains("í") ||
            minus.contains("ó") || minus.contains("ú") || minus.contains("ñ") ||
            minus.contains(" de ") || minus.contains(" no ") || minus.contains(" la ") ||
            minus.contains(" el ") || minus.contains(" que ") || minus.contains(" es ") ||
            minus.contains("cuenta") || minus.contains("admin") || minus.contains("acceso") ||
            minus.contains("permiso") || minus.contains("contraseña") || minus.contains("correo")
}

private fun mapearErrorCampo(campo: String, rawMsg: String): String {
    val msgLower = rawMsg.lowercase()
    if (msgLower.contains("unique") || msgLower.contains("already been taken") || msgLower.contains("ya existe")) {
        when (campo) {
            "correo" -> return "Ya existe una cuenta con ese correo."
            "placa" -> return "Ya hay un vehículo con esa placa."
            "nombre" -> return "Ya existe un registro con ese nombre."
        }
    }
    if (rawMsg.isNotBlank() && contieneEspanol(rawMsg)) {
        return rawMsg
    }
    val segmento = campo.substringAfterLast('.').replace('_', ' ')
    return "El campo $segmento no es válido."
}
