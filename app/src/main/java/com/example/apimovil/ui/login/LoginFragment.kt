package com.example.apimovil.ui.login

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.example.apimovil.MainActivity
import com.example.apimovil.R
import com.example.apimovil.data.SessionManager
import com.example.apimovil.data.SesionEventos
import com.example.apimovil.data.notificaciones.NotificacionesForegroundService
import com.example.apimovil.data.notificaciones.programarSincronizacionNotificaciones
import com.example.apimovil.databinding.FragmentLoginBinding
import com.example.apimovil.ui.common.FiltrosEntrada
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class LoginFragment : Fragment(R.layout.fragment_login) {

    private val model: LoginViewModel by viewModels()
    private var _binding: FragmentLoginBinding? = null
    private val binding get() = _binding!!
    private var countdownJob: Job? = null

    private var colorBarraPrevio = 0
    private var iconosOscurosPrevio = true

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        activity?.window?.let { w ->
            colorBarraPrevio = w.statusBarColor
            val ctrl = WindowInsetsControllerCompat(w, w.decorView)
            iconosOscurosPrevio = ctrl.isAppearanceLightStatusBars
            WindowCompat.setDecorFitsSystemWindows(w, false)
            w.statusBarColor = Color.TRANSPARENT
            ctrl.isAppearanceLightStatusBars = false
        }

        _binding = FragmentLoginBinding.bind(view)

        ViewCompat.setOnApplyWindowInsetsListener(binding.loginRaiz) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.ime())
            v.updatePadding(bottom = b.bottom)
            insets
        }

        binding.inputCorreo.filters = FiltrosEntrada.limiteYLargo(254)
        binding.inputContrasena.filters = FiltrosEntrada.limiteYLargo(128)

        val mensajeSalida = SessionManager.obtenerYLimpiarMensajeSalida()
        if (!mensajeSalida.isNullOrBlank()) {
            Snackbar.make(binding.root, mensajeSalida, Snackbar.LENGTH_LONG).show()
        }
        SesionEventos.reiniciarGuardia()

        val ejecutarLogin = {
            ocultarTeclado()
            val correo = binding.inputCorreo.text?.toString()
            val contrasena = binding.inputContrasena.text?.toString()
            model.login(correo, contrasena)
        }

        binding.btnIngresar.setOnClickListener {
            ejecutarLogin()
        }

        binding.inputContrasena.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                ejecutarLogin()
                true
            } else {
                false
            }
        }

        binding.textOlvido.setOnClickListener {
            Snackbar.make(binding.root, R.string.login_contacta_admin, Snackbar.LENGTH_LONG).show()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.state.collect { estado ->
                    binding.progress.isVisible = estado.loading
                    actualizarBoton(!estado.loading && estado.reintentarEnSeg == null)
                    binding.textError.isVisible = estado.error != null
                    binding.textError.text = if (estado.error == "ROL_INVALIDO") getString(R.string.error_rol_invalido) else estado.error

                    if (estado.reintentarEnSeg != null) {
                        val segundosTotales = estado.reintentarEnSeg
                        actualizarBoton(false)
                        countdownJob?.cancel()
                        countdownJob = viewLifecycleOwner.lifecycleScope.launch {
                            var restante = segundosTotales
                            while (restante > 0) {
                                binding.textError.isVisible = true
                                binding.textError.text = getString(R.string.login_espera_intentos, restante)
                                delay(1000L)
                                restante--
                            }
                            binding.textError.isVisible = false
                            actualizarBoton(true)
                            model.consumirLogin()
                        }
                    }

                    if (estado.data == true) {
                        model.consumirLogin()
                        val appContext = requireContext().applicationContext
                        if (SessionManager.recibeNotificaciones) {
                            NotificacionesForegroundService.iniciar(appContext)
                        }
                        programarSincronizacionNotificaciones(appContext)
                        (requireActivity() as? MainActivity)?.solicitarPermisoNotificaciones()
                        irAHome()
                    }
                }
            }
        }
    }

    private fun actualizarBoton(habilitado: Boolean) {
        binding.btnIngresar.isEnabled = habilitado
        binding.btnIngresar.alpha = if (habilitado) 1f else 0.5f
    }

    private fun ocultarTeclado() {
        try {
            val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(binding.root.windowToken, 0)
        } catch (_: Exception) {}
    }

    private fun irAHome() {
        val rol = SessionManager.rol?.trim()?.lowercase()
        val destino = when (rol) {
            "conductor" -> R.id.homeConductorFragment
            "admin", "contabilidad" -> R.id.homeAdminFragment
            else -> return
        }
        // Se saca el login de la pila: con la sesión abierta, Atrás desde el inicio sale de la app
        val opciones = NavOptions.Builder()
            .setPopUpTo(R.id.loginFragment, true)
            .build()
        findNavController().navigate(destino, null, opciones)
    }

    override fun onDestroyView() {
        activity?.window?.let { w ->
            w.statusBarColor = colorBarraPrevio
            WindowInsetsControllerCompat(w, w.decorView).isAppearanceLightStatusBars = iconosOscurosPrevio
            WindowCompat.setDecorFitsSystemWindows(w, true)
        }
        countdownJob?.cancel()
        _binding = null
        super.onDestroyView()
    }
}
