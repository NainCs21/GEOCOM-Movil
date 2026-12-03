package com.example.apimovil.ui.conductor

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.example.apimovil.R
import com.example.apimovil.databinding.FragmentInstruccionEvidenciaBinding
import com.example.apimovil.ui.common.Validadores
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch
import java.io.File

class InstruccionEvidenciaFragment : Fragment(R.layout.fragment_instruccion_evidencia) {

    private val model: ConductorViewModel by viewModels()
    private var _binding: FragmentInstruccionEvidenciaBinding? = null
    private val binding get() = _binding!!

    private var detalleId: Int = -1
    private var ordenId: Int = -1
    private var tipo: String = "bomba"
    private var justificacionTardanza: String? = null

    private var archivoFotoTemporal: File? = null
    private var fotoPendiente: File? = null

    private val onBackPressedCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {}
    }

    private val lanzadorCamara = registerForActivityResult(ActivityResultContracts.TakePicture()) { exitoso ->
        val archivo = archivoFotoTemporal
        if (exitoso) {
            if (archivo != null && archivo.exists() && archivo.length() > 0) {
                try {
                    fotoPendiente?.delete()
                } catch (_: Exception) {}
                fotoPendiente = archivo
                model.subirEvidencia(detalleId, tipo, justificacionTardanza, archivo, ordenId)
            } else {
                archivo?.delete()
                Toast.makeText(requireContext(), "La foto no se guardó bien. Vuelve a tomarla.", Toast.LENGTH_SHORT).show()
            }
        } else {
            archivo?.delete()
        }
        archivoFotoTemporal = null
    }

    private val lanzadorPermisoCamara = registerForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        if (concedido) {
            abrirCamara()
        } else {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.permiso_camara_titulo))
                .setMessage(getString(R.string.permiso_camara_mensaje))
                .setPositiveButton(getString(R.string.notif_abrir_ajustes)) { _, _ ->
                    try {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = "package:${requireContext().packageName}".toUri()
                        }
                        startActivity(intent)
                    } catch (_: Exception) {}
                }
                .setNegativeButton(getString(R.string.notif_permiso_ahora_no), null)
                .show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requireActivity().onBackPressedDispatcher.addCallback(this, onBackPressedCallback)
        if (savedInstanceState != null) {
            val path = savedInstanceState.getString("archivoFotoTemporalPath")
            if (!path.isNullOrBlank()) {
                val f = File(path)
                val evidenciasDir = File(requireContext().cacheDir, "evidencias")
                if (f.canonicalPath.startsWith(evidenciasDir.canonicalPath)) {
                    archivoFotoTemporal = f
                }
            }
            val pendientePath = savedInstanceState.getString("fotoPendientePath")
            if (!pendientePath.isNullOrBlank()) {
                val fp = File(pendientePath)
                val evidenciasDir = File(requireContext().cacheDir, "evidencias")
                if (fp.exists() && fp.canonicalPath.startsWith(evidenciasDir.canonicalPath)) {
                    fotoPendiente = fp
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        archivoFotoTemporal?.let {
            outState.putString("archivoFotoTemporalPath", it.absolutePath)
        }
        fotoPendiente?.let {
            outState.putString("fotoPendientePath", it.absolutePath)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _binding = FragmentInstruccionEvidenciaBinding.bind(view)

        detalleId = arguments?.getInt("detalleId") ?: -1
        ordenId = arguments?.getInt("ordenId") ?: -1
        tipo = arguments?.getString("tipo").orEmpty()
        justificacionTardanza = arguments?.getString("justificacionTardanza")

        if (!Validadores.idValido(detalleId) || !Validadores.idValido(ordenId) || !Validadores.tipoEvidenciaValido(tipo)) {
            Toast.makeText(requireContext(), "Datos incompletos para subir evidencia.", Toast.LENGTH_SHORT).show()
            findNavController().navigateUp()
            return
        }

        binding.btnVolver.setOnClickListener {
            if (!onBackPressedCallback.isEnabled) {
                findNavController().navigateUp()
            }
        }

        val tituloTipo = when (tipo) {
            "bomba" -> getString(R.string.foto_bomba)
            "tablero" -> getString(R.string.foto_tablero)
            "tanque" -> getString(R.string.foto_tanque)
            "factura" -> getString(R.string.foto_factura)
            else -> getString(R.string.evidencia)
        }
        binding.textTituloInstruccion.text = tituloTipo

        if (fotoPendiente != null) {
            binding.btnAbrirCamara.text = getString(R.string.reintentar_envio)
        }

        binding.btnAbrirCamara.setOnClickListener {
            val pendiente = fotoPendiente
            if (pendiente != null && pendiente.exists()) {
                model.subirEvidencia(detalleId, tipo, justificacionTardanza, pendiente, ordenId)
            } else {
                fotoPendiente = null
                binding.btnAbrirCamara.text = getString(R.string.abrir_camara_evidencia)
                verificarPermisoYTomarFoto()
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.evidencia.collect { estado ->
                    binding.progress.isVisible = estado.loading
                    onBackPressedCallback.isEnabled = estado.loading
                    binding.btnVolver.isEnabled = !estado.loading
                    binding.btnAbrirCamara.isEnabled = !estado.loading

                    if (estado.error != null) {
                        binding.textError.isVisible = true
                        if (fotoPendiente != null) {
                            binding.btnAbrirCamara.text = getString(R.string.reintentar_envio)
                            binding.textError.text = "${estado.error} ${getString(R.string.error_reintentar_envio_sufijo)}"
                        } else {
                            binding.textError.text = estado.error
                            binding.btnAbrirCamara.text = getString(R.string.abrir_camara_evidencia)
                        }
                    } else {
                        binding.textError.isVisible = false
                    }

                    if (estado.data != null) {
                        Toast.makeText(requireContext(), "¡Evidencia subida con éxito!", Toast.LENGTH_SHORT).show()
                        try {
                            fotoPendiente?.delete()
                        } catch (_: Exception) {}
                        fotoPendiente = null
                        binding.btnAbrirCamara.text = getString(R.string.abrir_camara_evidencia)
                        model.limpiarEvidencia()
                        findNavController().navigateUp()
                    }
                }
            }
        }
    }

    private fun verificarPermisoYTomarFoto() {
        val tienePermiso = ContextCompat.checkSelfPermission(
            requireContext(), Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (tienePermiso) {
            abrirCamara()
        } else {
            lanzadorPermisoCamara.launch(Manifest.permission.CAMERA)
        }
    }

    private fun abrirCamara() {
        val evidenciasDir = File(requireContext().cacheDir, "evidencias")
        if (!evidenciasDir.exists()) evidenciasDir.mkdirs()

        val archivo = File.createTempFile("evidencia_${tipo}_${detalleId}_", ".jpg", evidenciasDir)
        try {
            fotoPendiente?.delete()
        } catch (_: Exception) {}
        fotoPendiente = archivo
        archivoFotoTemporal = archivo
        val uri: Uri = FileProvider.getUriForFile(
            requireContext(),
            "${requireContext().packageName}.fileprovider",
            archivo
        )
        lanzadorCamara.launch(uri)
    }

    override fun onDestroy() {
        if (isRemoving) {
            try {
                fotoPendiente?.delete()
            } catch (_: Exception) {}
            fotoPendiente = null
        }
        super.onDestroy()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
