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
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.grid.itemsIndexed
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val PearlCanvas = Color(0xFFFAF9F6)
private val GalleryCard = Color(0xFFFFFFFF)
private val MistSurface = Color(0xFFEDF2F2)
private val CharcoalInk = Color(0xFF14191D)
private val MutedSlate = Color(0xFF5C6770)
private val Hairline = Color(0xFFE3E7E8)
private val DeepTeal = Color(0xFF0D6E6E)
private val SoftTealWash = Color(0xFFE2F1F0)
private val SignalGreen = Color(0xFF16A34A)

private val PearlStudioColors = lightColorScheme(
    primary = DeepTeal,
    onPrimary = Color.White,
    background = PearlCanvas,
    onBackground = CharcoalInk,
    surface = GalleryCard,
    onSurface = CharcoalInk,
    outline = Hairline
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = PearlStudioColors) {
                FaceFolioStudioScreen()
            }
        }
    }
}

@Composable
private fun FaceFolioStudioScreen() {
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
    var reverseOrder by remember { mutableStateOf(false) }
    var selfiePreview by remember { mutableStateOf<Bitmap?>(null) }
    var statusTitle by remember { mutableStateOf("Reference face needed") }
    var statusDetail by remember {
        mutableStateOf("Capture a front-facing selfie to match photos.")
    }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    val matchedUris = remember { mutableStateListOf<Uri>() }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (!granted) {
            statusTitle = "Permission required"
            statusDetail = "Allow photo access so Face Folio can search matches."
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
            statusTitle = "Capture skipped"
            statusDetail = "Tap New Scan whenever you are ready."
            return@rememberLauncherForActivityResult
        }
        if (!hasPermission) {
            permissionLauncher.launch(requiredPermission)
            return@rememberLauncherForActivityResult
        }

        selfiePreview = bitmap
        matchedUris.clear()
        isScanning = true
        statusTitle = "Mapping facial features"
        statusDetail = "Building reference vector from your selfie..."

        scope.launch {
            val reference = withContext(Dispatchers.Default) {
                engine.createReferenceEmbedding(bitmap)
            }
            if (reference == null) {
                isScanning = false
                statusTitle = "Face not clear"
                statusDetail = "Retake in even light looking straight ahead."
                return@launch
            }

            statusTitle = "Matching photos"
            statusDetail = "Checking photo library for matching faces..."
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
            if (matchedUris.isEmpty()) {
                statusTitle = "No matches found"
                statusDetail = "Try another selfie angle or brighter lighting."
            } else {
                statusTitle = "${matchedUris.size} matches ready"
                statusDetail = "Tap any frame to inspect or share."
            }
        }
    }

    val displayedUris = if (reverseOrder) matchedUris.reversed() else matchedUris.toList()

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(PearlCanvas),
        containerColor = PearlCanvas,
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = GalleryCard,
                    border = BorderStroke(1.dp, Hairline),
                    shadowElevation = 10.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    isScanning -> "Scanning..."
                                    matchedUris.isEmpty() -> "No active set"
                                    else -> "${matchedUris.size} photos"
                                },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CharcoalInk
                            )
                            Text(
                                text = "In-app viewer",
                                fontSize = 11.sp,
                                color = MutedSlate
                            )
                        }

                        Button(
                            onClick = {
                                if (!hasPermission) {
                                    permissionLauncher.launch(requiredPermission)
                                } else {
                                    selfieLauncher.launch(null)
                                }
                            },
                            enabled = !isScanning,
                            shape = RoundedCornerShape(22.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DeepTeal,
                                contentColor = Color.White,
                                disabledContainerColor = MistSurface,
                                disabledContentColor = MutedSlate
                            ),
                            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 13.dp)
                        ) {
                            Text(
                                text = when {
                                    isScanning -> "Working"
                                    !hasPermission -> "Allow Access"
                                    selfiePreview == null -> "New Scan"
                                    else -> "Rescan"
                                },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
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
                .padding(horizontal = 18.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = DeepTeal,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "F",
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Face Folio",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        color = CharcoalInk
                    )
                }

                Surface(
                    color = SoftTealWash,
                    shape = CircleShape
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (isScanning) DeepTeal else SignalGreen)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isScanning) "SCANNING" else "ACTIVE",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.9.sp,
                            color = DeepTeal
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Surface(
                color = GalleryCard,
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, Hairline),
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = SoftTealWash,
                            border = BorderStroke(1.dp, Hairline),
                            modifier = Modifier.size(62.dp)
                        ) {
                            val refBitmap = selfiePreview
                            if (refBitmap != null) {
                                Image(
                                    bitmap = refBitmap.asImageBitmap(),
                                    contentDescription = "Reference selfie",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "ID",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = DeepTeal
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = statusTitle,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CharcoalInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = statusDetail,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = MutedSlate,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (isScanning) {
                        Spacer(modifier = Modifier.height(12.dp))
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape),
                            color = DeepTeal,
                            trackColor = SoftTealWash
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (displayedUris.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "MATCHED FRAMES",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp,
                        color = MutedSlate
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            color = if (!reverseOrder) DeepTeal else MistSurface,
                            shape = CircleShape,
                            modifier = Modifier.clickable { reverseOrder = false }
                        ) {
                            Text(
                                text = "Newest",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (!reverseOrder) Color.White else CharcoalInk,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                            )
                        }
                        Surface(
                            color = if (reverseOrder) DeepTeal else MistSurface,
                            shape = CircleShape,
                            modifier = Modifier.clickable { reverseOrder = true }
                        ) {
                            Text(
                                text = "Oldest",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (reverseOrder) Color.White else CharcoalInk,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(
                        items = displayedUris,
                        key = { _, uri -> uri.toString() }
                    ) { index, uri ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Hairline),
                            color = GalleryCard,
                            modifier = Modifier
                                .aspectRatio(0.8f)
                                .clickable { selectedUri = uri }
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                AsyncImage(
                                    model = uri,
                                    contentDescription = "Matched photo",
                                    contentScale = ContentScale.Crop,
                                    alignment = Alignment.TopCenter,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Surface(
                                    color = Color(0xB314191D),
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(6.dp)
                                ) {
                                    Text(
                                        text = "${index + 1}",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            repeat(3) {
                                Surface(
                                    color = MistSurface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, Hairline),
                                    modifier = Modifier
                                        .width(64.dp)
                                        .height(80.dp)
                                ) {}
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Matched frames appear here",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CharcoalInk
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tap New Scan in the dock below to start.",
                            fontSize = 12.sp,
                            color = MutedSlate
                        )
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
                    .background(PearlCanvas)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, Hairline),
                    shadowElevation = 4.dp,
                    color = GalleryCard,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 74.dp)
                ) {
                    AsyncImage(
                        model = activeUri,
                        contentDescription = "Full photo viewer",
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
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, Hairline),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = GalleryCard,
                            contentColor = CharcoalInk
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Text(text = "Close", fontWeight = FontWeight.SemiBold)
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
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DeepTeal,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Text(text = "Share", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

