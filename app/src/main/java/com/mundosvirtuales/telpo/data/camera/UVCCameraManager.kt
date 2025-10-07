package com.mundosvirtuales.telpo.data.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.hardware.usb.UsbDevice
import android.util.Log
import android.view.Surface
import com.serenegiant.usb.DeviceFilter
import com.serenegiant.usb.IFrameCallback
import com.serenegiant.usb.USBMonitor
import com.serenegiant.usb.UVCCamera
import com.serenegiant.uvccamera.R
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import androidx.core.graphics.createBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Singleton

@Singleton
class UVCCameraManager(
    @param: ApplicationContext private val context: Context
) {

    companion object {
        private const val TAG = "UVCCameraManager"
        private const val PREVIEW_WIDTH = 1280
        private const val PREVIEW_HEIGHT = 720
        private const val FRAME_FORMAT = UVCCamera.FRAME_FORMAT_MJPEG
    }

    private val sync = Object()
    private var usbMonitor: USBMonitor? = null
    private var uvcCamera: UVCCamera? = null
    private var previewSurface: Surface? = null
    private var isPreviewActive = false

    private val deviceConnectListener = object : USBMonitor.OnDeviceConnectListener {
        override fun onAttach(device: UsbDevice?) {
            Log.d(TAG, "USB Device attached: ${device?.deviceName}")
        }

        override fun onConnect(
            device: UsbDevice?,
            ctrlBlock: USBMonitor.UsbControlBlock?,
            createNew: Boolean
        ) {
            Log.d(TAG, "USB Device connected")
            synchronized(sync) {
                releaseCamera()

                val camera = UVCCamera()
                try {
                    camera.open(ctrlBlock)

                    // Configurar tamaño de preview
                    try {
                        camera.setPreviewSize(PREVIEW_WIDTH, PREVIEW_HEIGHT, FRAME_FORMAT)
                    } catch (e: IllegalArgumentException) {
                        Log.w(TAG, "Failed to set preview size, using defaults")
                        camera.setPreviewSize(
                            UVCCamera.DEFAULT_PREVIEW_WIDTH,
                            UVCCamera.DEFAULT_PREVIEW_HEIGHT,
                            UVCCamera.DEFAULT_PREVIEW_MODE
                        )
                    }

                    uvcCamera = camera
                    Log.d(TAG, "Camera initialized successfully")

                } catch (e: Exception) {
                    Log.e(TAG, "Error opening camera: ${e.message}", e)
                    camera.destroy()
                }
            }
        }

        override fun onDisconnect(device: UsbDevice?, ctrlBlock: USBMonitor.UsbControlBlock?) {
            Log.d(TAG, "USB Device disconnected")
            synchronized(sync) {
                releaseCamera()
            }
        }

        override fun onDettach(device: UsbDevice?) {
            Log.d(TAG, "USB Device detached: ${device?.deviceName}")
        }

        override fun onCancel(device: UsbDevice?) {
            Log.d(TAG, "USB Device permission cancelled")
        }
    }

    fun initialize(): Result<Unit> {
        return try {
            usbMonitor = USBMonitor(context, deviceConnectListener)
            usbMonitor?.register()
            Log.d(TAG, "USB Monitor initialized")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing USB Monitor: ${e.message}", e)
            Result.failure(e)
        }
    }

    fun requestCameraPermission() {
        val devices = getUsbDevices()
        if (devices.isNotEmpty()) {
            Log.d(TAG, "Requesting permission for device: ${devices[0].deviceName}")
            usbMonitor?.requestPermission(devices[0])
        } else {
            Log.w(TAG, "No USB devices found")
        }
    }

    fun getUsbDevices(): List<UsbDevice> {
        val filter = DeviceFilter.getDeviceFilters(
            context,
            R.xml.device_filter
        )
        return if (filter.isNotEmpty()) {
            usbMonitor?.getDeviceList(filter[0]) ?: emptyList()
        } else {
            emptyList()
        }
    }

    fun setPreviewSurface(surfaceTexture: SurfaceTexture): Result<Unit> {
        return try {
            synchronized(sync) {
                previewSurface?.release()
                previewSurface = Surface(surfaceTexture)

                uvcCamera?.setPreviewDisplay(previewSurface)
                Log.d(TAG, "Preview surface set")
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error setting preview surface: ${e.message}", e)
            Result.failure(e)
        }
    }

    fun startPreview(): Result<Unit> {
        return try {
            synchronized(sync) {
                if (uvcCamera == null) {
                    return Result.failure(Exception("Camera not initialized"))
                }

                if (!isPreviewActive) {
                    uvcCamera?.startPreview()
                    isPreviewActive = true
                    Log.d(TAG, "Preview started")
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error starting preview: ${e.message}", e)
            Result.failure(e)
        }
    }

    fun stopPreview() {
        synchronized(sync) {
            try {
                if (isPreviewActive) {
                    uvcCamera?.stopPreview()
                    isPreviewActive = false
                    Log.d(TAG, "Preview stopped")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error stopping preview: ${e.message}", e)
            }
        }
    }

    fun captureFrames(): Flow<Bitmap> = callbackFlow {
        val bitmap = createBitmap(PREVIEW_WIDTH, PREVIEW_HEIGHT, Bitmap.Config.RGB_565)

        val frameCallback = IFrameCallback { frame ->
            try {
                frame.clear()
                synchronized(bitmap) {
                    bitmap.copyPixelsFromBuffer(frame)
                    trySend(bitmap.copy(Bitmap.Config.RGB_565, false))
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error processing frame: ${e.message}", e)
            }
        }

        synchronized(sync) {
            uvcCamera?.setFrameCallback(frameCallback, UVCCamera.PIXEL_FORMAT_RGB565)
        }

        awaitClose {
            synchronized(sync) {
                uvcCamera?.setFrameCallback(null, 0)
            }
        }
    }

    fun toggleLight() {
        synchronized(sync) {
            try {
                uvcCamera?.operate_light(0xfea6)
                Log.d(TAG, "Light toggled")
            } catch (e: Exception) {
                Log.e(TAG, "Error toggling light: ${e.message}", e)
            }
        }
    }

    private fun releaseCamera() {
        synchronized(sync) {
            try {
                uvcCamera?.apply {
                    stopPreview()
                    setStatusCallback(null)
                    setButtonCallback(null)
                    close()
                    destroy()
                }
                uvcCamera = null
                isPreviewActive = false

                previewSurface?.release()
                previewSurface = null

                Log.d(TAG, "Camera released")
            } catch (e: Exception) {
                Log.e(TAG, "Error releasing camera: ${e.message}", e)
            }
        }
    }

    fun close() {
        synchronized(sync) {
            releaseCamera()
            usbMonitor?.unregister()
            usbMonitor?.destroy()
            usbMonitor = null
            Log.d(TAG, "UVCCameraManager closed")
        }
    }
}