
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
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

private object FolioStyle {
    val Background = Color(0xFFFAF9F6)
    val White = Color(0xFFFFFFFF)
    val Black = Color(0xFF101010)
    val Text = Color(0xFF242424)
    val Secondary = Color(0xFF777777)
    val Muted = Color(0xFFA5A5A5)
    val Border = Color(0xFFE8E6E1)
    val Soft = Color(0xFFF2F0EB)
    val Accent = Color(0xFF171717)
    val Green = Color(0xFF476A52)
    val GreenSoft = Color(0xFFEAF0E9)
    val Red = Color(0xFFAE4545)
    val RedSoft = Color(0xFFF9EAEA)
}

private val FolioScheme = lightColorScheme(
    primary = FolioStyle.Black,
    onPrimary = Color.White,
    secondary = FolioStyle.Green,
    background = FolioStyle.Background,
    onBackground = FolioStyle.Text,
    surface = FolioStyle.White,
    onSurface = FolioStyle.Text,
    outline = FolioStyle.Border
)

private data class MatchPreset(
    val name: String,
    val value: Float
)

private val matchPresets = listOf(
    MatchPreset("Broad", 0.56f),
    MatchPreset("Balanced", 0.62f),
    MatchPreset("Strict", 0.68f)
)

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.rgb(250, 249, 246),
                android.graphics.Color.rgb(250, 249, 246)
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.rgb(250, 249, 246),
                android.graphics.Color.rgb(250, 249, 246)
            )
        )

        setContent {
            MaterialTheme(colorScheme = FolioScheme) {
                FaceFolioScreen()
            }
        }
    }
}

