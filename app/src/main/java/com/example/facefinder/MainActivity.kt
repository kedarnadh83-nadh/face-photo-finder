package com.example.facefinder

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private object FolioPalette {
    val Canvas = Color(0xFFFAF8F4)
    val Card = Color(0xFFFFFFFF)
    val SoftSurface = Color(0xFFF2EEE6)
    val Hairline = Color(0xFFE7E1D6)
    val Ink = Color(0xFF1A1815)
    val MutedInk = Color(0xFF6E685F)
    val SubtleInk = Color(0xFF9A9287)
    val Accent = Color(0xFFB85D3B)
    val AccentSoft = Color(0xFFF7EAE4)
    val Sage = Color(0xFF2B6B53)
    val SageSoft = Color(0xFFE7F2ED)
    val Alert = Color(0xFFA63A3A)
    val AlertSoft = Color(0xFFFBECEC)
}

private val FaceFolioLightScheme = lightColorScheme(
    primary = FolioPalette.Accent,
    onPrimary = Color.White,
    primaryContainer = FolioPalette.AccentSoft,
    onPrimaryContainer = FolioPalette.Accent,
    secondary = FolioPalette.Sage,
    onSecondary = Color.White,
    background = FolioPalette.Canvas,
    onBackground = FolioPalette.Ink,
    surface = FolioPalette.Card,
    onSurface = FolioPalette.Ink,
    surfaceVariant = FolioPalette.SoftSurface,
    onSurfaceVariant = FolioPalette.MutedInk,
    outline = FolioPalette.Hairline
)

private data class ThresholdPreset(
    val label: String,
    val value: Float
)

private val ThresholdPresets = listOf(
    ThresholdPreset("Broad", 0.56f),
    ThresholdPreset("Balanced", 0.62f),
    ThresholdPreset("Strict", 0.68f)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        setContent {
            MaterialTheme(colorScheme = FaceFolioLightScheme) {
                FaceFolioScreen()
            }
        }
    }
}

@Composable
private fun FaceFolioScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember(context) { FaceFinderEngine(context.applicationContext) }

    val requiredPermission = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, requiredPermission) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val matchedUris = remember { mutableStateListOf<Uri>() }
    var selfiePreview by remember { mutableStateOf<Bitmap?>(null) }
    var lastReference by remember { mutableStateOf<FloatArray?>(null) }
    var selectedThreshold by remember { mutableFloatStateOf(0.62f) }
    var isScanning by remember { mutableStateOf(false) }
    var hasCompletedScan by remember { mutableStateOf(false) }
    var statusTitle by remember { mutableStateOf("Ready to index") }
    var statusDetail by remember {
        mutableStateOf("Take a quick selfie to surface every photo you appear in.")
    }
    var isErrorStatus by remember { mutableStateOf(false) }
    var activeScanJob by remember { mutableStateOf<Job?>(null) }
    var viewerIndex by remember { mutableIntStateOf(-1) }

    fun startGalleryScan(reference: FloatArray, threshold: Float) {
        activeScanJob?.cancel()
        matchedUris.clear()
        viewerIndex = -1
        isScanning = true
        hasCompletedScan = false
        isErrorStatus = false
        statusTitle = "Scanning library on device"
        statusDetail = "Reading original folders in place without copying files."

        activeScanJob = scope.launch {
            try {
                withContext(Dispatchers.Default) {
                    engine.findMatchingPhotos(
                        reference = reference,
                        threshold = threshold,
                        onMatch = { uri ->
                            scope.launch(Dispatchers.Main) {
                                if (!matchedUris.contains(uri)) {
                                    matchedUris.add(uri)
                                    statusTitle = "${matchedUris.size} ${if (matchedUris.size == 1) "match" else "matches"} found"
                                }
                            }
                        }
                    )
                }
                isScanning = false
                hasCompletedScan = true
                if (matchedUris.isEmpty()) {
                    statusTitle = "No matches at this setting"
                    statusDetail = "Try switching to Broad or taking a brighter front-facing selfie."
                } else {
                    statusTitle = "${matchedUris.size} ${if (matchedUris.size == 1) "photo" else "photos"} curated"
                    statusDetail = "Tap any frame to inspect full size or share."
                }
            } catch (_: Exception) {
                isScanning = false
                hasCompletedScan = true
                isErrorStatus = true
                statusTitle = "Scan interrupted"
                statusDetail = "Please check photo access and try scanning again."
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (!granted) {
            isErrorStatus = true
            statusTitle = "Photo access needed"
            statusDetail = "Allow library access so Face Folio can match photos on your phone."
        } else {
            isErrorStatus = false
            statusTitle = "Ready to index"
            statusDetail = "Take a quick selfie to surface every photo you appear in."
        }
    }

    val selfieLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
