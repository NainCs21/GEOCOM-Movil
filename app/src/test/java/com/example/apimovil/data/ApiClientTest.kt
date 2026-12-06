package com.example.apimovil.data

import com.example.apimovil.data.models.Gasolinera
import com.example.apimovil.data.models.PaginaRespuesta
import com.google.gson.GsonBuilder
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiClientTest {

    private val gson = GsonBuilder()
        .registerTypeAdapter(Gasolinera::class.java, deserializadorGasolinera)
        .create()

    @Test
    fun deserializarGasolinera_cuandoEsPrimitiva_asignaNombre() {
        val json = JsonPrimitive("Gasolinera Central")
        val gasolinera = deserializadorGasolinera.deserialize(json, Gasolinera::class.java, null)
        assertEquals(0, gasolinera.id)
        assertEquals("Gasolinera Central", gasolinera.nombre)
        assertNull(gasolinera.direccion)
        assertEquals("", gasolinera.codigo_qr)
        assertTrue(gasolinera.activo)
    }

    @Test
    fun deserializarGasolinera_cuandoCamposSonNull_noLanzaExcepcion() {
        val obj = JsonObject().apply {
            add("id", JsonNull.INSTANCE)
            add("nombre", JsonNull.INSTANCE)
            add("direccion", JsonNull.INSTANCE)
            add("codigo_qr", JsonNull.INSTANCE)
            add("activo", JsonNull.INSTANCE)
        }
        val gasolinera = deserializadorGasolinera.deserialize(obj, Gasolinera::class.java, null)
        assertEquals(0, gasolinera.id)
        assertEquals("", gasolinera.nombre)
        assertNull(gasolinera.direccion)
        assertEquals("", gasolinera.codigo_qr)
        assertTrue(gasolinera.activo)
    }

    @Test
    fun deserializarGasolinera_cuandoJsonEsNull() {
        val gasolinera = deserializadorGasolinera.deserialize(JsonNull.INSTANCE, Gasolinera::class.java, null)
        assertEquals(0, gasolinera.id)
        assertEquals("", gasolinera.nombre)
        assertNull(gasolinera.direccion)
        assertEquals("", gasolinera.codigo_qr)
        assertTrue(gasolinera.activo)
    }

    @Test
    fun deserializarGasolinera_cuandoObjetoCompleto() {
        val jsonStr = """
            {
                "id": 10,
                "nombre": "Gasolinera San José",
                "direccion": "Calle 5 #10-20",
                "codigo_qr": "QR_SAN_JOSE_10",
                "activo": true
            }
        """.trimIndent()
        val gasolinera = gson.fromJson(jsonStr, Gasolinera::class.java)
        assertEquals(10, gasolinera.id)
        assertEquals("Gasolinera San José", gasolinera.nombre)
        assertEquals("Calle 5 #10-20", gasolinera.direccion)
        assertEquals("QR_SAN_JOSE_10", gasolinera.codigo_qr)
        assertTrue(gasolinera.activo)
        assertTrue(gasolinera.requiere_qr)
    }

    @Test
    fun deserializarGasolinera_cuandoRequiereQrEsFalseYCodigoQrEsNull() {
        val obj = JsonObject().apply {
            addProperty("id", 12)
            addProperty("nombre", "Gasolinera Foránea")
            add("direccion", JsonNull.INSTANCE)
            add("codigo_qr", JsonNull.INSTANCE)
            addProperty("activo", true)
            addProperty("requiere_qr", false)
        }
        val gasolinera = deserializadorGasolinera.deserialize(obj, Gasolinera::class.java, null)
        assertEquals(12, gasolinera.id)
        assertEquals("Gasolinera Foránea", gasolinera.nombre)
        assertEquals("", gasolinera.codigo_qr)
        assertTrue(gasolinera.activo)
        assertEquals(false, gasolinera.requiere_qr)
    }

    @Test
    fun cargarTodasLasPaginas_recorreHastaLaUltima() {
        val pedidas = mutableListOf<Int>()
        val parciales = mutableListOf<Int>()
        val resultado = runBlocking {
            cargarTodasLasPaginas<String>(alRecibirPagina = { parciales.add(it.size) }) { pagina ->
                pedidas.add(pagina)
                PaginaRespuesta(data = listOf("a$pagina", "b$pagina"), current_page = pagina, last_page = 3)
            }
        }
        assertEquals(listOf(1, 2, 3), pedidas)
        assertEquals(listOf(2, 4, 6), parciales)
        assertEquals(listOf("a1", "b1", "a2", "b2", "a3", "b3"), resultado)
    }

    @Test
    fun cargarTodasLasPaginas_sinLastPage_pideSoloUna() {
        val pedidas = mutableListOf<Int>()
        val resultado = runBlocking {
            cargarTodasLasPaginas<Int> { pagina ->
                pedidas.add(pagina)
                PaginaRespuesta(data = listOf(1, 2, 3))
            }
        }
        assertEquals(listOf(1), pedidas)
        assertEquals(listOf(1, 2, 3), resultado)
    }

    @Test
    fun cargarTodasLasPaginas_respetaElTope() {
        val pedidas = mutableListOf<Int>()
        runBlocking {
            cargarTodasLasPaginas<Int>(maxPaginas = 3) { pagina ->
                pedidas.add(pagina)
                PaginaRespuesta(data = listOf(pagina), current_page = pagina, last_page = 50)
            }
        }
        assertEquals(listOf(1, 2, 3), pedidas)
    }

    @Test
    fun relojServidor_ignoraDiferenciasChicas_yGuardaLasGrandes() {
        try {
            // El encabezado Date viene en segundos enteros: un segundo de diferencia no cuenta
            RelojServidor.registrar(fechaServidorMs = 10_000L, fechaLocalMs = 9_000L)
            assertEquals(0L, RelojServidor.desfaseMs)

            // Teléfono atrasado 3 minutos
            RelojServidor.registrar(fechaServidorMs = 200_000L, fechaLocalMs = 20_000L)
            assertEquals(180_000L, RelojServidor.desfaseMs)

            // Teléfono adelantado 2 minutos
            RelojServidor.registrar(fechaServidorMs = 0L, fechaLocalMs = 120_000L)
            assertEquals(-120_000L, RelojServidor.desfaseMs)
        } finally {
            RelojServidor.registrar(fechaServidorMs = 0L, fechaLocalMs = 0L)
        }
    }
}
