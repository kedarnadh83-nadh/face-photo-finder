package com.example.facefinder

import android.Manifest
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val engine = FaceFinderEngine(applicationContext)

        setContent {
            MaterialTheme {
                val scope = rememberCoroutineScope()
                val matches = remember { mutableStateListOf<Uri>() }
                var status by remember { mutableStateOf("Tap Selfie to find your photos") }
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
                    status = "Scanning your photos..."
                    scope.launch(Dispatchers.Default) {
                        val ref = engine.createReferenceEmbedding(bitmap)
                        if (ref == null) {
                            withContext(Dispatchers.Main) {
                                status = "No face found in selfie. Try again in bright light."
                            }
                            return@launch
                        }
                        engine.findMatchingPhotos(ref) { uri ->
                            scope.launch(Dispatchers.Main) {
                                matches.add(uri)
                                status = "Found ${matches.size} photos"
                            }
                        }
                        withContext(Dispatchers.Main) {
                            status = "Done: ${matches.size} matching photos"
                        }
                    }
                }

                Surface(modifier = Modifier.fillMaxSize()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Button(
                            onClick = { selfieLauncher.launch(null) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Selfie")
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(status)
                        Spacer(modifier = Modifier.height(12.dp))
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(matches) { uri ->
                                AsyncImage(
                                    model = uri,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .aspectRatio(1f)
                                        .clickable { selectedUri = uri }
                                )
                            }
                        }
                    }

                    selectedUri?.let { uri ->
                        Dialog(onDismissRequest = { selectedUri = null }) {
                            AsyncImage(
                                model = uri,
                                contentDescription = null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedUri = null }
                            )
                        }
                    }
                }
            }
        }
    }
}
