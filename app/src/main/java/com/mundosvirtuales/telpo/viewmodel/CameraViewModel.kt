package com.mundosvirtuales.telpo.viewmodel

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mundosvirtuales.telpo.data.camera.UVCCameraManager
import com.mundosvirtuales.telpo.data.database.ProductDao
//import com.mundosvirtuales.telpo.data.scale.WeightReading
import com.mundosvirtuales.telpo.domain.model.DetectionResult
import com.mundosvirtuales.telpo.domain.model.Product
import com.mundosvirtuales.telpo.domain.repository.ObjectDetectionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import jakarta.inject.Inject
import kotlinx.coroutines.Job
//import com.mundosvirtuales.telpo.domain.repository.PrinterRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
//import com.mundosvirtuales.telpo.domain.repository.ScaleRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@HiltViewModel
class CameraViewModel @Inject constructor(
    private val cameraManager: UVCCameraManager,
    private val detectionRepository: ObjectDetectionRepository,
    //private val scaleRepository: ScaleRepository,
    //private val printerRepository: PrinterRepository,
    private val productDao: ProductDao
) : ViewModel() {

    private val _uiState = MutableStateFlow<CameraUiState>(CameraUiState.Initial)
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    //private val _weightReading = MutableStateFlow<WeightReading?>(null)
    //val weightReading: StateFlow<WeightReading?> = _weightReading.asStateFlow()

    private val _currentBitmap = MutableStateFlow<Bitmap?>(null)
    val currentBitmap: StateFlow<Bitmap?> = _currentBitmap.asStateFlow()

    private var currentDetection: DetectionResult? = null
    private var frameProcessingJob: Job? = null
    private var lastProcessTime = 0L
    private val PROCESS_INTERVAL_MS = 500L // Procesar cada 500ms

    init {
       // initializeHardware()
       // observeWeight()
    }

    private fun initializeHardware() {
        viewModelScope.launch {
            // Inicializar cámara UVC
            cameraManager.initialize().onFailure { error ->
                _uiState.value = CameraUiState.Error("Error al inicializar cámara: ${error.message}")
            }
            // Inicializar báscula
            /*scaleRepository.initialize().onFailure { error ->
                _uiState.value = CameraUiState.Error("Error al inicializar báscula: ${error.message}")
            }

            // Inicializar impresora
            printerRepository.initialize().onFailure { error ->
                _uiState.value = CameraUiState.Error("Error al inicializar impresora: ${error.message}")
            }*/
        }
    }

    /*private fun observeWeight() {
        viewModelScope.launch {
            scaleRepository.observeWeight()
                .catch { error ->
                    _weightReading.value = WeightReading.Error(error.message ?: "Error desconocido")
                }
                .collect { reading ->
                    _weightReading.value = reading
                }
        }
    }*/

    fun requestCameraPermission() {
        cameraManager.requestCameraPermission()
    }

    fun onSurfaceTextureAvailable(surfaceTexture: SurfaceTexture) {
        viewModelScope.launch {
            cameraManager.setPreviewSurface(surfaceTexture)
                .onSuccess {
                    cameraManager.startPreview()
                    startFrameProcessing()
                }
                .onFailure { error ->
                    _uiState.value = CameraUiState.Error("Error al iniciar preview: ${error.message}")
                }
        }
    }

    private fun startFrameProcessing() {
        frameProcessingJob?.cancel()
        frameProcessingJob = viewModelScope.launch {
            cameraManager.captureFrames()
                .catch { error ->
                    _uiState.value = CameraUiState.Error("Error capturando frames: ${error.message}")
                }
                .collect { bitmap ->
                    _currentBitmap.value = bitmap

                    // Procesar frame solo si ha pasado el intervalo y no estamos procesando
                    val currentTime = System.currentTimeMillis()
                    if (currentTime - lastProcessTime >= PROCESS_INTERVAL_MS &&
                        _uiState.value !is CameraUiState.Detecting) {
                        lastProcessTime = currentTime
                        processFrame(bitmap)
                    }
                }
        }
    }

    private fun processFrame(bitmap: Bitmap) {
        viewModelScope.launch {
            _uiState.value = CameraUiState.Detecting

            detectionRepository.detectObjects(bitmap)
                .onSuccess { detections ->
                    if (detections.isNotEmpty()) {
                        currentDetection = detections.maxByOrNull { it.confidence }
                        _uiState.value = CameraUiState.DetectionSuccess(detections)
                    } else {
                        _uiState.value = CameraUiState.Initial
                    }
                }
                .onFailure { error ->
                    _uiState.value = CameraUiState.Initial
                }
        }
    }

    fun toggleLight() {
        cameraManager.toggleLight()
    }


    /*fun tareScale() {
        viewModelScope.launch {
            scaleRepository.tare()
                .onFailure { error ->
                    _uiState.value = CameraUiState.Error("Error al tarar báscula: ${error.message}")
                }
        }
    }*/

    fun captureProduct() {
        viewModelScope.launch {
            val detection = currentDetection
            //val weight = (_weightReading.value as? WeightReading.Stable)?.weight

            if (detection == null) {
                _uiState.value = CameraUiState.Error("No hay detección activa")
                return@launch
            }

           // if (weight == null || weight <= 0) {
           //     _uiState.value = CameraUiState.Error("Peso no estable o inválido")
            //    return@launch
           //  }

            val product = Product(
                name = detection.label,
                weight = 0.0f,
                confidence = detection.confidence,
                pricePerKg = 0.0f //getPriceForProduct(detection.label) // Obtener desde BD o config
            )

            // Guardar en base de datos
            val productId = productDao.insert(product)
            val savedProduct = product.copy(id = productId)

            _uiState.value = CameraUiState.ProductCaptured(savedProduct)
        }
    }

    /*fun printLabel(product: Product) {
        viewModelScope.launch {
            _uiState.value = CameraUiState.Printing

            // Verificar estado de impresora
            val printerStatus = printerRepository.checkStatus()
            if (printerStatus !is com.telpo.frutasverduras.data.printer.PrinterStatus.Ready) {
                _uiState.value = CameraUiState.Error("Impresora no lista: $printerStatus")
                return@launch
            }

            printerRepository.printTextLabel(product)
                .onSuccess {
                    _uiState.value = CameraUiState.PrintSuccess(product)
                }
                .onFailure { error ->
                    _uiState.value = CameraUiState.Error("Error al imprimir: ${error.message}")
                }
        }
    }*/

    fun resetState() {
        currentDetection = null
        _uiState.value = CameraUiState.Initial
    }

    fun stopCamera() {
        frameProcessingJob?.cancel()
        cameraManager.stopPreview()
    }

    private fun getPriceForProduct(productName: String): Float {
        // TODO: Implementar consulta a base de datos de precios
        // Por ahora retornar precio por defecto
        return when (productName.lowercase()) {
            "palta" -> 2500f
            "tomate" -> 1200f
            "lechuga" -> 800f
            "manzana" -> 1500f
            "naranja" -> 1000f
            else -> 0f
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopCamera()
        cameraManager.close()
        detectionRepository.close()
       // scaleRepository.close()
       // printerRepository.close()
    }
}

sealed class CameraUiState {
    object Initial : CameraUiState()
    object Detecting : CameraUiState()
    data class DetectionSuccess(val detections: List<DetectionResult>) : CameraUiState()
    data class ProductCaptured(val product: Product) : CameraUiState()
    object Printing : CameraUiState()
    data class PrintSuccess(val product: Product) : CameraUiState()
    data class Error(val message: String) : CameraUiState()
}