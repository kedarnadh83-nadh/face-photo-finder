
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private object FolioPalette {
    val Background = Color(0xFFF7F5EF)
    val White = Color(0xFFFFFFFF)
    val Surface = Color(0xFFEDEAE1)
    val Border = Color(0xFFE6E1D7)

    val Ink = Color(0xFF252A25)
    val Secondary = Color(0xFF777970)
    val Muted = Color(0xFFA3A398)

    val Green = Color(0xFF354A3D)
    val GreenLight = Color(0xFFE6EDE5)

    val Gold = Color(0xFFB89A68)
    val GoldLight = Color(0xFFF1E9D9)

    val Terracotta = Color(0xFFB86C50)
    val Error = Color(0xFFA64646)
    val ErrorLight = Color(0xFFF8E9E7)
}

private val FaceFolioScheme = lightColorScheme(
    primary = FolioPalette.Green,
    onPrimary = Color.White,
    primaryContainer = FolioPalette.GreenLight,
    onPrimaryContainer = FolioPalette.Green,
    secondary = FolioPalette.Gold,
    background = FolioPalette.Background,
    onBackground = FolioPalette.Ink,
    surface = FolioPalette.White,
    onSurface = FolioPalette.Ink,
    surfaceVariant = FolioPalette.Surface,
    onSurfaceVariant = FolioPalette.Secondary,
    outline = FolioPalette.Border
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
                android.graphics.Color.rgb(247, 245, 239),
                android.graphics.Color.rgb(247, 245, 239)
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.rgb(247, 245, 239),
                android.graphics.Color.rgb(247, 245, 239)
            )
        )

        setContent {
            MaterialTheme(colorScheme = FaceFolioScheme) {
                FaceFolioScreen()
            }
        }
    }
}

