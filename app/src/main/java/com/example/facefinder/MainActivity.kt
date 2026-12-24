package com.example.facefinder

import android.Manifest
import android.content.Intent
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
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Obsidian = Color(0xFF0E0F12)
private val SlateCard = Color(0xFF17191E)
private val SlateBorder = Color(0xFF282B33)
private val ChampagneGold = Color(0xFFD4AF6A)
private val IvoryText = Color(0xFFF4F1EA)
private val MutedText = Color(0xFF9A9DA6)

private val ClassicColors = darkColorScheme(
    primary = ChampagneGold,
    onPrimary = Obsidian,
    background = Obsidian,
    onBackground = IvoryText,
    surface = SlateCard,
    onSurface = IvoryText,
    outline = SlateBorder
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        val engine = FaceFinderEngine(applicationContext)

        setContent {
            MaterialTheme(colorScheme = ClassicColors) {
                val context = LocalContext.current
                val scope = rememberCoroutineScope()
                val matches = remember { mutableStateListOf<Uri>() }
                var isScanning by remember { mutableStateOf(false) }
                var hasScanned by remember { mutableStateOf(false) }
                var status by remember { mutableStateOf("Ready for your reference selfie") }
                var selectedUri by remember { mutableStateOf<Uri?>(null) }

                val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Manifest.permission.READ_MEDIA_IMAGES
                } else {
                    Manifest.permission.READ_EXTERNAL_STORAGE
                }

                val permissionLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) {}

                LaunchedEffect(Unit) {
                    permissionLauncher.launch(permission)
                }

                val selfieLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.TakePicturePreview()
                ) { bitmap ->
                    if (bitmap == null) return@rememberLauncherForActivityResult
                    matches.clear()
                    isScanning = true
                    hasScanned = true
                    status = "Analyzing reference portrait..."
                    scope.launch(Dispatchers.Default) {
                        val ref = engine.createReferenceEmbedding(bitmap)
                        if (ref == null) {
                            withContext(Dispatchers.Main) {
                                isScanning = false
                                status = "No clear face detected — try brighter lighting"
                            }
                            return@launch
                        }
                        withContext(Dispatchers.Main) {
                            status = "Scanning accessible photo library..."
                        }
                        engine.findMatchingPhotos(ref) { uri ->
                            scope.launch(Dispatchers.Main) {
                                matches.add(uri)
                                status = "Matched ${matches.size} ${if (matches.size == 1) "photograph" else "photographs"}"
                            }
                        }
                        withContext(Dispatchers.Main) {
                            isScanning = false
                            status = if (matches.isEmpty()) {
                                "Scan complete · No matching portraits found"
                            } else {
                                "Archive ready · ${matches.size} ${if (matches.size == 1) "photograph" else "photographs"}"
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xFF14161C), Obsidian, Obsidian)
                            )
                        )
                        .statusBarsPadding()
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "PRIVATE ARCHIVE · ON-DEVICE AI",
                                    color = ChampagneGold,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 1.8.sp
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Face Folio",
                                    color = IvoryText,
                                    fontFamily = FontFamily.Serif,
                                    fontSize = 30.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            if (matches.isNotEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = SlateCard,
                                    border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = "${matches.size}",
                                        color = ChampagneGold,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
