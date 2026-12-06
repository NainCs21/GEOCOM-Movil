package com.example.apimovil.ui.conductor

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.example.apimovil.R
import com.example.apimovil.databinding.FragmentEscanearQrBinding
import com.example.apimovil.ui.common.navegarSeguro
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.zxing.ResultPoint
import com.journeyapps.barcodescanner.BarcodeCallback
import com.journeyapps.barcodescanner.BarcodeResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class EscanearQrFragment : Fragment(R.layout.fragment_escanear_qr) {

    private val model: ConductorViewModel by viewModels()
    private var _binding: FragmentEscanearQrBinding? = null
    private val binding get() = _binding!!

    private var ultimoCodigoLeido: String? = null
    private var ultimoInstante: Long = 0L

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            binding.contenedorMensaje.isVisible = false
            iniciarCamara()
        } else {
            binding.textMensaje.text = getString(R.string.error_sin_permiso_camara)
            binding.contenedorMensaje.isVisible = true
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.permiso_camara_titulo))
                .setMessage(getString(R.string.permiso_camara_mensaje_qr))
                .setPositiveButton(getString(R.string.notif_abrir_ajustes)) { _, _ ->
                    try {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.parse("package:${requireContext().packageName}")
                        }
                        startActivity(intent)
                    } catch (_: Exception) {}
                }
                .setNegativeButton(getString(R.string.notif_permiso_ahora_no), null)
                .show()
        }
    }

    private val callback = object : BarcodeCallback {
        override fun barcodeResult(result: BarcodeResult?) {
            val text = result?.text
            if (!text.isNullOrBlank()) {
                val ahora = System.currentTimeMillis()
                if (text == ultimoCodigoLeido && (ahora - ultimoInstante) < 3000L) {
                    return
                }
                ultimoCodigoLeido = text
                ultimoInstante = ahora
                binding.barcodeScanner.pause()
                model.escanear(text)
            }
        }

        override fun possibleResultPoints(resultPoints: MutableList<ResultPoint>?) {}
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentEscanearQrBinding.bind(view)
        binding.btnVolver.setOnClickListener { findNavController().navigateUp() }
        model.limpiarEscaneo()

        verificarPermisoYIniciar()

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.ordenEscaneada.collect { estado ->
                    binding.progress.isVisible = estado.loading
                    if (estado.loading) {
                        binding.contenedorMensaje.isVisible = false
                    }

                    if (estado.error != null) {
                        binding.textMensaje.text = estado.error
                        binding.contenedorMensaje.isVisible = true
                        viewLifecycleOwner.lifecycleScope.launch {
                            delay(2500)
                            binding.barcodeScanner.resume()
                        }
                    }

                    val orden = estado.data
                    if (orden != null) {
                        model.limpiarEscaneo()
                        val bundle = Bundle().apply { putInt("ordenId", orden.id) }
                        // Se saca de la pila el escáner y el detalle pendiente viejo:
                        // al tocar Atrás desde la orden abierta se vuelve al inicio, no a la cámara
                        val opciones = NavOptions.Builder()
                            .setPopUpTo(R.id.ordenDetalleFragment, true)
                            .build()
                        findNavController().navegarSeguro(R.id.ordenDetalleFragment, bundle, opciones)
                    }
                }
            }
        }
    }

    private fun verificarPermisoYIniciar() {
        when {
            ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED -> {
                binding.contenedorMensaje.isVisible = false
                iniciarCamara()
            }
            else -> {
                binding.textMensaje.text = getString(R.string.error_sin_permiso_camara)
                binding.contenedorMensaje.isVisible = true
                requestPermissionLauncher.launch(Manifest.permission.CAMERA)
            }
        }
    }

    private fun iniciarCamara() {
        try {
            binding.barcodeScanner.decodeContinuous(callback)
            binding.barcodeScanner.resume()
        } catch (_: Exception) {}
    }

    override fun onResume() {
        super.onResume()
        if (ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            binding.contenedorMensaje.isVisible = false
            iniciarCamara()
        } else {
            binding.textMensaje.text = getString(R.string.error_sin_permiso_camara)
            binding.contenedorMensaje.isVisible = true
        }
    }

    override fun onPause() {
        super.onPause()
        try {
            binding.barcodeScanner.pause()
        } catch (_: Exception) {}
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
