package com.mundosvirtuales.telpo.domain.repository

import android.graphics.Bitmap
import com.mundosvirtuales.telpo.data.detector.ObjectDetector
import com.mundosvirtuales.telpo.domain.model.DetectionResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ObjectDetectionRepository(
    private val detector: ObjectDetector
) {
    suspend fun detectObjects(bitmap: Bitmap): Result<List<DetectionResult>> = withContext(Dispatchers.Default) {
        try {
            val results = detector.detect(bitmap)
            if (results.isEmpty()) {
                Result.failure(Exception("No se detectaron objetos"))
            } else {
                Result.success(results)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun close() {
        detector.close()
    }
}