@Composable
private fun FaceFolioScreen() {

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val engine = remember(context) {
        FaceFinderEngine(context.applicationContext)
    }

    val requiredPermission = remember {
        if (Build.VERSION.SDK_INT >= 33) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                requiredPermission
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val matchedUris = remember {
        mutableStateListOf<Uri>()
    }

    var selfiePreview by remember {
        mutableStateOf<Bitmap?>(null)
    }

    var lastReference by remember {
        mutableStateOf<FloatArray?>(null)
    }

    var selectedThreshold by remember {
        mutableFloatStateOf(0.62f)
    }

    var isScanning by remember {
        mutableStateOf(false)
    }

    var hasCompletedScan by remember {
        mutableStateOf(false)
    }

    var statusTitle by remember {
        mutableStateOf("Your memories await")
    }

    var statusDetail by remember {
        mutableStateOf(
            "Take a selfie and discover the photos you appear in."
        )
    }

    var isErrorStatus by remember {
        mutableStateOf(false)
    }

    var activeScanJob by remember {
        mutableStateOf<Job?>(null)
    }

    var viewerIndex by remember {
        mutableIntStateOf(-1)
    }

    fun startGalleryScan(
        reference: FloatArray,
        threshold: Float
    ) {

        activeScanJob?.cancel()

        matchedUris.clear()
        viewerIndex = -1

        isScanning = true
        hasCompletedScan = false
        isErrorStatus = false

        statusTitle = "Searching your memories"
        statusDetail = "Face Folio is matching faces locally on your device."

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

                                    statusTitle =
                                        "${matchedUris.size} photos discovered"
                                }
                            }
                        }
                    )
                }

                isScanning = false
                hasCompletedScan = true

                if (matchedUris.isEmpty()) {

                    statusTitle = "No matches found"
                    statusDetail =
                        "Try Broad matching or capture another selfie."

                } else {

                    statusTitle =
                        "${matchedUris.size} memories discovered"

                    statusDetail =
                        "Your matching photos are ready to explore."
                }

            } catch (e: Exception) {

                isScanning = false
                hasCompletedScan = true
                isErrorStatus = true

                statusTitle = "Something went wrong"
                statusDetail =
                    "Please check photo permissions and try again."
            }
        }
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->

            hasPermission = granted

            if (granted) {

                isErrorStatus = false
                statusTitle = "Your memories await"
                statusDetail =
                    "Take a selfie and discover the photos you appear in."

            } else {

                isErrorStatus = true
                statusTitle = "Photo access required"
                statusDetail =
                    "Allow photo access to search your local gallery."
            }
        }

    val selfieLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.TakePicturePreview()
        ) { bitmap ->

            if (bitmap != null) {

                selfiePreview = bitmap
                isScanning = true
                hasCompletedScan = false

                statusTitle = "Preparing your reference"
                statusDetail =
                    "Detecting your face before searching your photos."

                scope.launch {

                    try {

                        val reference = withContext(Dispatchers.Default) {
                            engine.createReferenceEmbedding(bitmap)
                        }

                        if (reference == null) {

                            isScanning = false
                            isErrorStatus = true

                            statusTitle = "Face not detected"
                            statusDetail =
                                "Try another selfie with your face clearly visible."

                        } else {

                            lastReference = reference

                            startGalleryScan(
                                reference,
                                selectedThreshold
                            )
                        }

                    } catch (e: Exception) {

                        isScanning = false
                        isErrorStatus = true

                        statusTitle = "Unable to process selfie"
                        statusDetail =
                            "Please try capturing another photo."
                    }
                }

            } else {

                statusTitle = "Capture cancelled"
                statusDetail = "You can take a selfie whenever you're ready."
            }
        }

    LaunchedEffect(Unit) {

        if (!hasPermission) {
            permissionLauncher.launch(requiredPermission)
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier
            .fillMaxSize()
            .background(FolioPalette.Background)
            .statusBarsPadding(),

        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 12.dp,
            bottom = 35.dp
        ),

        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)

    ) {

        item(span = { GridItemSpan(maxLineSpan) }) {

            FolioHeader()
        }

        item(span = { GridItemSpan(maxLineSpan) }) {

            Spacer(Modifier.height(10.dp))

            HeroSection()
        }

        item(span = { GridItemSpan(maxLineSpan) }) {

            Spacer(Modifier.height(8.dp))

            CaptureCard(
                selfie = selfiePreview,
                onCapture = {

                    if (hasPermission) {
                        selfieLauncher.launch(null)
                    } else {
                        permissionLauncher.launch(requiredPermission)
                    }
                }
            )
        }

        item(span = { GridItemSpan(maxLineSpan) }) {

            if (lastReference != null) {

                SensitivitySection(
                    selected = selectedThreshold,
                    onSelected = {
                        selectedThreshold = it
                    },
                    enabled = !isScanning
                )
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {

            if (lastReference != null) {

                Button(
                    onClick = {
                        startGalleryScan(
                            lastReference!!,
                            selectedThreshold
                        )
                    },
                    enabled = !isScanning && hasPermission,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FolioPalette.Green,
                        disabledContainerColor = FolioPalette.Green.copy(
                            alpha = 0.45f
                        )
                    )
                ) {

                    Text(
                        "↻   Search Again",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(Modifier.height(8.dp))
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {

            StatusCard(
                title = statusTitle,
                detail = statusDetail,
                scanning = isScanning,
                error = isErrorStatus,
                matchCount = matchedUris.size
            )
        }

        item(span = { GridItemSpan(maxLineSpan) }) {

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {

                Column {

                    Text(
                        "Your collection",
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        color = FolioPalette.Ink
                    )

                    Text(
                        "MATCHED PHOTOGRAPHS",
                        fontSize = 10.sp,
                        letterSpacing = 1.5.sp,
                        color = FolioPalette.Secondary
                    )
                }

                if (matchedUris.isNotEmpty()) {

                    Surface(
                        shape = RoundedCornerShape(30.dp),
                        color = FolioPalette.GreenLight
                    ) {

                        Text(
                            "${matchedUris.size} FOUND",
                            modifier = Modifier.padding(
                                horizontal = 12.dp,
                                vertical = 7.dp
                            ),
                            color = FolioPalette.Green,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        if (matchedUris.isEmpty()) {

            item(span = { GridItemSpan(maxLineSpan) }) {

                EmptyCollection(
                    scanning = isScanning,
                    completed = hasCompletedScan
                )
            }

        } else {

            itemsIndexed(matchedUris) { index, uri ->

                PhotoTile(
                    uri = uri,
                    onClick = {
                        viewerIndex = index
                    }
                )
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {

            Spacer(Modifier.height(15.dp))

            PrivacyFooter()
        }
    }

    if (viewerIndex in matchedUris.indices) {

        val selectedUri = matchedUris[viewerIndex]

        Dialog(
            onDismissRequest = {
                viewerIndex = -1
            },
            properties = DialogProperties(
                usePlatformDefaultWidth = false
            )
        ) {

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF111411))
                    .navigationBarsPadding()
                    .statusBarsPadding()
            ) {

                AsyncImage(
                    model = selectedUri,
                    contentDescription = "Selected matching photograph",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 95.dp),
                    contentScale = ContentScale.Fit
                )

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {

                    Button(
                        onClick = {

                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "image/*"
                                putExtra(Intent.EXTRA_STREAM, selectedUri)
                                addFlags(
                                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                                )
                            }

                            context.startActivity(
                                Intent.createChooser(
                                    intent,
                                    "Share photograph"
                                )
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FolioPalette.Gold
                        ),
                        shape = RoundedCornerShape(15.dp)
                    ) {

                        Text(
                            "↗   SHARE",
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            viewerIndex = -1
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        shape = RoundedCornerShape(15.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = Color.White
                        )
                    ) {

                        Text("CLOSE")
                    }
                }
            }
        }
    }
}

@Composable
private fun FolioHeader() {

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {

        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(FolioPalette.Green),
            contentAlignment = Alignment.Center
        ) {

            Text(
                "F",
                color = FolioPalette.Gold,
                fontSize = 29.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {

            Text(
                "FACE FOLIO",
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.3.sp,
                color = FolioPalette.Ink
            )

            Text(
                "YOUR PERSONAL PHOTO LIBRARY",
                fontSize = 9.sp,
                letterSpacing = 1.1.sp,
                color = FolioPalette.Secondary
            )
        }

        Surface(
            shape = CircleShape,
            color = FolioPalette.GreenLight
        ) {

            Text(
                "●  OFFLINE",
                modifier = Modifier.padding(
                    horizontal = 11.dp,
                    vertical = 8.dp
                ),
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = FolioPalette.Green
            )
        }
    }
}

@Composable
private fun HeroSection() {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 20.dp)
    ) {

        Text(
            "YOUR PHOTOS, RECONNECTED",
            fontSize = 10.sp,
            letterSpacing = 2.sp,
            fontWeight = FontWeight.Bold,
            color = FolioPalette.Terracotta
        )

        Spacer(Modifier.height(12.dp))

        Text(
            "Find every face.",
            fontSize = 36.sp,
            lineHeight = 42.sp,
            fontWeight = FontWeight.ExtraBold,
            color = FolioPalette.Ink
        )

        Text(
            "Find every memory.",
            fontSize = 29.sp,
            lineHeight = 36.sp,
            fontWeight = FontWeight.Normal,
            color = FolioPalette.Green
        )

        Spacer(Modifier.height(12.dp))

        Text(
            "One selfie. Every moment. Discover photographs " +
                "of a person across your personal collection.",
            fontSize = 14.sp,
            lineHeight = 22.sp,
            color = FolioPalette.Secondary
        )

        Spacer(Modifier.height(18.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {

            FeatureTag("PRIVATE")
            FeatureTag("ON-DEVICE")
            FeatureTag("NO CLOUD")
        }
    }
}

@Composable
private fun FeatureTag(text: String) {

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = FolioPalette.White
    ) {

        Text(
            text,
            modifier = Modifier.padding(
                horizontal = 10.dp,
                vertical = 7.dp
            ),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            color = FolioPalette.Green
        )
    }
}

@Composable
private fun CaptureCard(
    selfie: Bitmap?,
    onCapture: () -> Unit
) {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(25.dp))
            .background(FolioPalette.White)
            .padding(17.dp)
    ) {

        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {

            Column(
                modifier = Modifier.weight(1f)
            ) {

                Text(
                    "01 — REFERENCE PHOTO",
                    fontSize = 9.sp,
                    letterSpacing = 1.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = FolioPalette.Terracotta
                )

                Spacer(Modifier.height(5.dp))

                Text(
                    "Start with a selfie",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = FolioPalette.Ink
                )
            }

            Surface(
                shape = CircleShape,
                color = FolioPalette.GoldLight
            ) {

                Text(
                    "01",
                    modifier = Modifier.padding(12.dp),
                    color = FolioPalette.Gold,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(FolioPalette.Background),
            contentAlignment = Alignment.Center
        ) {

            if (selfie != null) {

                Image(
                    bitmap = selfie.asImageBitmap(),
                    contentDescription = "Reference selfie",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )

            } else {

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {

                    Text(
                        "◎",
                        fontSize = 55.sp,
                        color = FolioPalette.Gold
                    )

                    Spacer(Modifier.height(7.dp))

                    Text(
                        "Your reference image",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = FolioPalette.Ink
                    )

                    Text(
                        "A clear, front-facing selfie works best",
                        fontSize = 11.sp,
                        color = FolioPalette.Secondary
                    )
                }
            }
        }

        Spacer(Modifier.height(15.dp))

        Button(
            onClick = onCapture,
            modifier = Modifier
                .fillMaxWidth()
                .height(55.dp),
            shape = RoundedCornerShape(15.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = FolioPalette.Green
            )
        ) {

            Text(
                "◎   ${if (selfie == null) "Capture a Selfie" else "Take Another Selfie"}",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(9.dp))

        Text(
            "Your original photographs stay exactly where they are.",
            modifier = Modifier.fillMaxWidth(),
            fontSize = 10.sp,
            color = FolioPalette.Secondary,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SensitivitySection(
    selected: Float,
    onSelected: (Float) -> Unit,
    enabled: Boolean
) {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 22.dp, bottom = 8.dp)
    ) {

        Text(
            "MATCHING PREFERENCE",
            fontSize = 10.sp,
            letterSpacing = 1.5.sp,
            fontWeight = FontWeight.Bold,
            color = FolioPalette.Secondary
        )

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {

            ThresholdPresets.forEach { preset ->

                val isSelected = selected == preset.value

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(enabled = enabled) {
                            onSelected(preset.value)
                        },
                    shape = RoundedCornerShape(13.dp),
                    color = if (isSelected) {
                        FolioPalette.Green
                    } else {
                        FolioPalette.White
                    }
                ) {

                    Column(
                        modifier = Modifier.padding(
                            horizontal = 5.dp,
                            vertical = 12.dp
                        ),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {

                        Text(
                            preset.label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) {
                                Color.White
                            } else {
                                FolioPalette.Ink
                            }
                        )

                        Spacer(Modifier.height(3.dp))

                        Text(
                            "%.2f".format(preset.value),
                            fontSize = 10.sp,
                            color = if (isSelected) {
                                Color.White.copy(alpha = 0.75f)
                            } else {
                                FolioPalette.Secondary
                            }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Text(
            "Broad finds more possible matches. Strict requires a closer match.",
            fontSize = 11.sp,
            lineHeight = 16.sp,
            color = FolioPalette.Secondary
        )
    }
}

@Composable
private fun StatusCard(
    title: String,
    detail: String,
    scanning: Boolean,
    error: Boolean,
    matchCount: Int
) {

    val containerColor = when {
        error -> FolioPalette.ErrorLight
        scanning -> FolioPalette.GoldLight
        else -> FolioPalette.GreenLight
    }

    val foreground = when {
        error -> FolioPalette.Error
        scanning -> FolioPalette.Terracotta
        else -> FolioPalette.Green
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(containerColor)
            .padding(16.dp)
    ) {

        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(FolioPalette.White),
                contentAlignment = Alignment.Center
            ) {

                if (scanning) {

                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = foreground,
                        strokeWidth = 2.dp
                    )

                } else {

                    Text(
                        if (error) "!" else "✓",
                        color = foreground,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(Modifier.width(11.dp))

            Column(
                modifier = Modifier.weight(1f)
            ) {

                Text(
                    title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = foreground
                )

                Text(
                    detail,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = FolioPalette.Secondary
                )
            }

            if (matchCount > 0) {

                Text(
                    "$matchCount",
                    fontSize = 23.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = foreground
                )
            }
        }

        if (scanning) {

            Spacer(Modifier.height(13.dp))

            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape),
                color = FolioPalette.Terracotta,
                trackColor = FolioPalette.White
            )
        }
    }
}

@Composable
private fun EmptyCollection(
    scanning: Boolean,
    completed: Boolean
) {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 28.dp, horizontal = 15.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        Text(
            if (scanning) "◌" else "▧",
            fontSize = 43.sp,
            color = FolioPalette.Gold
        )

        Spacer(Modifier.height(9.dp))

        Text(
            when {
                scanning -> "Looking through your collection"
                completed -> "No photographs to show"
                else -> "Your memories will appear here"
            },
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = FolioPalette.Ink,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(5.dp))

        Text(
            when {
                scanning -> "Face Folio is searching locally on your phone."
                completed -> "Try another selfie or a different matching preference."
                else -> "Capture a selfie to discover matching photographs."
            },
            fontSize = 12.sp,
            lineHeight = 19.sp,
            color = FolioPalette.Secondary,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun PhotoTile(
    uri: Uri,
    onClick: () -> Unit
) {

    AsyncImage(
        model = uri,
        contentDescription = "Matching photograph",
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(13.dp))
            .background(FolioPalette.Surface)
            .clickable(onClick = onClick),
        contentScale = ContentScale.Crop
    )
}

@Composable
private fun PrivacyFooter() {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(FolioPalette.White)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        Text(
            "FACE FOLIO",
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 2.sp,
            color = FolioPalette.Green
        )

        Spacer(Modifier.height(5.dp))

        Text(
            "Your photographs. Your device. Your privacy.",
            fontSize = 11.sp,
            color = FolioPalette.Secondary,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(8.dp))

        Text(
            "MADE FOR YOUR MEMORIES",
            fontSize = 8.sp,
            letterSpacing = 1.5.sp,
            fontWeight = FontWeight.Bold,
            color = FolioPalette.Gold
        )
    }
}
