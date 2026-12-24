
package com.example.facefinder

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val FolioBackground = Color(0xFFFAF8F4)
private val FolioWhite = Color(0xFFFFFFFF)
private val FolioInk = Color(0xFF211F1C)
private val FolioMuted = Color(0xFF817A71)
private val FolioLine = Color(0xFFEAE5DC)
private val FolioAccent = Color(0xFFB85D3B)
private val FolioAccentSoft = Color(0xFFF7EAE4)
private val FolioGreen = Color(0xFF34745B)
private val FolioGreenSoft = Color(0xFFE8F2EC)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = android.graphics.Color.rgb(250, 248, 244)
        window.navigationBarColor = android.graphics.Color.rgb(250, 248, 244)

        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or
            android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = FolioAccent,
                    onPrimary = Color.White,
                    background = FolioBackground,
                    surface = FolioWhite,
                    onSurface = FolioInk
                )
            ) {
                FaceFolioScreen()
            }
        }
    }
}

@Composable
fun FaceFolioScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val engine = remember { FaceFinderEngine(context) }

    var referenceBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var selectedImage by remember { mutableStateOf<Uri?>(null) }
    var isScanning by remember { mutableStateOf(false) }
    var scanFinished by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var threshold by remember { mutableStateOf(0.62f) }

    val matches = remember { mutableStateListOf<Uri>() }

    fun startScan() {
        val bitmap = referenceBitmap ?: return

        matches.clear()
        errorMessage = null
        scanFinished = false
        isScanning = true

        scope.launch {
            try {
                val reference = withContext(Dispatchers.Default) {
                    engine.createReferenceEmbedding(bitmap)
                }

                if (reference == null) {
                    errorMessage = "No clear face was detected. Try another photo."
                    isScanning = false
                    return@launch
                }

                val found = withContext(Dispatchers.IO) {
                    val result = mutableListOf<Uri>()
                    engine.findMatchingPhotos(reference, threshold) { uri ->
                        result.add(uri)
                    }
                    result
                }

                matches.addAll(found)
                scanFinished = true

                if (found.isEmpty()) {
                    errorMessage = "No matching photos found. Try another reference photo or a broader match setting."
                }
            } catch (e: Exception) {
                errorMessage = e.localizedMessage ?: "Something went wrong while searching."
            } finally {
                isScanning = false
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            referenceBitmap = bitmap
            matches.clear()
            scanFinished = false
            errorMessage = null
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            cameraLauncher.launch(null)
        } else {
            errorMessage = "Camera permission is needed to take a reference photo."
        }
    }

    val imagePermission = if (Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_IMAGES
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val imagePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startScan()
        } else {
            errorMessage = "Photo access is needed to search your gallery."
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = FolioBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(18.dp))

            Header()

            Spacer(modifier = Modifier.height(26.dp))

            Text(
                text = "Your photos,\nrediscovered.",
                fontSize = 34.sp,
                lineHeight = 39.sp,
                fontWeight = FontWeight.Bold,
                color = FolioInk
            )

            Spacer(modifier = Modifier.height(9.dp))

            Text(
                text = "Find pictures of a person across your gallery using face matching.",
                fontSize = 14.sp,
                lineHeight = 21.sp,
                color = FolioMuted
            )

            Spacer(modifier = Modifier.height(23.dp))

            ReferenceCard(
                bitmap = referenceBitmap,
                onCameraClick = {
                    val permission = Manifest.permission.CAMERA
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        permission
                    ) == PackageManager.PERMISSION_GRANTED

                    if (granted) {
                        cameraLauncher.launch(null)
                    } else {
                        cameraPermissionLauncher.launch(permission)
                    }
                },
                onClear = {
                    referenceBitmap = null
                    matches.clear()
                    scanFinished = false
                    errorMessage = null
                }
            )

            Spacer(modifier = Modifier.height(19.dp))

            Text(
                text = "MATCH ACCURACY",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                color = FolioMuted
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AccuracyChip(
                    label = "Broad",
                    selected = threshold == 0.56f,
                    onClick = { threshold = 0.56f }
                )
                AccuracyChip(
                    label = "Balanced",
                    selected = threshold == 0.62f,
                    onClick = { threshold = 0.62f }
                )
                AccuracyChip(
                    label = "Strict",
                    selected = threshold == 0.68f,
                    onClick = { threshold = 0.68f }
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Button(
                onClick = {
                    if (referenceBitmap == null) {
                        errorMessage = "Take a reference photo first."
                    } else {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            imagePermission
                        ) == PackageManager.PERMISSION_GRANTED

                        if (granted) {
                            startScan()
                        } else {
                            imagePermissionLauncher.launch(imagePermission)
                        }
                    }
                },
                enabled = referenceBitmap != null && !isScanning,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FolioAccent,
                    disabledContainerColor = Color(0xFFD8C7BF)
                )
            ) {
                if (isScanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(19.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Searching your gallery…")
                } else {
                    Text(
                        text = "Find matching photos  →",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            errorMessage?.let {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = it,
                    color = if (scanFinished) FolioMuted else Color(0xFFAA4740),
                    fontSize = 13.sp,
                    lineHeight = 19.sp
                )
            }

            if (isScanning) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Analyzing photos on this device. This may take a little while.",
                    color = FolioMuted,
                    fontSize = 12.sp
                )
            }

            if (scanFinished && matches.isNotEmpty()) {
                Spacer(modifier = Modifier.height(24.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Your discoveries",
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold,
                            color = FolioInk
                        )
                        Text(
                            text = "${matches.size} matching photos found",
                            fontSize = 12.sp,
                            color = FolioMuted
                        )
                    }

                    Surface(
                        color = FolioGreenSoft,
                        shape = RoundedCornerShape(30.dp)
                    ) {
                        Text(
                            text = "COMPLETE",
                            modifier = Modifier.padding(
                                horizontal = 12.dp,
                                vertical = 7.dp
                            ),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = FolioGreen
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(matches) { uri ->
                        AsyncImage(
                            model = uri,
                            contentDescription = "Matching photo",
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedImage = uri },
                            contentScale = ContentScale.Crop
                        )
                    }
                }
            } else if (!scanFinished) {
                Spacer(modifier = Modifier.height(22.dp))
                EmptyState()
            }
        }
    }

    selectedImage?.let { uri ->
        ImageViewer(
            uri = uri,
            onClose = { selectedImage = null },
            onShare = {
                try {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "image/*"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(
                        Intent.createChooser(intent, "Share photo")
                    )
                } catch (_: Exception) {
                    errorMessage = "Unable to share this photo."
                }
            }
        )
    }
}