@Composable
private fun FaceFolioScreen() {

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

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

    val matches = remember {
        mutableStateListOf<Uri>()
    }

    var selfie by remember { mutableStateOf<Bitmap?>(null) }
    var reference by remember { mutableStateOf<FloatArray?>(null) }

    var threshold by remember { mutableFloatStateOf(0.62f) }

    var scanning by remember { mutableStateOf(false) }
    var completed by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }

    var status by remember {
        mutableStateOf("Ready to discover")
    }

    var detail by remember {
        mutableStateOf("Capture a selfie to find your photographs.")
    }

    var scanJob by remember { mutableStateOf<Job?>(null) }
    var viewerIndex by remember { mutableIntStateOf(-1) }

    fun startScan(ref: FloatArray, selectedThreshold: Float) {

        scanJob?.cancel()

        matches.clear()
        viewerIndex = -1
        scanning = true
        completed = false
        error = false

        status = "Finding your photographs"
        detail = "Comparing faces locally on your device."

        scanJob = scope.launch {

            try {

                withContext(Dispatchers.Default) {

                    engine.findMatchingPhotos(
                        reference = ref,
                        threshold = selectedThreshold,
                        onMatch = { uri ->

                            scope.launch(Dispatchers.Main.immediate) {

                                if (!matches.contains(uri)) {
                                    matches.add(uri)

                                    status =
                                        "${matches.size} matching photographs found"
                                }
                            }
                        }
                    )
                }

                scanning = false
                completed = true

                if (matches.isEmpty()) {
                    status = "No matches found"
                    detail = "Try another selfie or a broader matching setting."
                } else {
                    status = "Your photographs are ready"
                    detail = "Explore your matching photographs below."
                }

            } catch (e: Exception) {

                scanning = false
                completed = true
                error = true

                status = "Scan interrupted"
                detail = "Please check photo access and try again."
            }
        }
    }

    val permissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->

            hasPermission = granted

            if (granted) {
                error = false
                status = "Ready to discover"
                detail = "Capture a selfie to find your photographs."
            } else {
                error = true
                status = "Photo permission required"
                detail = "Allow photo access to search your gallery."
            }
        }

    val selfieLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.TakePicturePreview()
        ) { bitmap ->

            if (bitmap != null) {

                selfie = bitmap
                scanning = true
                completed = false
                error = false

                status = "Preparing face scan"
                detail = "Detecting your reference face."

                scope.launch {

                    try {

                        val result = withContext(Dispatchers.Default) {
                            engine.createReferenceEmbedding(bitmap)
                        }

                        if (result == null) {

                            scanning = false
                            error = true

                            status = "Face not detected"
                            detail = "Please capture a clear front-facing selfie."

                        } else {

                            reference = result

                            startScan(
                                result,
                                threshold
                            )
                        }

                    } catch (e: Exception) {

                        scanning = false
                        error = true

                        status = "Unable to process selfie"
                        detail = "Please try another photograph."
                    }
                }

            } else {
                status = "Ready to discover"
                detail = "Capture a selfie whenever you are ready."
            }
        }

    LaunchedEffect(Unit) {
        if (!hasPermission) {
            permissionLauncher.launch(requiredPermission)
        }
    }

    Scaffold(
        containerColor = FolioStyle.Background,
        bottomBar = {

            BottomActionBar(
                hasMatches = matches.isNotEmpty(),
                enabled = !scanning,
                onClick = {

                    if (matches.isNotEmpty()) {

                        scope.launch {
                            listState.animateScrollToItem(
                                listState.layoutInfo.totalItemsCount - 1
                            )
                        }

                    } else if (hasPermission) {

                        selfieLauncher.launch(null)

                    } else {

                        permissionLauncher.launch(requiredPermission)
                    }
                }
            )
        }

    ) { padding ->

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 10.dp,
                bottom = 22.dp
            ),
            verticalArrangement = Arrangement.spacedBy(17.dp)
        ) {

            item {
                FolioHeader()
            }

            item {
                EditorialHeading()
            }

            item {
                HeroScanCard(
                    selfie = selfie,
                    scanning = scanning,
                    onCapture = {

                        if (hasPermission) {
                            selfieLauncher.launch(null)
                        } else {
                            permissionLauncher.launch(requiredPermission)
                        }
                    }
                )
            }

            if (reference != null) {

                item {
                    MatchingSettings(
                        selected = threshold,
                        enabled = !scanning,
                        onSelect = { threshold = it }
                    )
                }

                item {
                    Button(
                        onClick = {
                            reference?.let {
                                startScan(it, threshold)
                            }
                        },
                        enabled = !scanning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(15.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FolioStyle.Black
                        )
                    ) {
                        Text("SEARCH AGAIN")
                    }
                }
            }

            item {
                ScanStatus(
                    title = status,
                    detail = detail,
                    scanning = scanning,
                    error = error
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {

                    Text(
                        "Your Photos Found",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = FolioStyle.Black
                    )

                    Spacer(Modifier.width(10.dp))

                    Text(
                        "${matches.size}",
                        fontSize = 13.sp,
                        color = FolioStyle.Secondary
                    )

                    Spacer(Modifier.weight(1f))

                    if (matches.isNotEmpty()) {
                        Text(
                            "VIEW ALL",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            color = FolioStyle.Secondary
                        )
                    }
                }
            }

            if (matches.isEmpty()) {

                item {
                    EmptyPhotos(
                        scanning = scanning,
                        completed = completed
                    )
                }

            } else {

                item {
                    PhotoCollage(
                        photos = matches.take(5),
                        onPhotoClick = { uri ->
                            viewerIndex = matches.indexOf(uri)
                        }
                    )
                }

                items(matches.drop(5).chunked(3)) { group ->

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {

                        repeat(3) { index ->

                            val uri = group.getOrNull(index)

                            Box(
                                modifier = Modifier.weight(1f)
                            ) {
                                if (uri != null) {
                                    PhotoCell(
                                        uri = uri,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f),
                                        onClick = {
                                            viewerIndex = matches.indexOf(uri)
                                        }
                                    )
                                } else {
                                    Spacer(
                                        Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                StatisticsSection(
                    matchCount = matches.size
                )
            }

            item {
                PrivacyFooter()
            }
        }
    }

    if (viewerIndex in matches.indices) {

        val selectedUri = matches[viewerIndex]

        Dialog(
            onDismissRequest = { viewerIndex = -1 },
            properties = DialogProperties(
                usePlatformDefaultWidth = false
            )
        ) {

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF111111))
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {

                AsyncImage(
                    model = selectedUri,
                    contentDescription = "Matching photograph",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 95.dp),
                    contentScale = ContentScale.Fit
                )

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(18.dp),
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
                            containerColor = Color.White,
                            contentColor = Color.Black
                        )
                    ) {
                        Text("SHARE")
                    }

                    OutlinedButton(
                        onClick = { viewerIndex = -1 },
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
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
            .height(48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {

        Box(
            modifier = Modifier
                .size(39.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(FolioStyle.Black),
            contentAlignment = Alignment.Center
        ) {

            Text(
                "◎",
                fontSize = 27.sp,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.width(10.dp))

        Text(
            "Face Folio",
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-1).sp,
            color = FolioStyle.Black
        )

        Spacer(Modifier.weight(1f))

        Text(
            "✦",
            fontSize = 25.sp,
            color = FolioStyle.Black
        )
    }
}

@Composable
private fun EditorialHeading() {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 2.dp)
    ) {

        Text(
            "Find Your Photos",
            fontFamily = FontFamily.Serif,
            fontSize = 39.sp,
            lineHeight = 45.sp,
            letterSpacing = (-1.5).sp,
            color = FolioStyle.Black
        )

        Text(
            "With Face Folio.",
            fontFamily = FontFamily.Serif,
            fontSize = 37.sp,
            lineHeight = 44.sp,
            letterSpacing = (-1.5).sp,
            color = FolioStyle.Black
        )

        Spacer(Modifier.height(10.dp))

        Text(
            "AI-powered personal face photo finder that " +
                "scans your gallery and brings your matching " +
                "photographs together.",
            fontSize = 14.sp,
            lineHeight = 20.sp,
            color = FolioStyle.Secondary
        )
    }
}

@Composable
private fun HeroScanCard(
    selfie: Bitmap?,
    scanning: Boolean,
    onCapture: () -> Unit
) {

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(19.dp))
            .background(FolioStyle.White)
    ) {

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {

            if (selfie != null) {

                Image(
                    bitmap = selfie.asImageBitmap(),
                    contentDescription = "Your reference selfie",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )

                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp),
                    shape = RoundedCornerShape(30.dp),
                    color = Color.Black.copy(alpha = 0.78f)
                ) {

                    Text(
                        "◎  You  ✓",
                        modifier = Modifier.padding(
                            horizontal = 12.dp,
                            vertical = 7.dp
                        ),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

            } else {

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(FolioStyle.Soft)
                        .clickable(onClick = onCapture),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {

                    Text(
                        "◎",
                        fontSize = 58.sp,
                        color = FolioStyle.Black
                    )

                    Text(
                        "YOUR PHOTO",
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                        color = FolioStyle.Secondary
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(horizontal = 12.dp, vertical = 15.dp),
            verticalArrangement = Arrangement.Center
        ) {

            Text(
                "Face Scan",
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                color = FolioStyle.Black
            )

            Spacer(Modifier.height(5.dp))

            Text(
                "Smart AI matches faces across your photographs.",
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = FolioStyle.Secondary
            )

            Spacer(Modifier.height(15.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {

                    Text("◎", fontSize = 21.sp)

                    Text(
                        "On-device AI",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {

                    Text("⌾", fontSize = 21.sp)

                    Text(
                        "Private & fast",
                        fontSize = 9.sp
                    )
                }
            }

            Spacer(Modifier.height(15.dp))

            Button(
                onClick = onCapture,
                enabled = !scanning,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(43.dp),
                shape = RoundedCornerShape(30.dp),
                contentPadding = PaddingValues(horizontal = 7.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FolioStyle.Black
                )
            ) {

                Text(
                    if (scanning) "Scanning..." else "Take Selfie",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.width(4.dp))

                Text("→", fontSize = 17.sp)
            }
        }
    }
}

@Composable
private fun MatchingSettings(
    selected: Float,
    enabled: Boolean,
    onSelect: (Float) -> Unit
) {

    Column(
        modifier = Modifier.fillMaxWidth()
    ) {

        Text(
            "MATCHING SENSITIVITY",
            fontSize = 10.sp,
            letterSpacing = 1.2.sp,
            fontWeight = FontWeight.Bold,
            color = FolioStyle.Secondary
        )

        Spacer(Modifier.height(9.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {

            matchPresets.forEach { preset ->

                val active = selected == preset.value

                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(enabled = enabled) {
                            onSelect(preset.value)
                        },
                    shape = RoundedCornerShape(12.dp),
                    color = if (active) FolioStyle.Black else FolioStyle.White
                ) {

                    Column(
                        modifier = Modifier.padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {

                        Text(
                            preset.name,
                            color = if (active) Color.White else FolioStyle.Text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            "%.2f".format(preset.value),
                            color = if (active) Color.LightGray else FolioStyle.Secondary,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(5.dp))

        Text(
            "Broad finds more possible matches; Strict requires closer similarity.",
            fontSize = 10.sp,
            color = FolioStyle.Secondary
        )
    }
}

@Composable
private fun ScanStatus(
    title: String,
    detail: String,
    scanning: Boolean,
    error: Boolean
) {

    val background = when {
        error -> FolioStyle.RedSoft
        scanning -> FolioStyle.Soft
        else -> FolioStyle.GreenSoft
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(15.dp))
            .background(background)
            .padding(13.dp)
    ) {

        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {

            if (scanning) {

                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    color = FolioStyle.Black,
                    strokeWidth = 2.dp
                )

            } else {

                Text(
                    if (error) "!" else "✓",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (error) FolioStyle.Red else FolioStyle.Green
                )
            }

            Spacer(Modifier.width(11.dp))

            Column {

                Text(
                    title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = FolioStyle.Black
                )

                Text(
                    detail,
                    fontSize = 10.sp,
                    lineHeight = 15.sp,
                    color = FolioStyle.Secondary
                )
            }
        }

        if (scanning) {

            Spacer(Modifier.height(10.dp))

            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = FolioStyle.Black,
                trackColor = Color.White
            )
        }
    }
}

@Composable
private fun PhotoCollage(
    photos: List<Uri>,
    onPhotoClick: (Uri) -> Unit
) {

    if (photos.isEmpty()) return

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(245.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {

        Box(
            modifier = Modifier
                .weight(1.08f)
                .fillMaxHeight()
        ) {

            PhotoCell(
                uri = photos.getOrNull(0),
                modifier = Modifier.fillMaxSize(),
                onClick = {
                    photos.getOrNull(0)?.let(onPhotoClick)
                }
            )
        }

        Column(
            modifier = Modifier
                .weight(1.45f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {

            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {

                Box(Modifier.weight(1f)) {
                    PhotoCell(
                        photos.getOrNull(1),
                        Modifier.fillMaxSize()
                    ) {
                        photos.getOrNull(1)?.let(onPhotoClick)
                    }
                }

                Box(Modifier.weight(1f)) {
                    PhotoCell(
                        photos.getOrNull(2),
                        Modifier.fillMaxSize()
                    ) {
                        photos.getOrNull(2)?.let(onPhotoClick)
                    }
                }
            }

            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {

                Box(Modifier.weight(1f)) {
                    PhotoCell(
                        photos.getOrNull(3),
                        Modifier.fillMaxSize()
                    ) {
                        photos.getOrNull(3)?.let(onPhotoClick)
                    }
                }

                Box(Modifier.weight(1f)) {
                    PhotoCell(
                        photos.getOrNull(4),
                        Modifier.fillMaxSize()
                    ) {
                        photos.getOrNull(4)?.let(onPhotoClick)
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoCell(
    uri: Uri?,
    modifier: Modifier,
    onClick: () -> Unit
) {

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .background(FolioStyle.Soft)
            .clickable(enabled = uri != null, onClick = onClick)
    ) {

        if (uri != null) {

            AsyncImage(
                model = uri,
                contentDescription = "Matching photograph",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )

        } else {

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {

                Text(
                    "◎",
                    fontSize = 24.sp,
                    color = FolioStyle.Muted
                )
            }
        }
    }
}

@Composable
private fun EmptyPhotos(
    scanning: Boolean,
    completed: Boolean
) {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 25.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        Text(
            "▧",
            fontSize = 42.sp,
            color = FolioStyle.Muted
        )

        Spacer(Modifier.height(7.dp))

        Text(
            when {
                scanning -> "Discovering your photographs"
                completed -> "No matching photos yet"
                else -> "Your photos will appear here"
            },
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = FolioStyle.Black
        )

        Spacer(Modifier.height(4.dp))

        Text(
            when {
                scanning -> "Searching your local photo library."
                completed -> "Try another selfie or adjust matching sensitivity."
                else -> "Start with a selfie to find matching moments."
            },
            fontSize = 11.sp,
            color = FolioStyle.Secondary,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun StatisticsSection(
    matchCount: Int
) {

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {

        StatisticCard(
            modifier = Modifier.weight(1f),
            icon = "▧",
            value = "$matchCount",
            label = "Photos of you"
        )

        StatisticCard(
            modifier = Modifier.weight(1f),
            icon = "◎",
            value = "LOCAL",
            label = "Face matching"
        )

        StatisticCard(
            modifier = Modifier.weight(1f),
            icon = "◇",
            value = "100%",
            label = "On-device"
        )
    }
}

@Composable
private fun StatisticCard(
    modifier: Modifier,
    icon: String,
    value: String,
    label: String
) {

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(15.dp))
            .background(FolioStyle.White)
            .padding(10.dp)
    ) {

        Text(
            icon,
            fontSize = 22.sp,
            color = FolioStyle.Black
        )

        Spacer(Modifier.height(5.dp))

        Text(
            value,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = FolioStyle.Black
        )

        Text(
            label,
            fontSize = 9.sp,
            color = FolioStyle.Secondary,
            lineHeight = 13.sp
        )
    }
}

@Composable
private fun PrivacyFooter() {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 5.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        Text(
            "FACE FOLIO",
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp,
            color = FolioStyle.Black
        )

        Spacer(Modifier.height(5.dp))

        Text(
            "♙  Your photos never leave your device.",
            fontSize = 10.sp,
            color = FolioStyle.Secondary
        )
    }
}

@Composable
private fun BottomActionBar(
    hasMatches: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(FolioStyle.Background)
            .navigationBarsPadding()
            .padding(
                start = 20.dp,
                end = 20.dp,
                top = 9.dp,
                bottom = 8.dp
            )
    ) {

        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier
                .fillMaxWidth()
                .height(51.dp),
            shape = RoundedCornerShape(30.dp),
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                FolioStyle.Border
            ),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = FolioStyle.Black
            )
        ) {

            Text(
                "◎",
                fontSize = 20.sp
            )

            Spacer(Modifier.width(10.dp))

            Text(
                if (hasMatches) "View My Photos" else "Take Selfie",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )

            Spacer(Modifier.width(12.dp))

            Text(
                "→",
                fontSize = 20.sp
            )
        }

        Spacer(Modifier.height(5.dp))

        Text(
            "♙  Your photos never leave your device.",
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            fontSize = 9.sp,
            color = FolioStyle.Secondary
        )
    }
}
