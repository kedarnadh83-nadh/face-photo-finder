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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Porcelain = Color(0xFFF6F4EF)
private val Paper = Color(0xFFFFFFFF)
private val SageTint = Color(0xFFEBF0EC)
private val ForestInk = Color(0xFF18221D)
private val MutedInk = Color(0xFF56635C)
private val BurnishedCopper = Color(0xFFB56A3B)
private val Hairline = Color(0xFFDAD7CE)
private val FolioLightColors = lightColorScheme(
    primary = BurnishedCopper,
    onPrimary = Color.White,
    background = Porcelain,
    onBackground = ForestInk,
    surface = Paper,
    onSurface = ForestInk,
    surfaceVariant = SageTint,
    onSurfaceVariant = MutedInk
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = FolioLightColors) {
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

    val matchedUris = remember { mutableStateListOf<Uri>() }
    val savedProfiles = remember { mutableStateListOf<SavedFaceProfile>() }

    var activeEmbedding by remember { mutableStateOf<FloatArray?>(null) }
    var activeLabel by remember { mutableStateOf<String?>(null) }
    var statusText by remember { mutableStateOf("Ready to match photos in your device folders") }
    var syncBadge by remember {
        mutableStateOf(if (GistSyncManager.isConfigured) "Cloud ready" else "Sync key missing")
    }
    var isScanning by remember { mutableStateOf(false) }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var profileNameInput by remember { mutableStateOf("") }
    val requiredPermissions = remember {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES
            )
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants.values.any { it }
        statusText = if (granted) {
            "Photo access granted. Take a selfie or pick a cloud profile."
        } else {
            "Allow photo access to match faces inside your folders."
        }
    }
    fun startScan(embedding: FloatArray, label: String) {
        activeEmbedding = embedding
        activeLabel = label
        matchedUris.clear()
        isScanning = true
        statusText = "Scanning device folders for $label..."

        scope.launch(Dispatchers.Default) {
            val seen = HashSet<Uri>()
            runCatching {
                engine.findMatchingPhotos(embedding, threshold = 0.62f) { uri ->
                    if (seen.add(uri)) {
                        scope.launch(Dispatchers.Main) {
                            matchedUris.add(uri)
                            statusText = "Found ${matchedUris.size} match(es) for $label"
                        }
                    }
                }
            }.onFailure { err ->
                withContext(Dispatchers.Main) {
                    statusText = err.message ?: "Scan stopped due to an error"
                }
            }
            withContext(Dispatchers.Main) {
                isScanning = false
                statusText = if (matchedUris.isEmpty()) {
                    "No matches found for $label"
                } else {
                    "Showing ${matchedUris.size} original photo(s) for $label"
                }
            }
        }
    }
    fun loadCloudProfiles() {
        if (!GistSyncManager.isConfigured) return
        syncBadge = "Syncing..."
        scope.launch {
            GistSyncManager.fetchProfiles()
                .onSuccess { list ->
                    savedProfiles.clear()
                    savedProfiles.addAll(list)
                    syncBadge = "Synced · ${list.size}"
                }
                .onFailure {
                    syncBadge = "Sync unavailable"
                }
        }
    }

    val selfieLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap == null) return@rememberLauncherForActivityResult
        statusText = "Reading face from selfie..."
        scope.launch(Dispatchers.Default) {
            val vector = runCatching { engine.createReferenceEmbedding(bitmap) }.getOrNull()
            withContext(Dispatchers.Main) {
                if (vector == null) {
                    statusText = "No clear face found in selfie. Try brighter light."
                } else {
                    startScan(vector, "Selfie")
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        val hasPermission = requiredPermissions.any { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
        if (!hasPermission) {
            permissionLauncher.launch(requiredPermissions)
        }
        loadCloudProfiles()
    }
    Surface(modifier = Modifier.fillMaxSize(), color = Porcelain) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Face Folio",
                        fontFamily = FontFamily.Serif,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 26.sp,
                        color = ForestInk
                    )
                    Text(
                        text = "Original folders · In-app viewer",
                        fontSize = 12.sp,
                        color = MutedInk
                    )
                }

                Surface(
                    color = SageTint,
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, Hairline),
                    modifier = Modifier.clickable { loadCloudProfiles() }
                ) {
                    Text(
                        text = syncBadge,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = ForestInk,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
            if (savedProfiles.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(savedProfiles, key = { it.name }) { profile ->
                        val selected = activeLabel == profile.name
                        Surface(
                            color = if (selected) BurnishedCopper else Paper,
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, if (selected) BurnishedCopper else Hairline),
                            modifier = Modifier.clickable(enabled = !isScanning) {
                                startScan(profile.embedding, profile.name)
                            }
                        ) {
                            Text(
                                text = profile.name,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (selected) Color.White else ForestInk,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            Surface(
                color = Paper,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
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
                        if (activeEmbedding != null && GistSyncManager.isConfigured) {
                            TextButton(onClick = { showSaveDialog = true }) {
                                Text("Save Online", color = BurnishedCopper, fontSize = 12.sp)
                            }
                        }
                    }
                    if (isScanning) {
                        Spacer(modifier = Modifier.height(8.dp))
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = BurnishedCopper,
                            trackColor = SageTint
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (matchedUris.isEmpty()) {
                    Surface(
                        color = SageTint,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, Hairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.Center)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Your contact sheet is empty",
                                fontFamily = FontFamily.Serif,
                                fontSize = 18.sp,
                                color = ForestInk
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Capture a selfie below or tap a synced profile. Photos remain untouched in their original folders.",
                                fontSize = 13.sp,
                                color = MutedInk
                            )
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(matchedUris, key = { it.toString() }) { uri ->
                            AsyncImage(
                                model = uri,
                                contentDescription = "Matched photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(SageTint)
                                    .clickable { selectedUri = uri }
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = { selfieLauncher.launch(null) },
                enabled = !isScanning,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BurnishedCopper,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(
                    text = if (isScanning) "Scanning Folders..." else "Capture Selfie & Find Photos",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
    val viewingUri = selectedUri
    if (viewingUri != null) {
        Dialog(
            onDismissRequest = { selectedUri = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(modifier = Modifier.fillMaxSize(), color = Porcelain) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Paper),
                        contentAlignment = Alignment.Center
                    ) {
                        AsyncImage(
                            model = viewingUri,
                            contentDescription = "Full matched photo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "image/*"
                                    putExtra(Intent.EXTRA_STREAM, viewingUri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share photo"))
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BurnishedCopper,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("SHARE")
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        OutlinedButton(
                            onClick = { selectedUri = null },
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, Hairline),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("CLOSE", color = ForestInk)
                        }
                    }
                }
            }
        }
    }
    if (showSaveDialog && activeEmbedding != null) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = Paper,
            title = { Text("Save Profile Online", color = ForestInk) },
            text = {
                OutlinedTextField(
                    value = profileNameInput,
                    onValueChange = { profileNameInput = it },
                    singleLine = true,
                    label = { Text("Profile name (e.g., Me)") }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val name = profileNameInput.trim()
                        val vec = activeEmbedding
                        if (name.isNotEmpty() && vec != null) {
                            showSaveDialog = false
                            syncBadge = "Saving..."
                            scope.launch {
                                GistSyncManager.saveProfile(name, vec)
                                    .onSuccess { updated ->
                                        savedProfiles.clear()
                                        savedProfiles.addAll(updated)
                                        activeLabel = name
                                        syncBadge = "Synced · ${updated.size}"
                                        statusText = "Saved \"$name\" online"
                                        profileNameInput = ""
                                    }
                                    .onFailure { err ->
                                        syncBadge = "Save failed"
                                        statusText = err.message ?: "Could not save online"
                                    }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BurnishedCopper)
                ) {
                    Text("Save", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("Cancel", color = MutedInk)
                }
            }
        )
    }
}
