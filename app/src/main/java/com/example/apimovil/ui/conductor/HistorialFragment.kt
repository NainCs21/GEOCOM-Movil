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
import com.example.apimovil.data.models.Orden
import com.example.apimovil.data.models.Solicitud
import com.example.apimovil.databinding.FragmentHistorialBinding
import com.example.apimovil.ui.common.*
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

class HistorialFragment : Fragment(R.layout.fragment_historial) {

    private val model: ConductorViewModel by viewModels()
    private var _binding: FragmentHistorialBinding? = null
    private val binding get() = _binding!!
    private var ultimoError: String? = null
    // Filtro elegido. Se conserva mientras el fragmento siga en la pila.
    private var filtroActual: Int = R.id.btnTodas
    private var todasLasOrdenes: List<Orden> = emptyList()
    private var estadoOrdenes = UiState<List<Orden>>()
    private var estadoSolicitudes = UiState<List<Solicitud>>()

    private val adapterOrdenes = OrdenAdapter { orden ->
        val bundle = Bundle().apply { putInt("ordenId", orden.id) }
        findNavController().navegarSeguro(R.id.ordenDetalleFragment, bundle)
    }

    // Solicitudes del conductor: solo lectura, muestran si están pendientes, aprobadas o rechazadas
    private val adapterSolicitudes = SolicitudAdapter(
        mostrarAccionAsignar = false,
        mostrarEstado = true
    ) { }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentHistorialBinding.bind(view)
        binding.btnVolver.setOnClickListener { findNavController().navigateUp() }

        val bottomNav = binding.root.findViewById<BottomNavigationView>(R.id.incluirNavInferior)
            ?: binding.root.findViewById<BottomNavigationView>(R.id.bottomNavConductor)
        bottomNav?.configurarNavegacionConductor(findNavController(), R.id.historialFragment)

        binding.recyclerHistorial.layoutManager = LinearLayoutManager(requireContext())

        // El conductor nunca recibe órdenes vencidas (RF-17), así que ese botón muestra sus solicitudes
        binding.btnVencidas.text = getString(R.string.filtro_solicitudes)
        binding.toggleFiltro.isSelectionRequired = true
        binding.toggleFiltro.check(filtroActual)
        binding.btnTodas.setOnClickListener { cambiarFiltro(R.id.btnTodas) }
        binding.btnCompletadas.setOnClickListener { cambiarFiltro(R.id.btnCompletadas) }
        binding.btnVencidas.setOnClickListener { cambiarFiltro(R.id.btnVencidas) }
        binding.textError.setOnClickListener { recargar() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    model.ordenes.collect { estado ->
                        estadoOrdenes = estado
                        todasLasOrdenes = estado.data.orEmpty()
                        refrescar()
                    }
                }
                launch {
                    model.solicitudes.collect { estado ->
                        estadoSolicitudes = estado
                        refrescar()
                    }
                }
            }
        }

        recargar()
    }

    private fun cambiarFiltro(idFiltro: Int) {
        filtroActual = idFiltro
        refrescar()
    }

    private fun recargar() {
        model.cargarMisOrdenes()
        model.cargarMisSolicitudes()
    }

    private fun refrescar() {
        val b = _binding ?: return
        if (filtroActual == R.id.btnVencidas) {
            if (b.recyclerHistorial.adapter !== adapterSolicitudes) {
                b.recyclerHistorial.adapter = adapterSolicitudes
            }
            val lista = estadoSolicitudes.data.orEmpty()
            adapterSolicitudes.submitList(lista)
            mostrarEstadoLista(
                loading = estadoSolicitudes.loading,
                error = estadoSolicitudes.error,
                vacia = lista.isEmpty(),
                textoVacio = getString(R.string.sin_solicitudes_todavia)
            )
        } else {
            if (b.recyclerHistorial.adapter !== adapterOrdenes) {
                b.recyclerHistorial.adapter = adapterOrdenes
            }
            val filtradas = if (filtroActual == R.id.btnCompletadas) {
                todasLasOrdenes.filter { esCompletada(it.estado) }
            } else {
                todasLasOrdenes
            }
            adapterOrdenes.submitList(filtradas)
            mostrarEstadoLista(
                loading = estadoOrdenes.loading,
                error = estadoOrdenes.error,
                vacia = todasLasOrdenes.isEmpty(),
                textoVacio = getString(R.string.sin_ordenes_todavia)
            )
        }
    }

    private fun mostrarEstadoLista(loading: Boolean, error: String?, vacia: Boolean, textoVacio: String) {
        val b = _binding ?: return
        b.progress.isVisible = loading && vacia
        b.textError.isVisible = error != null
        b.textError.text = if (error != null) "$error\n\n${getString(R.string.reintentar)}" else null
        b.textVacio.text = textoVacio
        b.textVacio.isVisible = !loading && error == null && vacia
        if (error != null && vacia && error != ultimoError) {
            Snackbar.make(b.root, error, Snackbar.LENGTH_INDEFINITE)
                .setAction(R.string.reintentar) { recargar() }
                .show()
        }
        ultimoError = error
    }

    override fun onResume() {
        super.onResume()
        recargar()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
