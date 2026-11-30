package com.example.apimovil.ui.common

object PaletaGrafica {
    val colores = intArrayOf(
        0xFF6042A6.toInt(), 0xFFE8590C.toInt(), 0xFF0C8599.toInt(), 0xFFD6336C.toInt(),
        0xFF2F9E44.toInt(), 0xFF1C7ED6.toInt(), 0xFFC99700.toInt(), 0xFFA0522D.toInt(),
        0xFF495057.toInt(), 0xFFE03131.toInt(), 0xFF5C940D.toInt(), 0xFFAE3EC9.toInt(),
        0xFF099268.toInt(), 0xFFD9480F.toInt(), 0xFF3B5BDB.toInt(), 0xFFF08C00.toInt(),
        0xFFE64980.toInt(), 0xFF1098AD.toInt(), 0xFF82C91E.toInt(), 0xFF7048E8.toInt()
    )

    fun colorConductor(id: Int): Int {
        val idx = Math.floorMod(id, colores.size)
        return colores[idx]
    }

    fun asignar(ids: List<Int>): List<Int> {
        return ids.map { colorConductor(it) }
    }
}
