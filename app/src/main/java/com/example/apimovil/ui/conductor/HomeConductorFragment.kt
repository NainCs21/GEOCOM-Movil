package com.example.apimovil.ui.conductor

import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.apimovil.R
import com.example.apimovil.data.SessionManager
import com.example.apimovil.databinding.FragmentHomeConductorBinding
import com.example.apimovil.ui.common.OrdenAdapter
import com.example.apimovil.ui.common.configurarNavegacionConductor
import com.example.apimovil.ui.common.navegarSeguro
import com.google.android.material.bottomnavigation.BottomNavigationView
import kotlinx.coroutines.launch
import java.util.Calendar

class HomeConductorFragment : Fragment(R.layout.fragment_home_conductor) {

    private val model: ConductorViewModel by viewModels()
    private var _binding: FragmentHomeConductorBinding? = null
    private val binding get() = _binding!!
    private val adapter = OrdenAdapter { orden ->
        val bundle = Bundle().apply { putInt("ordenId", orden.id) }
        findNavController().navegarSeguro(R.id.ordenDetalleFragment, bundle)
    }

    private fun actualizarSaludo() {
        val nombre = SessionManager.nombre?.substringBefore(' ') ?: ""
        val hora = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val saludo = when (hora) {
            in 0..11 -> getString(R.string.buen_dia_usuario, nombre)
            in 12..17 -> getString(R.string.buenas_tardes_usuario, nombre)
            else -> getString(R.string.buenas_noches_usuario, nombre)
        }
        if (_binding != null) {
            binding.textSaludo.text = saludo
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentHomeConductorBinding.bind(view)
        actualizarSaludo()

        val bottomNav = binding.root.findViewById<BottomNavigationView>(R.id.incluirNavInferior)
            ?: binding.root.findViewById<BottomNavigationView>(R.id.bottomNavConductor)
        bottomNav?.configurarNavegacionConductor(findNavController(), R.id.homeConductorFragment)

        binding.recyclerOrdenes.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerOrdenes.adapter = adapter

        binding.btnNuevaSolicitud.setOnClickListener {
            findNavController().navegarSeguro(R.id.nuevaSolicitudFragment)
        }
        binding.swipeRefresh.setOnRefreshListener {
            model.cargarMisOrdenes()
            model.cargarMisSolicitudes()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    model.ordenes.collect { estado ->
                        binding.swipeRefresh.isRefreshing = estado.loading
                        val ordenesActivas = estado.data.orEmpty().filter {
                            it.estado == "pendiente" || it.estado == "abierta" || it.estado == "abierta_tarde"
                        }

                        binding.cardEstadoVacio.isVisible = !estado.loading && estado.error == null && ordenesActivas.isEmpty()
                        binding.textError.isVisible = estado.error != null
                        binding.textError.text = estado.error
                        adapter.submitList(ordenesActivas)
                    }
                }

                launch {
                    model.solicitudes.collect { estado ->
                        val solicitudes = estado.data
                        if (solicitudes != null) {
                            val pendientes = solicitudes.count { it.estado.equals("pendiente", ignoreCase = true) }
                            binding.textContadorSolicitudes.text = pendientes.toString()
                            binding.textDetalleSolicitudes.text = resources.getQuantityString(
                                R.plurals.solicitudes_pendientes_contador,
                                pendientes,
                                pendientes
                            )
                            binding.cardSolicitudesPendientes.isVisible = true
                        } else if (estado.error != null) {
                            binding.cardSolicitudesPendientes.isVisible = false
                        }
                    }
                }
            }
        }

    }

    override fun onResume() {
        super.onResume()
        actualizarSaludo()
        model.cargarMisOrdenes()
        model.cargarMisSolicitudes()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
