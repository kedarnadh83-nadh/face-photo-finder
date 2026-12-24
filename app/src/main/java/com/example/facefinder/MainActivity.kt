package com.example.facefinder

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
private val PaperCanvas = Color(0xFFF7F7F5)
private val CardWhite = Color(0xFFFFFFFF)
private val SoftTile = Color(0xFFF3F3F1)
private val InkBlack = Color(0xFF111111)
private val BodyGray = Color(0xFF555555)
private val MutedGray = Color(0xFF767676)
private val LineGray = Color(0xFFE5E5E2)
private val AccentUnderline = Color(0xFFDCDCD6)
private val DotTint = Color(0xFFDCDCD8)

private val ReferenceLightColors = lightColorScheme(
    primary = InkBlack,
    onPrimary = Color.White,
    background = PaperCanvas,
    onBackground = InkBlack,
    surface = CardWhite,
    onSurface = InkBlack,
    outline = LineGray
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = ReferenceLightColors) {
                FaceFolioReferenceScreen()
            }
        }
    }
}

@Composable
private fun FaceFolioReferenceScreen() {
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
    var scannedCount by remember { mutableIntStateOf(0) }
    var selfiePreview by remember { mutableStateOf<Bitmap?>(null) }
    var scanMessage by remember { mutableStateOf<String?>(null) }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var showAllMatches by remember { mutableStateOf(false) }
    val matchedUris = remember { mutableStateListOf<Uri>() }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(requiredPermission)
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission && scannedCount == 0) {
            val count = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.query(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        arrayOf(MediaStore.Images.Media._ID),
                        null,
                        null,
                        null
                    )?.use { it.count } ?: 0
                }.getOrDefault(0)
            }
            scannedCount = count
        }
    }

    val selfieLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap == null) return@rememberLauncherForActivityResult
        if (!hasPermission) {
            permissionLauncher.launch(requiredPermission)
            return@rememberLauncherForActivityResult
        }

        selfiePreview = bitmap
        matchedUris.clear()
        isScanning = true
        scanMessage = "Scanning your gallery..."

        scope.launch {
            val total = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.query(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        arrayOf(MediaStore.Images.Media._ID),
                        null,
                        null,
                        null
                    )?.use { it.count } ?: 0
                }.getOrDefault(0)
            }
            if (total > 0) {
                scannedCount = total
            }

            val reference = withContext(Dispatchers.Default) {
                engine.createReferenceEmbedding(bitmap)
            }
            if (reference == null) {
                isScanning = false
                scanMessage = "No clear face found. Try brighter light."
                return@launch
            }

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
            scanMessage = if (matchedUris.isEmpty()) {
                "No matching photos found yet."
            } else {
                null
            }
        }
    }

    val startSelfieScan = {
        if (!hasPermission) {
            permissionLauncher.launch(requiredPermission)
        } else {
            selfieLauncher.launch(null)
        }
    }

    val formattedScanned = remember(scannedCount) {
        NumberFormat.getIntegerInstance(Locale.US).format(scannedCount)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PaperCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(modifier = Modifier.size(36.dp)) {
                Surface(
                    color = InkBlack,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .size(34.dp)
                        .align(Alignment.BottomStart)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        FaceScanGlyph(color = Color.White, size = 20.dp)
                    }
                }
                SparkleGlyph(
                    color = InkBlack,
                    modifier = Modifier
                        .size(9.dp)
                        .align(Alignment.TopEnd)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "Face Folio",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                color = InkBlack
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Box(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth(0.9f)) {
                Box {
                    Canvas(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 4.dp, bottom = 3.dp)
                            .width(116.dp)
                            .height(8.dp)
                    ) {
                        drawLine(
                            color = AccentUnderline,
                            start = Offset(0f, size.height * 0.7f),
                            end = Offset(size.width, size.height * 0.25f),
                            strokeWidth = 6.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    Text(
                        text = buildAnnotatedString {
                            append("Find Your ")
                            withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                                append("Photos")
                            }
                        },
                        fontFamily = FontFamily.Serif,
                        fontSize = 37.sp,
                        lineHeight = 40.sp,
                        color = InkBlack
                    )
                }
                Text(
                    text = "With Face Folio.",
                    fontFamily = FontFamily.Serif,
                    fontSize = 37.sp,
                    lineHeight = 40.sp,
                    color = InkBlack
                )
            }

            SparkleGlyph(
                color = InkBlack,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 6.dp, end = 4.dp)
                    .size(22.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(modifier = Modifier.fillMaxWidth()) {
            DotMatrixAccent(
                color = DotTint,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(56.dp)
                    .height(42.dp)
            )
            Text(
                text = "AI-powered personal face photo finder that scans your gallery and brings every photo of you together in seconds.",
                fontSize = 14.sp,
                lineHeight = 19.sp,
                color = BodyGray,
                modifier = Modifier.fillMaxWidth(0.86f)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))

        Surface(
            color = CardWhite,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, LineGray),
            shadowElevation = 3.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(186.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(0.46f)
                        .fillMaxHeight()
                        .background(Color(0xFFE7E4DF))
                        .clickable(enabled = !isScanning) { startSelfieScan() }
                ) {
                    val preview = selfiePreview
                    if (preview != null) {
                        Image(
                            bitmap = preview.asImageBitmap(),
                            contentDescription = "Your selfie",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            FaceScanGlyph(color = Color(0xFF6B6862), size = 46.dp)
                        }
                    }

                    Surface(
                        color = Color(0xB8161616),
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FaceScanGlyph(color = Color.White, size = 13.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "You",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "✓",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(0.54f)
                        .fillMaxHeight()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "Face Scan",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = InkBlack
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "Smart AI matches your face across thousands of photos.",
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp,
                            color = BodyGray
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = SoftTile,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                FaceScanGlyph(color = InkBlack, size = 15.dp)
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "On-device AI",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = InkBlack,
                                    maxLines = 1
                                )
                            }
                        }

                        Surface(
                            color = SoftTile,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                FaceScanGlyph(color = InkBlack, size = 15.dp)
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "Private & fast",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = InkBlack,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Surface(
                        color = if (isScanning) MutedGray else InkBlack,
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .clickable(enabled = !isScanning) { startSelfieScan() }
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                start = 14.dp,
                                end = 5.dp,
                                top = 5.dp,
                                bottom = 5.dp
                            ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isScanning) "Scanning..." else "Take Selfie",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                color = Color.White,
                                shape = CircleShape,
                                modifier = Modifier.size(22.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "→",
                                        color = InkBlack,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (isScanning) {
            Spacer(modifier = Modifier.height(10.dp))
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape),
                color = InkBlack,
                trackColor = LineGray
            )
        } else if (scanMessage != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = scanMessage ?: "",
                fontSize = 12.sp,
                color = BodyGray
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = "Your Photos Found",
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = InkBlack
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "${matchedUris.size}",
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MutedGray
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(216.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BentoPhotoTile(
                uri = matchedUris.getOrNull(0),
                onClick = { matchedUris.getOrNull(0)?.let { selectedUri = it } },
                modifier = Modifier
                    .weight(0.45f)
                    .fillMaxHeight()
            )

            Column(
                modifier = Modifier
                    .weight(0.55f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BentoPhotoTile(
                        uri = matchedUris.getOrNull(1),
                        onClick = { matchedUris.getOrNull(1)?.let { selectedUri = it } },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    BentoPhotoTile(
                        uri = matchedUris.getOrNull(2),
                        onClick = { matchedUris.getOrNull(2)?.let { selectedUri = it } },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BentoPhotoTile(
                        uri = matchedUris.getOrNull(3),
                        onClick = { matchedUris.getOrNull(3)?.let { selectedUri = it } },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    BentoPhotoTile(
                        uri = matchedUris.getOrNull(4),
                        onClick = { matchedUris.getOrNull(4)?.let { selectedUri = it } },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatCard(
                value = formattedScanned,
                label = "Photos Scanned",
                icon = { GalleryGlyph(color = InkBlack, size = 18.dp) },
                modifier = Modifier.weight(1f)
            )
            StatCard(
                value = "${matchedUris.size}",
                label = "Photos of You",
                icon = { SmileGlyph(color = InkBlack, size = 18.dp) },
                modifier = Modifier.weight(1f)
            )
            StatCard(
                value = "100%",
                label = "Private On-Device",
                icon = { ShieldCheckGlyph(color = InkBlack, size = 18.dp) },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Surface(
            color = CardWhite,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, LineGray),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clickable {
                    if (matchedUris.isNotEmpty()) {
                        showAllMatches = true
                    } else {
                        startSelfieScan()
                    }
                }
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FaceScanGlyph(color = InkBlack, size = 18.dp)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "View My Photos",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = InkBlack
                )
                Spacer(modifier = Modifier.width(10.dp))
                Surface(
                    color = SoftTile,
                    shape = CircleShape,
                    modifier = Modifier.size(22.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "→",
                            color = InkBlack,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            LockGlyph(color = MutedGray, size = 12.dp)
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = "Your photos never leave your device.",
                fontSize = 11.5.sp,
                color = MutedGray
            )
        }
    }
    if (showAllMatches) {
        Dialog(
            onDismissRequest = { showAllMatches = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(PaperCanvas)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Your Photos (${matchedUris.size})",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = InkBlack
                    )
                    OutlinedButton(
                        onClick = { showAllMatches = false },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, LineGray)
                    ) {
                        Text("Close", color = InkBlack, fontSize = 12.sp)
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(matchedUris, key = { it.toString() }) { uri ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, LineGray),
                            color = CardWhite,
                            modifier = Modifier
                                .aspectRatio(0.82f)
                                .clickable { selectedUri = uri }
                        ) {
                            AsyncImage(
                                model = uri,
                                contentDescription = "Matched photo",
                                contentScale = ContentScale.Crop,
                                alignment = Alignment.TopCenter,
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
                    .background(PaperCanvas)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(16.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, LineGray),
                    color = CardWhite,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 70.dp)
                ) {
                    AsyncImage(
                        model = activeUri,
                        contentDescription = "Fullscreen photo",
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
                        border = BorderStroke(1.dp, LineGray),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = CardWhite,
                            contentColor = InkBlack
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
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
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = InkBlack,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Text(text = "Share", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
@Composable
private fun BentoPhotoTile(
    uri: Uri?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFEBEBE7),
        border = BorderStroke(1.dp, LineGray),
        modifier = modifier.clickable(enabled = uri != null, onClick = onClick)
    ) {
        if (uri != null) {
            AsyncImage(
                model = uri,
                contentDescription = "Matched photo",
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun StatCard(
    value: String,
    label: String,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = CardWhite,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, LineGray),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            icon()
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = InkBlack,
                maxLines = 1
            )
            Text(
                text = label,
                fontSize = 10.sp,
                color = MutedGray,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DotMatrixAccent(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val cols = 6
        val rows = 4
        val dx = size.width / (cols - 1).coerceAtLeast(1)
        val dy = size.height / (rows - 1).coerceAtLeast(1)
        val r = 1.25.dp.toPx()
        for (row in 0 until rows) {
            for (col in 0 until cols) {
                drawCircle(
                    color = color,
                    radius = r,
                    center = Offset(col * dx, row * dy)
                )
            }
        }
    }
}

@Composable
private fun FaceScanGlyph(color: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.085f).coerceAtLeast(1.2f)
        val c = w * 0.24f
        drawLine(color, Offset(0f, c), Offset(0f, 0f), s, StrokeCap.Round)
        drawLine(color, Offset(0f, 0f), Offset(c, 0f), s, StrokeCap.Round)
        drawLine(color, Offset(w - c, 0f), Offset(w, 0f), s, StrokeCap.Round)
        drawLine(color, Offset(w, 0f), Offset(w, c), s, StrokeCap.Round)
        drawLine(color, Offset(0f, h - c), Offset(0f, h), s, StrokeCap.Round)
        drawLine(color, Offset(0f, h), Offset(c, h), s, StrokeCap.Round)
        drawLine(color, Offset(w - c, h), Offset(w, h), s, StrokeCap.Round)
        drawLine(color, Offset(w, h - c), Offset(w, h), s, StrokeCap.Round)
        drawCircle(color, radius = w * 0.28f, style = Stroke(width = s))
        drawCircle(color, radius = s * 0.6f, center = Offset(w * 0.41f, h * 0.45f))
        drawCircle(color, radius = s * 0.6f, center = Offset(w * 0.59f, h * 0.45f))
        drawArc(
            color = color,
            startAngle = 25f,
            sweepAngle = 130f,
            useCenter = false,
            topLeft = Offset(w * 0.36f, h * 0.44f),
            size = Size(w * 0.28f, h * 0.2f),
            style = Stroke(width = s, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun SparkleGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val main = Path().apply {
            moveTo(w * 0.42f, h * 0.1f)
            quadraticBezierTo(w * 0.46f, h * 0.52f, w * 0.78f, h * 0.56f)
            quadraticBezierTo(w * 0.46f, h * 0.6f, w * 0.42f, h * 0.96f)
            quadraticBezierTo(w * 0.38f, h * 0.6f, w * 0.06f, h * 0.56f)
            quadraticBezierTo(w * 0.38f, h * 0.52f, w * 0.42f, h * 0.1f)
            close()
        }
        drawPath(main, color = color)
        drawCircle(color = color, radius = w * 0.09f, center = Offset(w * 0.82f, h * 0.2f))
    }
}

@Composable
private fun GalleryGlyph(color: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.08f).coerceAtLeast(1.2f)
        drawRoundRect(
            color = color,
            topLeft = Offset(s, s),
            size = Size(w - s * 2, h - s * 2),
            cornerRadius = CornerRadius(w * 0.16f, w * 0.16f),
            style = Stroke(width = s)
        )
        drawCircle(color = color, radius = w * 0.09f, center = Offset(w * 0.34f, h * 0.36f))
        val hills = Path().apply {
            moveTo(w * 0.16f, h * 0.78f)
            lineTo(w * 0.44f, h * 0.52f)
            lineTo(w * 0.64f, h * 0.7f)
            lineTo(w * 0.76f, h * 0.58f)
            lineTo(w * 0.86f, h * 0.78f)
        }
        drawPath(hills, color = color, style = Stroke(width = s, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun SmileGlyph(color: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.08f).coerceAtLeast(1.2f)
        drawCircle(color = color, radius = w * 0.42f, style = Stroke(width = s))
        drawCircle(color = color, radius = s * 0.75f, center = Offset(w * 0.37f, h * 0.42f))
        drawCircle(color = color, radius = s * 0.75f, center = Offset(w * 0.63f, h * 0.42f))
        drawArc(
            color = color,
            startAngle = 20f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(w * 0.3f, h * 0.42f),
            size = Size(w * 0.4f, h * 0.26f),
            style = Stroke(width = s, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun ShieldCheckGlyph(color: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.08f).coerceAtLeast(1.2f)
        val shield = Path().apply {
            moveTo(w * 0.5f, h * 0.08f)
            lineTo(w * 0.86f, h * 0.22f)
            lineTo(w * 0.86f, h * 0.52f)
            quadraticBezierTo(w * 0.86f, h * 0.8f, w * 0.5f, h * 0.94f)
            quadraticBezierTo(w * 0.14f, h * 0.8f, w * 0.14f, h * 0.52f)
            lineTo(w * 0.14f, h * 0.22f)
            close()
        }
        drawPath(shield, color = color, style = Stroke(width = s, join = StrokeJoin.Round))
        val check = Path().apply {
            moveTo(w * 0.34f, h * 0.52f)
            lineTo(w * 0.46f, h * 0.64f)
            lineTo(w * 0.68f, h * 0.4f)
        }
        drawPath(check, color = color, style = Stroke(width = s, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun LockGlyph(color: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val s = (w * 0.09f).coerceAtLeast(1f)
        drawArc(
            color = color,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(w * 0.28f, h * 0.12f),
            size = Size(w * 0.44f, h * 0.42f),
            style = Stroke(width = s, cap = StrokeCap.Round)
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.18f, h * 0.42f),
            size = Size(w * 0.64f, h * 0.48f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
            style = Stroke(width = s)
        )
    }
}
