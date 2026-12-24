package com.example.facefinder

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.MediaStore
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import org.tensorflow.lite.Interpreter

class FaceFinderEngine(private val context: Context) {

    private val inputSize = 112
    private val embeddingSize = 192
    private val cropPaddingRatio = 0.18f

    private val interpreter: Interpreter by lazy {
        Interpreter(loadModelFile("mobilefacenet.tflite"))
    }

    private val detector by lazy {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setMinFaceSize(0.06f)
            .build()
        FaceDetection.getClient(options)
    }

    private fun loadModelFile(assetName: String): MappedByteBuffer {
        context.assets.openFd(assetName).use { fd ->
            FileInputStream(fd.fileDescriptor).use { stream ->
                return stream.channel.map(
                    FileChannel.MapMode.READ_ONLY,
                    fd.startOffset,
                    fd.declaredLength
                )
            }
        }
    }
    fun createReferenceEmbedding(selfie: Bitmap): FloatArray? {
        val normalizedSelfie = scaleDownIfNeeded(selfie, maxSide = 1024)
        val faces = detectFaces(normalizedSelfie)
        val largestFace = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
            ?: return null

        val crop = cropFaceWithPadding(normalizedSelfie, largestFace) ?: return null
        val originalVec = runMobileFaceNet(crop)

        val flipMatrix = Matrix().apply { preScale(-1f, 1f) }
        val mirroredCrop = Bitmap.createBitmap(crop, 0, 0, crop.width, crop.height, flipMatrix, true)
        val mirroredVec = runMobileFaceNet(mirroredCrop)

        if (mirroredCrop !== crop) {
            mirroredCrop.recycle()
        }
        if (crop !== normalizedSelfie) {
            crop.recycle()
        }

        val combined = FloatArray(embeddingSize) { i ->
            (originalVec[i] + mirroredVec[i]) * 0.5f
        }
        return l2Normalize(combined)
    }

    fun findMatchingPhotos(
        reference: FloatArray,
        threshold: Float = 0.50f,
        onMatch: (Uri) -> Unit
    ) {
        val projection = arrayOf(MediaStore.Images.Media._ID)
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            sortOrder
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val uri = ContentUris.withAppendedId(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    id
                )

                val bitmap = decodeOrientedBitmap(uri, maxSide = 1280) ?: continue
                try {
                    val faces = detectFaces(bitmap)
                    if (faces.isEmpty()) continue

                    var bestScore = -1f
                    for (face in faces) {
                        val crop = cropFaceWithPadding(bitmap, face) ?: continue
                        val candidateVec = runMobileFaceNet(crop)
                        if (crop !== bitmap) {
                            crop.recycle()
                        }
                        val score = cosineSimilarity(reference, candidateVec)
                        if (score > bestScore) {
                            bestScore = score
                        }
                    }

                    if (bestScore >= threshold) {
                        onMatch(uri)
                    }
                } finally {
                    bitmap.recycle()
                }
            }
        }
    }
    private fun detectFaces(bitmap: Bitmap): List<Face> {
        return runCatching {
            Tasks.await(detector.process(InputImage.fromBitmap(bitmap, 0)))
        }.getOrDefault(emptyList())
    }

    private fun cropFaceWithPadding(source: Bitmap, face: Face): Bitmap? {
        val box = face.boundingBox
        if (box.width() <= 0 || box.height() <= 0) return null

        val padX = (box.width() * cropPaddingRatio).toInt()
        val padY = (box.height() * cropPaddingRatio).toInt()

        val left = max(0, box.left - padX)
        val top = max(0, box.top - padY)
        val right = min(source.width, box.right + padX)
        val bottom = min(source.height, box.bottom + padY)

        val width = right - left
        val height = bottom - top
        if (width < 16 || height < 16) return null

        val rawCrop = Bitmap.createBitmap(source, left, top, width, height)
        val scaled = Bitmap.createScaledBitmap(rawCrop, inputSize, inputSize, true)
        if (scaled !== rawCrop) {
            rawCrop.recycle()
        }
        return scaled
    }

    private fun runMobileFaceNet(faceBitmap: Bitmap): FloatArray {
        val inputBuffer = ByteBuffer.allocateDirect(4 * inputSize * inputSize * 3).apply {
            order(ByteOrder.nativeOrder())
        }
        val pixels = IntArray(inputSize * inputSize)
        faceBitmap.getPixels(pixels, 0, inputSize, 0, 0, inputSize, inputSize)

        for (pixel in pixels) {
            val r = ((pixel shr 16) and 0xFF)
            val g = ((pixel shr 8) and 0xFF)
            val b = (pixel and 0xFF)
            inputBuffer.putFloat((r - 127.5f) / 128f)
            inputBuffer.putFloat((g - 127.5f) / 128f)
            inputBuffer.putFloat((b - 127.5f) / 128f)
        }
        inputBuffer.rewind()

        val output = Array(1) { FloatArray(embeddingSize) }
        interpreter.run(inputBuffer, output)
        return l2Normalize(output[0])
    }
    private fun decodeOrientedBitmap(uri: Uri, maxSide: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while (max(bounds.outWidth, bounds.outHeight) / sampleSize > maxSide * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return null

            val orientation = context.contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL

            val degrees = when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }

            val rotated = if (degrees != 0f) {
                val matrix = Matrix().apply { postRotate(degrees) }
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                    .also { if (it !== decoded) decoded.recycle() }
            } else {
                decoded
            }

            scaleDownIfNeeded(rotated, maxSide).also {
                if (it !== rotated) rotated.recycle()
            }
        }.getOrNull()
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxSide: Int): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= maxSide) return bitmap
        val ratio = maxSide.toFloat() / largest.toFloat()
        val w = max(1, (bitmap.width * ratio).toInt())
        val h = max(1, (bitmap.height * ratio).toInt())
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    private fun l2Normalize(vector: FloatArray): FloatArray {
        var sumSq = 0f
        for (v in vector) {
            sumSq += v * v
        }
        val norm = sqrt(sumSq).coerceAtLeast(1e-6f)
        return FloatArray(vector.size) { i -> vector[i] / norm }
    }

    private fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        var dot = 0f
        for (i in a.indices) {
            dot += a[i] * b[i]
        }
        return dot
    }
}
