package com.example.apimovil.ui.common

import com.example.apimovil.ui.admin.opcionesFiltro
import android.text.Spanned
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ValidadoresTest {

    @Test
    fun correo_valido() {
        val res = Validadores.correo(" usuario@empresa.com ")
        assertTrue(res.esOk)
        assertEquals("usuario@empresa.com", res.valorOrNull())
    }

    @Test
    fun correo_valido_con_dominio_de_varios_segmentos() {
        val res = Validadores.correo("usuario@ingelcom.hn.systems")
        assertTrue(res.esOk)
        assertEquals("usuario@ingelcom.hn.systems", res.valorOrNull())
    }

    @Test
    fun correo_rechaza_dominio_sin_usuario() {
        val res = Validadores.correo("@ingelcom.hn.systems")
        assertFalse(res.esOk)
        assertEquals("Escribe un correo válido, por ejemplo nombre@empresa.com.", res.mensajeError())
    }

    @Test
    fun correo_vacio() {
        val res = Validadores.correo("")
        assertFalse(res.esOk)
        assertEquals("Escribe tu correo.", res.mensajeError())
    }

    @Test
    fun correo_sin_arroba() {
        val res = Validadores.correo("usuarioempresa.com")
        assertFalse(res.esOk)
        assertEquals("Escribe un correo válido, por ejemplo nombre@empresa.com.", res.mensajeError())
    }

    @Test
    fun correo_con_espacios() {
        val res = Validadores.correo("usuario @empresa.com")
        assertFalse(res.esOk)
        assertEquals("El correo no puede tener espacios.", res.mensajeError())
    }

    @Test
    fun correo_con_doble_punto() {
        val res = Validadores.correo("usuario..nombre@empresa.com")
        assertFalse(res.esOk)
        assertEquals("Escribe un correo válido, por ejemplo nombre@empresa.com.", res.mensajeError())
    }

    @Test
    fun correo_excede_254_caracteres() {
        val largo = "a".repeat(250) + "@empresa.com"
        val res = Validadores.correo(largo)
        assertFalse(res.esOk)
        assertEquals("El correo no puede pasar de 254 caracteres.", res.mensajeError())
    }

    @Test
    fun correo_rechaza_punto_inicial_o_final_en_local() {
        val res1 = Validadores.correo(".usuario@empresa.com")
        assertFalse(res1.esOk)
        assertEquals("Escribe un correo válido, por ejemplo nombre@empresa.com.", res1.mensajeError())
        val res2 = Validadores.correo("usuario.@empresa.com")
        assertFalse(res2.esOk)
        assertEquals("Escribe un correo válido, por ejemplo nombre@empresa.com.", res2.mensajeError())
    }

    @Test
    fun correo_rechaza_local_mas_de_64_caracteres() {
        val localLargo = "a".repeat(65) + "@empresa.com"
        val res = Validadores.correo(localLargo)
        assertFalse(res.esOk)
        assertEquals("Escribe un correo válido, por ejemplo nombre@empresa.com.", res.mensajeError())
    }

    @Test
    fun correo_rechaza_dominio_con_guion_inicial_o_final_en_etiquetas() {
        val res1 = Validadores.correo("a@-b.com")
        assertFalse(res1.esOk)
        assertEquals("Escribe un correo válido, por ejemplo nombre@empresa.com.", res1.mensajeError())
        val res2 = Validadores.correo("a@b-.com")
        assertFalse(res2.esOk)
        assertEquals("Escribe un correo válido, por ejemplo nombre@empresa.com.", res2.mensajeError())
    }

    @Test
    fun correo_rechaza_dominio_sin_punto() {
        val res = Validadores.correo("a@b")
        assertFalse(res.esOk)
        assertEquals("Escribe un correo válido, por ejemplo nombre@empresa.com.", res.mensajeError())
    }

    @Test
    fun contrasenaLogin_valida() {
        val res = Validadores.contrasenaLogin("  Secret123!  ")
        assertTrue(res.esOk)
        assertEquals("  Secret123!  ", res.valorOrNull())
    }

    @Test
    fun contrasenaLogin_vacia() {
        val res = Validadores.contrasenaLogin("")
        assertFalse(res.esOk)
        assertEquals("Escribe tu contraseña.", res.mensajeError())
    }

    @Test
    fun contrasenaNueva_edicion_vacia_es_ok() {
        val res = Validadores.contrasenaNueva("", esEdicion = true)
        assertTrue(res.esOk)
        assertNull(res.valorOrNull())
    }

    @Test
    fun contrasenaNueva_corta() {
        val res = Validadores.contrasenaNueva("12345")
        assertFalse(res.esOk)
        assertEquals("La contraseña debe tener entre 8 y 128 caracteres.", res.mensajeError())
    }

    @Test
    fun contrasenaNueva_espacio_al_inicio() {
        val res = Validadores.contrasenaNueva(" 12345678")
        assertFalse(res.esOk)
        assertEquals("La contraseña no puede empezar ni terminar con espacios.", res.mensajeError())
    }

    @Test
    fun contrasenaNueva_requiere_letras_y_numeros() {
        val resSoloLetras = Validadores.contrasenaNueva("abcdefgh")
        assertFalse(resSoloLetras.esOk)
        assertEquals("Usa letras y números en la contraseña.", resSoloLetras.mensajeError())
    }

    @Test
    fun contrasenaNueva_rechaza_comunes() {
        val res1 = Validadores.contrasenaNueva("qwerty123")
        assertFalse(res1.esOk)
        assertEquals("Esa contraseña es muy común. Elige otra.", res1.mensajeError())

        val res2 = Validadores.contrasenaNueva("password1")
        assertFalse(res2.esOk)
        assertEquals("Esa contraseña es muy común. Elige otra.", res2.mensajeError())
    }

    @Test
    fun contrasenaNueva_rechaza_correo() {
        val resCorreo = Validadores.contrasenaNueva("juan1234@empresa.com", correo = "juan1234@empresa.com")
        assertFalse(resCorreo.esOk)
        assertEquals("La contraseña no puede ser tu correo.", resCorreo.mensajeError())

        val resUsuario = Validadores.contrasenaNueva("juan1234", correo = "juan1234@empresa.com")
        assertFalse(resUsuario.esOk)
        assertEquals("La contraseña no puede ser tu correo.", resUsuario.mensajeError())
    }

    @Test
    fun contrasenaNueva_rechaza_nombre() {
        val resNombre = Validadores.contrasenaNueva("juanperez1", nombre = "Juan Perez 1")
        assertFalse(resNombre.esOk)
        assertEquals("La contraseña no puede ser tu nombre.", resNombre.mensajeError())
    }

    @Test
    fun contrasenaNueva_valida() {
        val res = Validadores.contrasenaNueva("ClaveUnica123")
        assertTrue(res.esOk)
        assertEquals("ClaveUnica123", res.valorOrNull())
    }

    @Test
    fun nombrePersona_valido() {
        val res = Validadores.nombrePersona("María José O'Brien-Pérez")
        assertTrue(res.esOk)
        assertEquals("María José O'Brien-Pérez", res.valorOrNull())
    }

    @Test
    fun nombrePersona_con_digitos_es_invalido() {
        val res1 = Validadores.nombrePersona("Juan3")
        assertFalse(res1.esOk)
        val res2 = Validadores.nombrePersona("R2D2")
        assertFalse(res2.esOk)
    }

    @Test
    fun nombrePersona_exige_al_menos_2_letras() {
        val res = Validadores.nombrePersona("A.")
        assertFalse(res.esOk)
        assertEquals("El nombre debe tener letras y no signos repetidos.", res.mensajeError())
    }

    @Test
    fun nombrePersona_rechaza_signos_repetidos() {
        val res1 = Validadores.nombrePersona("Ana..Maria")
        assertFalse(res1.esOk)
        assertEquals("El nombre debe tener letras y no signos repetidos.", res1.mensajeError())

        val res2 = Validadores.nombrePersona("Juan--Carlos")
        assertFalse(res2.esOk)
        assertEquals("El nombre debe tener letras y no signos repetidos.", res2.mensajeError())

        val res3 = Validadores.nombrePersona("O''Brien")
        assertFalse(res3.esOk)
        assertEquals("El nombre debe tener letras y no signos repetidos.", res3.mensajeError())
    }

    @Test
    fun cargo_valido_etiqueta_y_api() {
        val resEtiqueta = Validadores.cargo("Técnico")
        assertTrue(resEtiqueta.esOk)
        assertEquals("tecnico", resEtiqueta.valorOrNull())

        val resApi = Validadores.cargo("tecnico_jefe_cuadrilla")
        assertTrue(resApi.esOk)
        assertEquals("tecnico_jefe_cuadrilla", resApi.valorOrNull())
    }

    @Test
    fun cargo_invalido_devuelve_error() {
        val res = Validadores.cargo("Otro Cargo Desconocido")
        assertFalse(res.esOk)
        assertEquals("Selecciona un cargo de la lista.", res.mensajeError())
    }

    @Test
    fun telefono_honduras_valido() {
        val res = Validadores.telefono("+504 9999-9999")
        assertTrue(res.esOk)
        assertEquals("99999999", res.valorOrNull())
    }

    @Test
    fun telefono_honduras_invalido() {
        val res = Validadores.telefono("12345")
        assertFalse(res.esOk)
        assertEquals("Escribe un teléfono de 8 dígitos, por ejemplo 9999-9999.", res.mensajeError())
    }

    @Test
    fun placa_valida() {
        val res = Validadores.placa("h aa-1234")
        assertTrue(res.esOk)
        assertEquals("H AA-1234", res.valorOrNull())
    }

    @Test
    fun placa_invalida() {
        val res = Validadores.placa("AB@123")
        assertFalse(res.esOk)
        assertEquals("La placa solo puede tener letras, números, espacio y guion.", res.mensajeError())
    }

    @Test
    fun anio_valido_e_invalido() {
        assertTrue(Validadores.anio("2024").esOk)
        assertFalse(Validadores.anio("1979").esOk)
        assertFalse(Validadores.anio("2050").esOk)
    }

    @Test
    fun rendimiento_valido_e_invalido() {
        assertTrue(Validadores.rendimiento("8,5").esOk)
        assertEquals(8.5, Validadores.rendimiento("8.5").valorOrNull()!!, 0.001)
        assertFalse(Validadores.rendimiento("8.555").esOk)
        assertFalse(Validadores.rendimiento("120").esOk)
    }

    @Test
    fun monto_rechaza_basura_y_cientifica() {
        assertFalse(Validadores.monto("1e5").esOk)
        assertFalse(Validadores.monto("NaN").esOk)
        assertFalse(Validadores.monto("Infinity").esOk)
        assertFalse(Validadores.monto("5d").esOk)
        assertFalse(Validadores.monto("-5").esOk)
        assertFalse(Validadores.monto("0").esOk)
        assertFalse(Validadores.monto("20000.01").esOk)
        assertTrue(Validadores.monto("500,50").esOk)
        assertEquals(500.5, Validadores.monto("500.50").valorOrNull()!!, 0.001)
    }

    @Test
    fun monto_limites_linea() {
        assertTrue(Validadores.monto("20000.00").esOk)
        val resInvalido = Validadores.monto("20000.01")
        assertFalse(resInvalido.esOk)
        assertEquals("El monto no puede pasar de L 20,000.00.", resInvalido.mensajeError())

        val resExceso = Validadores.monto("99999999.99")
        assertFalse(resExceso.esOk)
    }

    @Test
    fun textoLibre_rechaza_ataques_sql_xss_y_path_traversal() {
        val ataques = listOf(
            "' OR '1'='1",
            "; DROP TABLE users;--",
            "admin'--",
            "1; SELECT * FROM users",
            "UNION SELECT null,null--",
            "\" OR \"\"=\"",
            "<script>alert(1)</script>",
            "<img src=x onerror=alert(1)>",
            "javascript:alert(1)",
            "../../etc/passwd",
            "texto con \u0000 nulo",
            "texto con \u202E unicode invertido \u200B",
            "   ",
            "!!!"
        )

        for (ataque in ataques) {
            val res = Validadores.textoLibre(ataque, "actividad", 5, 1000)
            assertFalse("Debe rechazar: $ataque", res.esOk)
        }
    }

    @Test
    fun textoLibre_acepta_texto_legitimo_con_apostrofe_y_coma() {
        val textoLegitimo = "Reparación del motor, llantas y frenos de la O'Brien"
        val res = Validadores.textoLibre(textoLegitimo, "actividad", 5, 1000)
        assertTrue(res.esOk)
        assertEquals(textoLegitimo, res.valorOrNull())
    }

    @Test
    fun textoLibre_mensajes_de_conteo_largo() {
        val resMin = Validadores.textoLibre("abc", "la actividad", 5, 1000)
        assertFalse(resMin.esOk)
        assertEquals("Escribe al menos 5 caracteres (llevas 3).", resMin.mensajeError())

        val largo = "a".repeat(15) + " 1"
        val resMax = Validadores.textoLibre(largo, "la actividad", 5, 10)
        assertFalse(resMax.esOk)
        assertEquals("La actividad no puede pasar de 10 caracteres (llevas 17).", resMax.mensajeError())
    }

    @Test
    fun filtrosEntrada_decimal_comportamiento() {
        val filtros = FiltrosEntrada.decimal(maxEnteros = 5, maxDecimales = 2)
        val filtro = filtros[0]

        fun mockSpanned(text: String): Spanned {
            return object : Spanned, CharSequence by text {
                override fun <T> getSpans(start: Int, end: Int, type: Class<T>?): Array<T> {
                    @Suppress("UNCHECKED_CAST")
                    return java.lang.reflect.Array.newInstance(type ?: Any::class.java, 0) as Array<T>
                }
                override fun getSpanStart(tag: Any?): Int = -1
                override fun getSpanEnd(tag: Any?): Int = -1
                override fun getSpanFlags(tag: Any?): Int = 0
                override fun nextSpanTransition(start: Int, limit: Int, type: Class<*>?): Int = limit
            }
        }

        // Teclear digito valido
        assertNull(filtro.filter("1", 0, 1, mockSpanned(""), 0, 0))

        // Rechaza empezar con punto o coma
        assertEquals("", filtro.filter(".", 0, 1, mockSpanned(""), 0, 0))
        assertEquals("", filtro.filter(",", 0, 1, mockSpanned(""), 0, 0))

        // Permite punto o coma despues de digitos
        assertNull(filtro.filter(".", 0, 1, mockSpanned("12"), 2, 2))
        assertNull(filtro.filter(",", 0, 1, mockSpanned("12"), 2, 2))

        // Rechaza segundo separador
        assertEquals("", filtro.filter(".", 0, 1, mockSpanned("12.3"), 4, 4))
        assertEquals("", filtro.filter(",", 0, 1, mockSpanned("12.3"), 4, 4))

        // Excede maxDecimales (2)
        assertEquals("", filtro.filter("5", 0, 1, mockSpanned("12.34"), 5, 5))

        // Excede maxEnteros (5) sin separador
        assertEquals("", filtro.filter("6", 0, 1, mockSpanned("12345"), 5, 5))

        // Pegado invalido con texto y varios puntos
        assertEquals("", filtro.filter("12.3.4", 0, 6, mockSpanned(""), 0, 0))
    }

    @Test
    fun esUrlDeApi_validaciones_estrictas() {
        val base = "https://geocom-production.up.railway.app/api/"
        assertTrue(esUrlDeApi("https://geocom-production.up.railway.app/api/foto.jpg", base))
        assertFalse("http no permitido", esUrlDeApi("http://geocom-production.up.railway.app/api/foto.jpg", base))
        assertFalse("subdominio falso", esUrlDeApi("https://geocom-production.up.railway.app.evil.com/foto.jpg", base))
        assertFalse("query string engañoso", esUrlDeApi("https://evil.com/?geocom-production.up.railway.app", base))
        assertFalse("userinfo engañoso", esUrlDeApi("https://geocom-production.up.railway.app@evil.com/foto.jpg", base))
        assertFalse("puerto distinto", esUrlDeApi("https://geocom-production.up.railway.app:8443/foto.jpg", base))
        assertFalse("vacio", esUrlDeApi("", base))
    }

    @Test
    fun nombreArchivoSeguro_sanitizacion() {
        assertEquals("etc_passwd", nombreArchivoSeguro("../../etc/passwd"))
        assertEquals("ORD-2026_001", nombreArchivoSeguro("ORD-2026/001"))
        assertEquals("a_b_.pdf", nombreArchivoSeguro("a b?.pdf"))
        assertEquals("archivo", nombreArchivoSeguro("....."))
        assertEquals("archivo", nombreArchivoSeguro(""))
        assertEquals("a".repeat(60), nombreArchivoSeguro("a".repeat(500)))
    }

    @Test
    fun idValido_y_tipos() {
        assertTrue(Validadores.idValido(1))
        assertFalse(Validadores.idValido(0))
        assertFalse(Validadores.idValido(-1))
        assertFalse(Validadores.idValido(null))

        assertTrue(Validadores.tipoEvidenciaValido("bomba"))
        assertFalse(Validadores.tipoEvidenciaValido("desconocido"))

        assertTrue(Validadores.tipoDestinoValido("vehiculo"))
        assertFalse(Validadores.tipoDestinoValido("invalido"))
    }

    @Test
    fun codigoQrEscaneado_validaciones() {
        assertTrue(Validadores.codigoQrEscaneado("GC-ABC123").esOk)
        assertFalse(Validadores.codigoQrEscaneado("https://example.com").esOk)
        assertFalse(Validadores.codigoQrEscaneado("GC ABC").esOk)
        assertFalse(Validadores.codigoQrEscaneado("").esOk)
        assertFalse(Validadores.codigoQrEscaneado("A".repeat(101)).esOk)
        assertFalse(Validadores.codigoQrEscaneado("GC-123\n").esOk)
    }

    @Test
    fun formatearValor_casos() {
        assertEquals("L. 20,287.69", formatearValor(20287.69, 2, "L. "))
        assertEquals("1,234,567.50", formatearValor(1234567.5, 2, ""))
        assertEquals("0.00", formatearValor(0.0, 2, ""))
        assertEquals("999", formatearValor(999.0, 0, ""))
        assertEquals("1.5k", formatearValor(1500.0, 0, ""))
        assertEquals("12.5k", formatearValor(12500.0, 0, ""))
        assertEquals("100.00", formatearValor(100.0, 2, ""))
    }

    @Test
    fun opcionesFiltro_casos() {
        val catalogo = listOf(
            2 to "Carlos Pineda",
            1 to "Ana Morales",
            3 to "Beatriz Soto"
        )
        val delReporte = listOf(2 to "Carlos Pineda")

        val resultado = opcionesFiltro(catalogo, delReporte)
        assertEquals(3, resultado.size)
        assertEquals("Ana Morales", resultado[0].second)
        assertEquals("Beatriz Soto", resultado[1].second)
        assertEquals("Carlos Pineda", resultado[2].second)

        val resVacio = opcionesFiltro(emptyList(), listOf(2 to "Gasolinera Uno", 1 to "Gasolinera Texaco"))
        assertEquals(2, resVacio.size)
        assertEquals("Gasolinera Texaco", resVacio[0].second)

        assertTrue(opcionesFiltro(emptyList(), emptyList()).isEmpty())
    }
}
