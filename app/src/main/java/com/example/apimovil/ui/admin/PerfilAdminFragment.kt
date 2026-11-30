package com.example.apimovil.ui.admin

import android.os.Bundle
import android.view.View
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.example.apimovil.R
import com.example.apimovil.data.SessionManager
import com.example.apimovil.data.notificaciones.NotificacionesForegroundService
import com.example.apimovil.data.notificaciones.cancelarSincronizacionNotificaciones
import com.example.apimovil.databinding.FragmentPerfilAdminBinding
import com.example.apimovil.ui.common.*
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

class PerfilAdminFragment : Fragment(R.layout.fragment_perfil_admin) {

    private val model: PerfilViewModel by viewModels()
    private var _binding: FragmentPerfilAdminBinding? = null
    private val binding get() = _binding!!

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentPerfilAdminBinding.bind(view)

        model.cargar()
        pintarDatos()

        binding.btnVolver.setOnClickListener { findNavController().navigateUp() }

        binding.cardAvatar.setOnClickListener {
            val coloresNombres = arrayOf(
                getString(R.string.color_violeta),
                getString(R.string.color_azul),
                getString(R.string.color_verde),
                getString(R.string.color_ambar),
                getString(R.string.color_rojo),
                getString(R.string.color_morado_oscuro)
            )
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.toca_avatar_cambiar_color)
                .setItems(coloresNombres) { _, which ->
                    SessionManager.avatarColor = which
                    pintarDatos()
                }
                .show()
        }

        binding.btnEditarDatos.setOnClickListener {
            mostrarDialogoEditarPerfil(model, esConductor = false) {
                pintarDatos()
            }
        }

        binding.rowCambiarContrasena.setOnClickListener {
            mostrarDialogoCambiarContrasena(model)
        }

        binding.btnCerrarSesion.setOnClickListener {
            binding.btnCerrarSesion.isEnabled = false
            viewLifecycleOwner.lifecycleScope.launch {
                SessionManager.cerrarSesionRemotaYLocal()
                val appContext = requireContext().applicationContext
                NotificacionesForegroundService.detener(appContext)
                cancelarSincronizacionNotificaciones(appContext)
                val navOptions = NavOptions.Builder()
                    .setPopUpTo(R.id.nav_graph, true)
                    .build()
                findNavController().navigate(R.id.loginFragment, null, navOptions)
            }
        }
    }

    private fun pintarDatos() {
        val b = _binding ?: return
        b.textRolBadge.text = if (SessionManager.esAdmin)
            getString(R.string.rol_administrador) else getString(R.string.rol_supervisor)
        val nombre = SessionManager.nombre ?: ""
        val correo = SessionManager.correo ?: ""
        b.textNombre.text = nombre
        b.textCorreo.text = correo
        b.textDatoNombre.text = nombre
        b.textDatoCorreo.text = correo

        b.textAvatarIniciales.text = iniciales(nombre)
        val colorRes = coloresAvatar.getOrNull(SessionManager.avatarColor) ?: R.color.marca
        b.cardAvatar.setCardBackgroundColor(ContextCompat.getColor(requireContext(), colorRes))
    }

    override fun onResume() {
        super.onResume()
        model.cargar()
        pintarDatos()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
