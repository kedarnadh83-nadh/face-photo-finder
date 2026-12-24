package com.example.facefinder

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlin.math.sqrt

class FaceFinderEngine(private val context: Context) {

    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setMinFaceSize(0.08f)
            .build()
    )

    private val interpreter: Interpreter by lazy {
        val bytes = context.assets.open("mobilefacenet.tflite").readBytes()
        val buffer = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder())
        buffer.put(bytes)
        buffer.rewind()
        Interpreter(buffer)
    }

    suspend fun createReferenceEmbedding(selfie: Bitmap): FloatArray? {
        val faces = detectFaces(selfie)
        val mainFace = faces.maxByOrNull { it.width() * it.height() } ?: return null
        return embedFace(cropFace(selfie, mainFace))
    }

    suspend fun findMatchingPhotos(
        reference: FloatArray,
        threshold: Float = 0.62f,
        onMatch: (Uri) -> Unit
    ) {
        val uris = queryAllAccessibleImages()
        for (uri in uris) {
            val bitmap = loadScaledBitmap(uri) ?: continue
            val faces = detectFaces(bitmap)
            val matched = faces.any { box ->
                val emb = embedFace(cropFace(bitmap, box))
                cosineSimilarity(reference, emb) >= threshold
            }
            if (matched) onMatch(uri)
        }
    }

    private suspend fun detectFaces(bitmap: Bitmap): List<Rect> =
        suspendCoroutine { cont ->
            detector.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { list -> cont.resume(list.map { it.boundingBox }) }
                .addOnFailureListener { cont.resume(emptyList()) }
        }

    private fun cropFace(src: Bitmap, box: Rect): Bitmap {
        val left = box.left.coerceIn(0, src.width - 1)
        val top = box.top.coerceIn(0, src.height - 1)
        val width = box.width().coerceIn(1, src.width - left)
        val height = box.height().coerceIn(1, src.height - top)
        val face = Bitmap.createBitmap(src, left, top, width, height)
        return Bitmap.createScaledBitmap(face, 112, 112, true)
    }

    private fun embedFace(face112: Bitmap): FloatArray {
        val input = ByteBuffer.allocateDirect(4 * 112 * 112 * 3).order(ByteOrder.nativeOrder())
        val pixels = IntArray(112 * 112)
        face112.getPixels(pixels, 0, 112, 0, 0, 112, 112)
        for (p in pixels) {
            input.putFloat((((p shr 16) and 0xFF) - 127.5f) / 128f)
            input.putFloat((((p shr 8) and 0xFF) - 127.5f) / 128f)
            input.putFloat(((p and 0xFF) - 127.5f) / 128f)
        }
        val output = Array(1) { FloatArray(192) }
        interpreter.run(input, output)
        return l2Normalize(output[0])
    }

    private fun l2Normalize(v: FloatArray): FloatArray {
        val norm = sqrt(v.sumOf { (it * it).toDouble() }).toFloat().coerceAtLeast(1e-6f)
        return FloatArray(v.size) { v[it] / norm }
    }

    private fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        var dot = 0f
        for (i in a.indices) dot += a[i] * b[i]
        return dot
    }

    private fun queryAllAccessibleImages(): List<Uri> {
        val result = mutableListOf<Uri>()
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(MediaStore.Images.Media._ID)
        context.contentResolver.query(
            collection,
            projection,
            null,
            null,
            "${MediaStore.Images.Media.DATE_ADDED} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            while (cursor.moveToNext()) {
                result += ContentUris.withAppendedId(collection, cursor.getLong(idCol))
            }
        }
        return result
    }

    private fun loadScaledBitmap(uri: Uri): Bitmap? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val maxSide = maxOf(info.size.width, info.size.height)
                if (maxSide > 1024) decoder.setTargetSampleSize(maxSide / 1024)
            }
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
        }
    }.getOrNull()
}
