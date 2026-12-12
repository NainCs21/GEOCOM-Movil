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
import androidx.core.widget.addTextChangedListener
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
    private var requiereKilometraje = false
    private var kilometrajeParaFoto: Int? = null

    private var archivoFotoTemporal: File? = null
    private var fotoPendiente: File? = null

    private val onBackPressedCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {}
    }

    private val lanzadorCamara = registerForActivityResult(ActivityResultContracts.TakePicture()) { exitoso ->
        val archivo = archivoFotoTemporal
        if (exitoso) {
            if (archivo != null && archivo.exists() && archivo.length() > 0) {
                val anterior = fotoPendiente
                if (anterior != null && anterior != archivo) {
                    try {
                        anterior.delete()
                    } catch (_: Exception) {}
                }
                fotoPendiente = archivo
                model.subirEvidencia(detalleId, tipo, justificacionTardanza, archivo, ordenId, kilometrajeParaFoto)
            } else {
                archivo?.delete()
                if (fotoPendiente == archivo) {
                    fotoPendiente = null
                }
                Toast.makeText(requireContext(), R.string.foto_no_guardada, Toast.LENGTH_SHORT).show()
            }
        } else {
            archivo?.delete()
            if (fotoPendiente == archivo) {
                fotoPendiente = null
            }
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
        val esPlanta = arguments?.getBoolean("esPlanta") ?: false
        requiereKilometraje = tipo == "tablero" && !esPlanta

        if (!Validadores.idValido(detalleId) || !Validadores.idValido(ordenId) || !Validadores.tipoEvidenciaValido(tipo)) {
            Toast.makeText(requireContext(), R.string.datos_incompletos_evidencia, Toast.LENGTH_SHORT).show()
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

        val (descripcionRes, ejRes) = when (tipo) {
            "bomba" -> R.string.instruccion_bomba_desc to R.drawable.ejemplo_bomba
            "tablero" -> R.string.instruccion_tablero_desc to
                (if (esPlanta) R.drawable.ejemplo_indicador_planta else R.drawable.ejemplo_tablero)
            "tanque" -> R.string.instruccion_tanque_desc to
                (if (esPlanta) R.drawable.ejemplo_tanque_planta else R.drawable.ejemplo_tanque_gas)
            "factura" -> R.string.instruccion_factura_desc to R.drawable.ejemplo_factura
            else -> R.string.recomendacion_foto_clara to null
        }
        binding.textDescripcionInstruccion.setText(descripcionRes)
        if (ejRes != null) {
            binding.imgEjemplo.setImageResource(ejRes)
            binding.imgEjemplo.isVisible = true
        } else {
            binding.imgEjemplo.isVisible = false
        }

        binding.layoutKilometrajeTablero.isVisible = requiereKilometraje
        binding.inputKilometrajeTablero.addTextChangedListener {
            binding.layoutKilometrajeTablero.error = null
        }

        if (fotoPendiente != null) {
            binding.btnAbrirCamara.text = getString(R.string.reintentar_envio)
        }

        binding.btnAbrirCamara.setOnClickListener {
            val pendiente = fotoPendiente
            if (pendiente != null && pendiente.exists()) {
                kilometrajeParaFoto = leerKilometrajeSiRequerido() ?: if (requiereKilometraje) return@setOnClickListener else null
                model.subirEvidencia(detalleId, tipo, justificacionTardanza, pendiente, ordenId, kilometrajeParaFoto)
            } else {
                kilometrajeParaFoto = leerKilometrajeSiRequerido() ?: if (requiereKilometraje) return@setOnClickListener else null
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
                        // Si el error no permite reintentar, el ViewModel ya borró la foto:
                        // no se ofrece "Reintentar envío" con un archivo que no existe
                        if (fotoPendiente?.exists() != true) {
                            fotoPendiente = null
                        }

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
                        Toast.makeText(requireContext(), R.string.evidencia_subida_exito, Toast.LENGTH_SHORT).show()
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

    private fun leerKilometrajeSiRequerido(): Int? {
        if (!requiereKilometraje) return null
        val texto = binding.inputKilometrajeTablero.text?.toString()?.trim().orEmpty()
        if (texto.isBlank()) {
            binding.layoutKilometrajeTablero.error = getString(R.string.kilometraje_tablero_requerido)
            binding.inputKilometrajeTablero.requestFocus()
            return null
        }
        val resultado = Validadores.kilometrajeInicial(texto)
        if (!resultado.esOk) {
            binding.layoutKilometrajeTablero.error = resultado.mensajeError()
            binding.inputKilometrajeTablero.requestFocus()
            return null
        }
        binding.layoutKilometrajeTablero.error = null
        return resultado.valorOrNull()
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
