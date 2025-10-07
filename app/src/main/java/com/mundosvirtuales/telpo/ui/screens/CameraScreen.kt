package com.mundosvirtuales.telpo.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import com.mundosvirtuales.telpo.viewmodel.CameraUiState
import com.mundosvirtuales.telpo.viewmodel.CameraViewModel
import com.mundosvirtuales.telpo.ui.components.DetectionOverlay
import com.mundosvirtuales.telpo.ui.components.ProductCard
import com.mundosvirtuales.telpo.ui.components.UVCCameraPreview
// import com.mundosvirtuales.telpo.ui.components.WeightDisplay
import com.mundosvirtuales.telpo.utils.PermissionUtils
import kotlinx.coroutines.delay

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    //val weightReading by viewModel.weightReading.collectAsStateWithLifecycle()
    val currentBitmap by viewModel.currentBitmap.collectAsStateWithLifecycle()

    val permissionsState = rememberMultiplePermissionsState(
        permissions = PermissionUtils.REQUIRED_PERMISSIONS.toList()
    )

    LaunchedEffect(Unit) {
        if (!permissionsState.allPermissionsGranted) {
            permissionsState.launchMultiplePermissionRequest()
        }
    }

    // Una vez que los permisos son otorgados, solicitar el permiso de la cámara USB
    LaunchedEffect(permissionsState.allPermissionsGranted) {
        if (permissionsState.allPermissionsGranted) {
            delay(300) // Pequeño delay para asegurar que el UI se estabilice
            viewModel.requestCameraPermission()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.stopCamera()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (permissionsState.allPermissionsGranted) {
            // Vista de cámara UVC
            Box(modifier = Modifier.fillMaxSize()) {
                UVCCameraPreview(
                    onSurfaceTextureAvailable = { surfaceTexture ->
                        viewModel.onSurfaceTextureAvailable(surfaceTexture)
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Overlay de detecciones
                if (uiState is CameraUiState.DetectionSuccess && currentBitmap != null) {
                    val detections = (uiState as CameraUiState.DetectionSuccess).detections
                    val bitmap = currentBitmap!!
                    DetectionOverlay(
                        detections = detections,
                        imageWidth = bitmap.width,
                        imageHeight = bitmap.height,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Guía central
                CenterGuide()
            }

            // UI Overlay
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Bar
                TopBar(
                    uiState = uiState,
                    onResetClick = { viewModel.resetState() },
                    onLightClick = { viewModel.toggleLight() }
                )

                // Bottom Controls
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // WeightDisplay(weightReading = weightReading)

                    BottomControls(
                        uiState = uiState,
                        onTareClick = { /* viewModel.tareScale() */ },
                        onCaptureClick = { viewModel.captureProduct() },
                        onResetClick = { viewModel.resetState() }
                    )
                }
            }

            // Product Result Dialog
            AnimatedVisibility(
                visible = uiState is CameraUiState.ProductCaptured || uiState is CameraUiState.PrintSuccess,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.7f)),
                    contentAlignment = Alignment.Center
                ) {
                    val product = when (uiState) {
                        is CameraUiState.ProductCaptured -> (uiState as CameraUiState.ProductCaptured).product
                        is CameraUiState.PrintSuccess -> (uiState as CameraUiState.PrintSuccess).product
                        else -> null
                    }

                    product?.let {
                        ProductCard(
                            product = it,
                            onPrintClick = {  },
                           // onClose = { viewModel.resetState() },
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                }
            }

            // Loading overlay
            if (uiState is CameraUiState.Printing) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center
                ) {
                    Card(shape = RoundedCornerShape(16.dp)) {
                        Column(
                            modifier = Modifier.padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = "Imprimiendo...",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                }
            }

            // Error Snackbar
            if (uiState is CameraUiState.Error) {
                val message = (uiState as CameraUiState.Error).message
                var showError by remember { mutableStateOf(true) }

                LaunchedEffect(uiState) {
                    delay(4000)
                    showError = false
                    viewModel.resetState()
                }

                AnimatedVisibility(
                    visible = showError,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 100.dp)
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Error,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Text(
                                    text = message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
            }

        } else {
            PermissionsScreen(
                onRequestPermissions = { permissionsState.launchMultiplePermissionRequest() }
            )
        }
    }
}

@Composable
fun PermissionsScreen(onRequestPermissions: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Camera,
            contentDescription = null,
            modifier = Modifier.size(80.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "Permisos Requeridos",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Esta aplicación necesita acceso a la cámara y a los dispositivos USB para poder identificar productos y funcionar correctamente.",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(32.dp))
        Button(
            onClick = onRequestPermissions,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Text("Otorgar Permisos", fontSize = 16.sp)
        }
    }
}

@Composable
private fun TopBar(
    uiState: CameraUiState,
    onResetClick: () -> Unit,
    onLightClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 4.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Balanza Inteligente",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                AnimatedContent(targetState = uiState, label = "Status Text") { state ->
                    Text(
                        text = when (state) {
                            is CameraUiState.Initial -> "Centre el producto"
                            is CameraUiState.Detecting -> "Detectando..."
                            is CameraUiState.DetectionSuccess -> "Producto detectado"
                            is CameraUiState.ProductCaptured -> "Producto capturado"
                            is CameraUiState.Printing -> "Imprimiendo etiqueta..."
                            is CameraUiState.PrintSuccess -> "Impreso exitosamente"
                            is CameraUiState.Error -> "Error en la operación"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                    onClick = onLightClick,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Icon(
                        imageVector = Icons.Default.Highlight,
                        contentDescription = "Activar Luz",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomControls(
    uiState: CameraUiState,
    onTareClick: () -> Unit,
    onCaptureClick: () -> Unit,
    onResetClick: () -> Unit
) {
    val isCapturedState = uiState is CameraUiState.ProductCaptured || uiState is CameraUiState.Printing || uiState is CameraUiState.PrintSuccess

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Botón Tarar (siempre visible pero puede estar deshabilitado)
        OutlinedButton(
            onClick = onTareClick,
            modifier = Modifier.height(60.dp),
            shape = RoundedCornerShape(16.dp),
            enabled = !isCapturedState // Deshabilitado después de capturar
        ) {
            Icon(Icons.Default.Sync, contentDescription = "Tarar Pesa")
        }

        // Botón principal (Capturar / Escanear Otro)
        Button(
            onClick = { if (isCapturedState) onResetClick() else onCaptureClick() },
            modifier = Modifier
                .weight(1f)
                .height(60.dp),
            shape = RoundedCornerShape(16.dp),
            enabled = uiState is CameraUiState.DetectionSuccess || isCapturedState,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isCapturedState) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
            )
        ) {
            AnimatedContent(targetState = isCapturedState, label = "Capture/Reset Button") { captured ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (captured) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Text("Escanear Otro", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Default.Camera, contentDescription = null)
                        Text("Capturar Producto", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun CenterGuide() {
    Box(
        modifier = Modifier
            .fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(250.dp)
                .border(
                    width = 2.dp,
                    color = Color.White.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(24.dp)
                )
        )
    }
}
