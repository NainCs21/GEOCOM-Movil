package com.example.apimovil.ui.common

import android.view.View
import androidx.core.view.isVisible

/** Muestra u oculta juntos un campo y su etiqueta (o cualquier grupo de vistas). */
fun mostrarCampo(visible: Boolean, vararg vistas: View) {
    vistas.forEach { it.isVisible = visible }
}
