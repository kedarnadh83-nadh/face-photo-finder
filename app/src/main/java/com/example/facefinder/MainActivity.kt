package com.example.facefinder

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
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
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
private val PorcelainCanvas = Color(0xFFF7F6F2)
private val SagePaper = Color(0xFFEBF0EA)
private val SoftCard = Color(0xFFFFFFFF)
private val ForestInk = Color(0xFF1E2B24)
private val MossMuted = Color(0xFF526359)
private val HairlineSage = Color(0xFFD5DDD4)
private val BurnishedCopper = Color(0xFFB5653B)

private val BotanicalLightColors = lightColorScheme(
    primary = BurnishedCopper,
    onPrimary = Color.White,
    background = PorcelainCanvas,
    onBackground = ForestInk,
    surface = SagePaper,
    onSurface = ForestInk,
    outline = HairlineSage
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = BotanicalLightColors) {
                FaceFolioScreen()
            }
        }
    }
}

@Composable
private fun FaceFolioScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember { FaceFinderEngine(context.applicationContext) }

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
    var isScanning by remember { mutableStateOf(false) }
    var statusText by remember {
        mutableStateOf("Capture a quick selfie to search your local archive.")
    }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    val matchedUris = remember { mutableStateListOf<Uri>() }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (!granted) {
            statusText = "Photo access is needed to scan your device folders."
        }
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(requiredPermission)
        }
    }

    val selfieLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap == null) {
            statusText = "Selfie canceled. Ready whenever you are."
            return@rememberLauncherForActivityResult
        }
        if (!hasPermission) {
            permissionLauncher.launch(requiredPermission)
            return@rememberLauncherForActivityResult
        }

        matchedUris.clear()
        isScanning = true
        statusText = "Reading face features offline..."

        scope.launch {
            val reference = withContext(Dispatchers.Default) {
                engine.createReferenceEmbedding(bitmap)
            }
            if (reference == null) {
                isScanning = false
                statusText = "No clear face found in the selfie. Try brighter light."
                return@launch
            }

            statusText = "Scanning device archive in place..."
            withContext(Dispatchers.Default) {
                engine.findMatchingPhotos(reference = reference) { uri ->
                    scope.launch(Dispatchers.Main) {
                        if (!matchedUris.contains(uri)) {
                            matchedUris.add(uri)
                        }
                    }
                }
            }

            isScanning = false
            statusText = if (matchedUris.isEmpty()) {
                "Scan complete. No matching photos found."
            } else {
                "Scan complete. ${matchedUris.size} archive match(es) found."
            }
        }
    }
    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(PorcelainCanvas),
        containerColor = PorcelainCanvas,
        bottomBar = {
            Surface(
                color = PorcelainCanvas,
                tonalElevation = 0.dp,
                shadowElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Button(
                        onClick = {
                            if (!hasPermission) {
                                permissionLauncher.launch(requiredPermission)
                            } else {
                                selfieLauncher.launch(null)
                            }
                        },
                        enabled = !isScanning,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BurnishedCopper,
                            contentColor = Color.White,
                            disabledContainerColor = HairlineSage,
                            disabledContentColor = MossMuted
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Text(
                            text = when {
                                isScanning -> "Scanning Archive..."
                                !hasPermission -> "Grant Photo Access"
                                else -> "Capture Selfie & Find Photos"
                            },
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.3.sp
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(innerPadding)
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "FACE FOLIO",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 2.sp,
                        color = BurnishedCopper
                    )
                    Text(
                        text = "Daylight Archive",
                        fontFamily = FontFamily.Serif,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Medium,
                        color = ForestInk
                    )
                }

                Surface(
                    color = SagePaper,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, HairlineSage)
                ) {
                    Text(
                        text = "OFFLINE",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.2.sp,
                        color = ForestInk,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = SagePaper,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HairlineSage)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = statusText,
                            fontSize = 13.sp,
                            color = ForestInk,
                            modifier = Modifier.weight(1f)
                        )
                        if (matchedUris.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(10.dp))
                            Surface(
                                color = SoftCard,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, HairlineSage)
                            ) {
                                Text(
                                    text = "${matchedUris.size}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BurnishedCopper,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    if (isScanning) {
                        Spacer(modifier = Modifier.height(12.dp))
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape),
                            color = BurnishedCopper,
                            trackColor = HairlineSage
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))

            if (matchedUris.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        color = SoftCard,
                        shape = RoundedCornerShape(22.dp),
                        border = BorderStroke(1.dp, HairlineSage),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 34.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Private On-Device Index",
                                fontFamily = FontFamily.Serif,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Medium,
                                color = ForestInk,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Photos stay untouched in their original folders. Matches open directly inside Face Folio.",
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                color = MossMuted,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(matchedUris, key = { it.toString() }) { uri ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HairlineSage),
                            color = SagePaper,
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clickable { selectedUri = uri }
                        ) {
                            AsyncImage(
                                model = uri,
                                contentDescription = "Matched archive photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }
        }
    }

    val activeUri = selectedUri
    if (activeUri != null) {
        Dialog(
            onDismissRequest = { selectedUri = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PorcelainCanvas)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, HairlineSage),
                    color = SoftCard,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 72.dp)
                ) {
                    AsyncImage(
                        model = activeUri,
                        contentDescription = "Full photo preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp)
                    )
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = { selectedUri = null },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ForestInk),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ForestInk),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Text(text = "CLOSE", fontWeight = FontWeight.SemiBold)
                    }

                    Button(
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "image/*"
                                putExtra(Intent.EXTRA_STREAM, activeUri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(
                                Intent.createChooser(shareIntent, "Share photo")
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BurnishedCopper,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Text(text = "SHARE", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
