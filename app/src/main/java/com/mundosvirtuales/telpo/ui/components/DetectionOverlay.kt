package com.mundosvirtuales.telpo.ui.components

import android.annotation.SuppressLint
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import com.mundosvirtuales.telpo.domain.model.DetectionResult

@SuppressLint("DefaultLocale")
@Composable
fun DetectionOverlay(
    detections: List<DetectionResult>,
    imageWidth: Int,
    imageHeight: Int,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val scaleX = size.width / imageWidth
        val scaleY = size.height / imageHeight

        detections.forEach { detection ->
            val box = detection.boundingBox

            // Escalar coordenadas
            val left = box.left * scaleX
            val top = box.top * scaleY
            val right = box.right * scaleX
            val bottom = box.bottom * scaleY

            // Dibujar rectángulo
            drawRect(
                color = Color.Green,
                topLeft = Offset(left, top),
                size = Size(right - left, bottom - top),
                style = Stroke(width = 4.dp.toPx())
            )

            // Dibujar etiqueta con fondo
            val label = "${detection.label} ${String.format("%.0f%%", detection.confidence * 100)}"
            val textPaint = Paint().apply {
                color = android.graphics.Color.WHITE
                textSize = 40f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }

            val textBounds = android.graphics.Rect()
            textPaint.getTextBounds(label, 0, label.length, textBounds)

            // Fondo negro semi-transparente
            drawRect(
                color = Color.Black.copy(alpha = 0.7f),
                topLeft = Offset(left, top - textBounds.height() - 20f),
                size = Size(textBounds.width() + 20f, textBounds.height() + 20f)
            )

            // Texto
            drawContext.canvas.nativeCanvas.drawText(
                label,
                left + 10f,
                top - 10f,
                textPaint
            )
        }
    }
}