package com.example.data.scanner

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.data.model.ScannedFileItem
import java.io.InputStream
import java.security.MessageDigest
import kotlin.math.abs

data class ImageAnalysisResult(
    val dHash: Long?,
    val sharpnessScore: Double,
    val width: Int,
    val height: Int
)

object ImageSimilarityEngine {

    /**
     * Streams content in 16KB chunks to compute exact SHA-256 without loading whole files into memory.
     */
    fun computeSha256(inputStream: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(16 * 1024)
        inputStream.use { stream ->
            var bytesRead = stream.read(buffer)
            while (bytesRead != -1) {
                digest.update(buffer, 0, bytesRead)
                bytesRead = stream.read(buffer)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Decodes a memory-safe downsampled bitmap to compute a 64-bit difference hash (dHash)
     * and Laplacian variance sharpness score.
     */
    fun analyzeImage(resolver: ContentResolver, uri: Uri): ImageAnalysisResult {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val origWidth = bounds.outWidth.coerceAtLeast(0)
            val origHeight = bounds.outHeight.coerceAtLeast(0)
            if (origWidth <= 0 || origHeight <= 0) {
                return ImageAnalysisResult(null, 0.0, 0, 0)
            }

            // Downsample to ~128px max dimension to keep memory tiny even on 50MP photos
            var sampleSize = 1
            while (origWidth / sampleSize > 256 || origHeight / sampleSize > 256) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return ImageAnalysisResult(null, 0.0, origWidth, origHeight)

            val dHash = computeDHash(decoded)
            val sharpness = computeLaplacianSharpness(decoded)
            decoded.recycle()

            ImageAnalysisResult(
                dHash = dHash,
                sharpnessScore = sharpness,
                width = origWidth,
                height = origHeight
            )
        }.getOrElse {
            ImageAnalysisResult(null, 0.0, 0, 0)
        }
    }

    /**
     * 64-bit Difference Hash (dHash): scales to 9x8 grayscale and compares adjacent horizontal pixels.
     */
    fun computeDHash(bitmap: Bitmap): Long {
        val scaled = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
        var hash = 0L
        var bitIndex = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val leftLum = luminance(scaled.getPixel(x, y))
                val rightLum = luminance(scaled.getPixel(x + 1, y))
                if (leftLum > rightLum) {
                    hash = hash or (1L shl bitIndex)
                }
                bitIndex++
            }
        }
        if (scaled != bitmap) scaled.recycle()
        return hash
    }

    /**
     * Computes variance of the 3x3 discrete Laplacian filter as a fast, reliable sharpness metric.
     */
    fun computeLaplacianSharpness(bitmap: Bitmap): Double {
        val targetW = bitmap.width.coerceAtMost(96)
        val targetH = bitmap.height.coerceAtMost(96)
        if (targetW < 3 || targetH < 3) return 0.0
        val scaled = if (bitmap.width != targetW || bitmap.height != targetH) {
            Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        } else {
            bitmap
        }

        val gray = Array(targetH) { y ->
            DoubleArray(targetW) { x -> luminance(scaled.getPixel(x, y)).toDouble() }
        }
        if (scaled != bitmap) scaled.recycle()

        var sum = 0.0
        var sumSq = 0.0
        var count = 0
        for (y in 1 until targetH - 1) {
            for (x in 1 until targetW - 1) {
                val lap = (4.0 * gray[y][x]) -
                    gray[y - 1][x] - gray[y + 1][x] - gray[y][x - 1] - gray[y][x + 1]
                sum += lap
                sumSq += lap * lap
                count++
            }
        }
        if (count == 0) return 0.0
        val mean = sum / count
        return (sumSq / count) - (mean * mean)
    }

    fun hammingDistance(hashA: Long, hashB: Long): Int {
        return java.lang.Long.bitCount(hashA xor hashB)
    }

    fun similarityPercent(hashA: Long, hashB: Long): Int {
        val dist = hammingDistance(hashA, hashB)
        return (((64 - dist) / 64.0) * 100.0).toInt().coerceIn(0, 100)
    }

    /**
     * Composite quality ranking favoring user favorites, sharpness, resolution, and file size.
     */
    fun computeQualityScore(item: ScannedFileItem): Double {
        val favoriteBoost = if (item.isFavorite) 1_000_000.0 else 0.0
        val megapixels = (item.width.toDouble() * item.height.toDouble()) / 1_000_000.0
        val resolutionScore = megapixels * 25.0
        val sharpnessComponent = item.sharpnessScore.coerceAtMost(5000.0) * 0.25
        val sizeBonus = (item.sizeBytes / 1_048_576.0).coerceAtMost(50.0) * 4.0
        val recencyBonus = if (item.lastModified > 0L) (item.lastModified / 1_000_000_000_000.0) else 0.0
        return favoriteBoost + resolutionScore + sharpnessComponent + sizeBonus + recencyBonus
    }

    fun isVisuallySimilar(a: ScannedFileItem, b: ScannedFileItem, maxHammingDistance: Int = 10): Boolean {
        val h1 = a.dHash ?: return false
        val h2 = b.dHash ?: return false
        if (a.sha256 != null && a.sha256 == b.sha256) return false // Exact dup handled separately
        val dist = hammingDistance(h1, h2)
        if (dist > maxHammingDistance) return false
        // Guard against completely different aspect ratios matching accidentally
        if (a.width > 0 && a.height > 0 && b.width > 0 && b.height > 0) {
            val ar1 = a.width.toDouble() / a.height.toDouble()
            val ar2 = b.width.toDouble() / b.height.toDouble()
            if (abs(ar1 - ar2) > 0.35) return false
        }
        return true
    }

    private fun luminance(pixel: Int): Int {
        val r = (pixel shr 16) and 0xFF
        val g = (pixel shr 8) and 0xFF
        val b = pixel and 0xFF
        return (0.299 * r + 0.587 * g + 0.114 * b).toInt()
    }
}