@Composable
private fun Header() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(42.dp),
            shape = RoundedCornerShape(14.dp),
            color = FolioAccent
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "F",
                    color = Color.White,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.width(11.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "FACE FOLIO",
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.5.sp,
                color = FolioInk
            )
            Text(
                text = "PERSONAL PHOTO FINDER",
                fontSize = 9.sp,
                letterSpacing = 1.1.sp,
                color = FolioMuted
            )
        }

        Surface(
            shape = CircleShape,
            color = FolioGreenSoft
        ) {
            Row(
                modifier = Modifier.padding(
                    horizontal = 10.dp,
                    vertical = 7.dp
                ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(FolioGreen, CircleShape)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "READY",
                    color = FolioGreen,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ReferenceCard(
    bitmap: android.graphics.Bitmap?,
    onCameraClick: () -> Unit,
    onClear: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = FolioWhite
        ),
        elevation = CardDefaults.cardElevation(1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(FolioAccentSoft),
                contentAlignment = Alignment.Center
            ) {
                if (bitmap != null) {
                    androidx.compose.foundation.Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Reference face",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Text(
                        text = "＋",
                        color = FolioAccent,
                        fontSize = 34.sp
                    )
                }
            }

            Spacer(modifier = Modifier.width(15.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (bitmap == null) "Choose a face" else "Reference photo ready",
                    color = FolioInk,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(5.dp))

                Text(
                    text = if (bitmap == null)
                        "Take a clear photo of the person you want to find."
                    else
                        "This photo will be used to search your gallery.",
                    color = FolioMuted,
                    fontSize = 12
